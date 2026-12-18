from flask import Flask, request, jsonify
from modelscope.pipelines import pipeline
from modelscope.utils.constant import Tasks
from ultralytics import YOLO
import numpy as np
import cv2
import pandas as pd
from PIL import Image, UnidentifiedImageError
from tensorflow.keras.models import load_model
import tensorflow as tf
import os

# 课程演示环境优先使用已下载的 ModelScope 本地缓存，避免每次启动校验远端仓库
MODELSCOPE_CACHE = os.environ.get(
    "MODELSCOPE_CACHE",
    os.path.join(os.path.expanduser("~"), ".cache", "modelscope"),
)


def model_ref(name):
    local_path = os.path.join(MODELSCOPE_CACHE, "iic", name)
    return local_path if os.path.isdir(local_path) else f"iic/{name}"

app = Flask(__name__)


@app.after_request
def ensure_json_charset(response):
    """确保 JSON 响应带 charset=utf-8，避免调用方按 ISO-8859-1 解码中文"""
    content_type = response.headers.get('Content-Type', '')
    if response.mimetype == 'application/json' and 'charset=' not in content_type.lower():
        response.headers['Content-Type'] = 'application/json; charset=utf-8'
    return response

# -------------------------- 1. 原有安全检测模型初始化 --------------------------
# 安全帽检测模型
helmet_model = pipeline(
    Tasks.domain_specific_object_detection, 
    model=model_ref('cv_tinynas_object-detection_damoyolo_safety-helmet'), 
    trust_remote_code=True
)

# 安全衣检测模型（YOLO自定义模型）
safety_vest_model = YOLO("model/last.pt")

# 吸烟检测模型
smoking_model = pipeline(
    Tasks.domain_specific_object_detection,
    model=model_ref('cv_tinynas_object-detection_damoyolo_cigarette'),
    trust_remote_code=True
)

# 明火检测模型
fire_model = pipeline(
    Tasks.domain_specific_object_detection,
    model=model_ref('cv_tinynas_object-detection_damoyolo_smokefire'),
    trust_remote_code=True
)
class CraneSafetyPredictor:
    """塔吊安全状态预测器，封装模型加载、数据预处理和预测逻辑"""
    def __init__(self, model_path='enhanced_crane_model_v4.h5'):
        # 加载塔吊模型（需确保自定义损失函数与训练时一致）
        self.model = load_model(
            model_path,
            custom_objects={'weighted_focal_loss': self._weighted_focal_loss}
        )
        
        # 加载训练时保存的标准化参数（均值、标准差）
        scaler_params = np.load('scaler_params.npy', allow_pickle=True).item()
        self.mean = scaler_params['mean']
        self.scale = scaler_params['scale']
        
        # 加载类别映射（安全/预警/危险）
        self.classes = np.load('label_classes.npy', allow_pickle=True)
        
        # 训练时固定的序列长度（需与训练代码一致）
        self.seq_length = 20
        print(f"塔吊预测模型加载完成，支持类别：{list(self.classes)}")

	#自定义损失函数
    @staticmethod
    def _weighted_focal_loss(y_true, y_pred):
        # 危险类0.5，预警类0.4，安全类0.1
        alpha = tf.where(tf.equal(y_true, 2), 0.5,  # 危险类权重
                        tf.where(tf.equal(y_true, 1), 0.4, 0.1))  # 预警类0.4，安全类0.1
        
        gamma = 2.0
        ce_loss = tf.keras.losses.sparse_categorical_crossentropy(y_true, y_pred)
        pt = tf.exp(-ce_loss)
        return tf.reduce_mean(alpha * tf.pow(1 - pt, gamma) * ce_loss)
    def preprocess_data(self, crane_data_df):
        """预处理塔吊输入数据：提取特征→标准化→生成时序序列"""
        # 提取必需特征（与训练时特征顺序完全一致）
        required_features = ['weight', 'amplitude', 'obliguity', 
                             'windSpeed', 'moment', 'height', 'rotation']
        if not all(col in crane_data_df.columns for col in required_features):
            raise ValueError(f"缺少必需特征列，需包含：{required_features}")
        
        # 使用训练时的均值/标准差标准化（避免数据偏移）
        scaled_data = (crane_data_df[required_features].values - self.mean) / self.scale
        
        # 生成固定长度的时序序列（仅1个序列，长度=20）
        return scaled_data.reshape(1, self.seq_length, len(required_features))

    def predict_last_10(self, crane_data_df):
        """预测20条数据中“后10条”对应的安全状态"""
        # 数据预处理
        sequence = self.preprocess_data(crane_data_df)
        
        # 模型预测（输出类别概率）
        pred_probs = self.model.predict(sequence, verbose=0)[0]
        pred_class_idx = np.argmax(pred_probs)  # 最大概率对应的类别索引
        pred_class = self.classes[pred_class_idx]  # 转换为实际类别名称
        
        # 生成后10条数据的预测结果
        last_10_results = []
        for idx in range(10, 20):  # 取第11-20条数据（索引10-19）
            last_10_results.append({
                "data_index": idx + 1,  # 数据序号（1-based）
                "safety_status": pred_class,  # 安全状态（危险/预警/安全）
                "confidence": round(float(pred_probs[pred_class_idx]), 4),  # 预测置信度
                "prob_distribution": {  # 全类别概率分布
                    "安全": round(float(pred_probs[list(self.classes).index("安全")]), 4) if "安全" in self.classes else 0.0,
                    "预警": round(float(pred_probs[list(self.classes).index("预警")]), 4) if "预警" in self.classes else 0.0,
                    "危险": round(float(pred_probs[list(self.classes).index("危险")]), 4) if "危险" in self.classes else 0.0
                }
            })
        
        # 统计各类别数量
        status_counts = {
            "安全": sum(1 for res in last_10_results if res["safety_status"] == "安全"),
            "预警": sum(1 for res in last_10_results if res["safety_status"] == "预警"),
            "危险": sum(1 for res in last_10_results if res["safety_status"] == "危险")
        }
        
        return last_10_results, status_counts
# 初始化塔吊预测器（全局单例）
crane_predictor = CraneSafetyPredictor()
# -------------------------- 2. 原有检测配置参数 --------------------------
DETECTION_CONFIG = {
    1: {"name": "未戴安全帽", "confidence_threshold": 0.5},
    2: {"name": "未穿安全衣", "base_confidence": 0.5, "unsafe_confidence": 0.65},
    3: {"name": "吸烟", "confidence_threshold": 0.5},
    6: {"name": "明火", "confidence_threshold": 0.5}
}
def format_box(box, score):
    """统一格式化目标检测框坐标"""
    return {
        "x1": round(float(box[0]), 2),
        "y1": round(float(box[1]), 2),
        "x2": round(float(box[2]), 2),
        "y2": round(float(box[3]), 2),
        "confidence": round(float(score), 4)
    }
def process_helmet(image):
    """安全帽检测 (type=1)"""
    result = helmet_model(image)
    valid_boxes = []
    for label, box, score in zip(result['labels'], result['boxes'], result['scores']):
        if score >= DETECTION_CONFIG[1]['confidence_threshold'] and label in ['person', 'no safety hat']:
            valid_boxes.append(format_box(box, score))
    return {
        "type": 1,
        "detection_name": DETECTION_CONFIG[1]["name"],
        "total_objects": len(result['scores']),
        "valid_count": len(valid_boxes),
        "boxes": valid_boxes
    }

def detect_objects(image, detection_type):
    """统一检测入口"""
    if detection_type == 1:
        return process_helmet(image)
    elif detection_type == 2:
        return process_safety_vest(image)
    elif detection_type == 3:
        return process_smoking(image)
    elif detection_type == 6:
        return process_fire(image)
    else:
        raise ValueError(f"不支持的检测类型: {detection_type}")
def process_safety_vest(image):
    """安全衣检测 (type=2)"""
    img = cv2.cvtColor(np.array(image), cv2.COLOR_RGB2BGR)
    results = safety_vest_model(img, conf=DETECTION_CONFIG[2]['base_confidence'])
    valid_boxes = []
    for result in results:
        for box in result.boxes:
            conf = float(box.conf[0])
            class_id = int(box.cls[0])
            class_name = safety_vest_model.names[class_id]
            if class_name == "nor_cloths" and conf >= DETECTION_CONFIG[2]['unsafe_confidence']:
                valid_boxes.append(format_box(box.xyxy[0].tolist(), conf))
    return {
        "type": 2,
        "detection_name": DETECTION_CONFIG[2]["name"],
        "total_objects": sum(len(r.boxes) for r in results),
        "valid_count": len(valid_boxes),
        "boxes": valid_boxes
    }

def process_smoking(image):
    """吸烟检测 (type=3)"""
    result = smoking_model(image)
    valid_boxes = []
    for label, box, score in zip(result['labels'], result['boxes'], result['scores']):
        if score >= DETECTION_CONFIG[3]['confidence_threshold'] and label in ['cigarette', 'smoking']:
            valid_boxes.append(format_box(box, score))
    return {
        "type": 3,
        "detection_name": DETECTION_CONFIG[3]["name"],
        "total_objects": len(result['scores']),
        "valid_count": len(valid_boxes),
        "boxes": valid_boxes
    }

def process_fire(image):
    """明火检测 (type=6)"""
    result = fire_model(image)
    valid_boxes = []
    for label, box, score in zip(result['labels'], result['boxes'], result['scores']):
        if score >= DETECTION_CONFIG[6]['confidence_threshold'] and label.lower() == "fire":
            valid_boxes.append(format_box(box, score))
    return {
        "type": 6,
        "detection_name": DETECTION_CONFIG[6]["name"],
        "total_objects": len(result['scores']),
        "valid_count": len(valid_boxes),
        "boxes": valid_boxes
    }
# -------------------------- API接口 --------------------------
@app.route('/detect', methods=['POST'])
def detect():
    """原有安全检测接口：支持安全帽/安全衣/吸烟/明火检测"""
    try:
        # 参数获取
        detection_types = list(map(int, request.form.getlist('type')))
        image_file = request.files.get('image')
        
        # 输入校验
        if not image_file or image_file.filename == '':
            return jsonify({"error": "无效的图片输入，需上传图片文件"}), 400
        if not detection_types:
            return jsonify({"error": "未指定检测类型，需传递type参数（1=安全帽，2=安全衣，3=吸烟，6=明火）"}), 400
        
        # 执行检测
        image = Image.open(image_file.stream)
        results = [detect_objects(image, dt) for dt in detection_types]
        
        return jsonify(results)
    
    except UnidentifiedImageError:
        return jsonify({"error": "上传文件不是有效的图片格式"}), 400
    except Exception as e:
        return jsonify({"error": f"检测失败：{str(e)}"}), 500


@app.route('/health', methods=['GET'])
def health():
    """供 Spring Boot / 运维脚本检查服务与模型是否已加载"""
    return jsonify({
        "status": "ok",
        "service": "AIRecognize",
        "models": ["helmet", "safety_vest", "smoking", "fire", "crane_safety"]
    })


@app.route('/crane_safety', methods=['POST'])
def crane_safety_predict():
    """新增塔吊安全预测接口：接收20条JSON数据，返回后10条的安全状态"""
    try:
        # 1. 获取请求数据（JSON格式的塔吊运行列表）
        request_data = request.get_json()
        if not request_data or "crane_data" not in request_data:
            return jsonify({
                "status": "error",
                "error": "请求格式错误，需包含'crane_data'字段（20条塔吊运行数据列表）"
            }), 400
        
        crane_data_list = request_data["crane_data"]
        
        # 2. 数据数量校验（必须20条）
        if len(crane_data_list) != 20:
            return jsonify({
                "status": "error",
                "error": f"塔吊数据数量错误，需传入20条，实际传入{len(crane_data_list)}条"
            }), 400
        
        # 3. 转换为DataFrame（便于预处理）
        crane_data_df = pd.DataFrame(crane_data_list)
        
        # 4. 调用预测器获取后10条结果及统计数据
        last_10_results, status_counts = crane_predictor.predict_last_10(crane_data_df)
        
        # 5. 返回格式化结果
        return jsonify({
            "status": "success",
            "request_info": {
                "safety_count": status_counts["安全"],
                "warning_count": status_counts["预警"],
                "danger_count": status_counts["危险"]
            },
            "last_10_safety_results": last_10_results
        })
    
    except ValueError as e:
        return jsonify({"status": "error", "error": f"数据预处理失败：{str(e)}"}), 400
    except Exception as e:
        return jsonify({"status": "error", "error": f"预测失败：{str(e)}"}), 500
    
if __name__ == '__main__':
    host = os.environ.get('AI_HOST', '127.0.0.1')
    port = int(os.environ.get('AI_PORT', '5000'))
    try:
        from waitress import serve
        print(f"AI service (waitress) listening on http://{host}:{port}")
        serve(app, host=host, port=port, threads=2)
    except ImportError:
        app.run(host=host, port=port, debug=False)