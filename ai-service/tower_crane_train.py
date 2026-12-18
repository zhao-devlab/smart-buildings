import pandas as pd
import numpy as np
import tensorflow as tf
from sklearn.preprocessing import StandardScaler, LabelEncoder
from sklearn.metrics import recall_score, classification_report
from tensorflow.keras.models import Model
from tensorflow.keras.layers import (
    Input, Bidirectional, LSTM, Dense, Dropout, 
    Masking, BatchNormalization, Conv1D, 
    MaxPooling1D, Attention, Concatenate
)
from tensorflow.keras.callbacks import EarlyStopping, ReduceLROnPlateau, Callback

# 设置全局随机种子
np.random.seed(42)
tf.random.set_seed(42)

class DangerFocusCallback(Callback):
    """危险类重点监控回调，当召回率过低时调整学习率"""
    def __init__(self, val_data, danger_class=2, min_recall=0.2):
        super().__init__()
        self.X_val, self.y_val = val_data
        self.danger_class = danger_class
        self.min_recall = min_recall  # 危险类最低可接受召回率
        
    def on_epoch_end(self, epoch, logs=None):
        y_pred = np.argmax(self.model.predict(self.X_val, verbose=0), axis=1)
        recall = recall_score(self.y_val, y_pred, labels=[self.danger_class], average=None)[0]
        print(f" - val_danger_recall: {recall:.4f}")
        
        # 当危险类召回率过低时，降低学习率以促进模型探索
        if recall < self.min_recall and epoch > 5:
            current_lr = self.model.optimizer.learning_rate.numpy()
            new_lr = current_lr * 0.7
            tf.keras.backend.set_value(self.model.optimizer.learning_rate, new_lr)
            print(f"  危险类召回率过低，调整学习率至: {new_lr:.6f}")

def create_enhanced_sequences(data, seq_length=20, noise_level=0.03):
    """生成带噪声增强的时序数据，增加危险样本的特征区分度"""
    # 使用英文字段名，与调整后的数据对应
    features = data[['weight', 'amplitude', 'obliguity', 'windSpeed', 'moment', 'height', 'rotation']].values
    
    # 标准化处理
    scaler = StandardScaler()
    scaled_features = scaler.fit_transform(features)
    np.save('scaler_params.npy', {'mean': scaler.mean_, 'scale': scaler.scale_})
    
    # 生成增强序列
    X, y = [], []
    for i in range(len(scaled_features) - seq_length):
        seq = scaled_features[i:i+seq_length]
        # 对危险样本增加更多噪声以提高泛化能力
        current_label = data['安全状态编码'].values[i+seq_length]
        if current_label == 2:  # 如果是危险类
            noise_level = max(noise_level, 0.05)  # 增加危险样本的噪声
            noise = np.random.normal(0, noise_level, seq.shape)
            seq = np.clip(seq + noise, -3, 3)
        elif np.random.rand() < 0.5:  # 其他类别随机加噪
            noise = np.random.normal(0, noise_level, seq.shape)
            seq = np.clip(seq + noise, -3, 3)
            
        X.append(seq)
        y.append(current_label)
    
    return np.array(X), np.array(y).flatten()

def build_attention_model(input_shape, num_classes):
    """构建带注意力机制的改进模型，增强对危险特征的关注"""
    # 输入层
    inputs = Input(shape=input_shape)
    
    # 特征提取层 - 增加卷积层以捕捉局部危险特征
    x = Masking(mask_value=-100.0)(inputs)
    x = Conv1D(64, kernel_size=3, activation='relu', padding='same')(x)
    x = BatchNormalization()(x)
    x = Conv1D(128, kernel_size=5, activation='relu', padding='same')(x)
    x = MaxPooling1D(pool_size=2)(x)
    
    # 双向LSTM层 - 增加单元数以捕捉更多时序特征
    lstm_out = Bidirectional(LSTM(192, return_sequences=True))(x)
    
    # 注意力机制 - 单独为危险特征设计注意力权重
    query = Dense(96)(lstm_out)
    value = Dense(96)(lstm_out)
    attention = Attention()([query, value])
    x = Concatenate(axis=-1)([lstm_out, attention])
    
    # 分类层
    x = Bidirectional(LSTM(96, dropout=0.2, recurrent_dropout=0.2))(x)
    x = BatchNormalization()(x)
    x = Dense(128, activation='relu', kernel_regularizer='l2')(x)
    x = Dropout(0.4)(x)  # 降低dropout率以保留更多特征
    outputs = Dense(num_classes, activation='softmax')(x)
    
    # 定义模型
    model = Model(inputs=inputs, outputs=outputs)
    
    # 改进的Focal Loss，增加危险类的alpha权重
    def weighted_focal_loss(y_true, y_pred):
        # 调整后的权重：危险类0.5，预警类0.4，安全类0.1
        alpha = tf.where(tf.equal(y_true, 2), 0.5,  # 危险类权重
                        tf.where(tf.equal(y_true, 1), 0.4, 0.1))  # 预警类0.4，安全类0.1
        
        gamma = 2.0
        ce_loss = tf.keras.losses.sparse_categorical_crossentropy(y_true, y_pred)
        pt = tf.exp(-ce_loss)
        return tf.reduce_mean(alpha * tf.pow(1 - pt, gamma) * ce_loss)
    
    model.compile(
        optimizer=tf.keras.optimizers.Nadam(learning_rate=0.0005),
        loss=weighted_focal_loss,
        metrics=['accuracy']
    )
    return model

def get_fixed_weights():
    """固定类别权重，确保危险类获得足够关注但不过度惩罚"""
    # 标签编码：0=安全，1=预警，2=危险（根据实际编码调整）
    return {
        0: 1.0,    # 安全类
        1: 4.0,    # 预警类
        2: 8.0     # 危险类（降低权重至8倍，避免模型恐惧预测）
    }

def train_enhanced_model():
    """完整的训练流程，优化危险类识别"""
    # 数据准备（使用调整后字段的CSV文件）
    df = pd.read_csv('tower_crane_data.csv')
    le = LabelEncoder()
    df['安全状态编码'] = le.fit_transform(df['安全状态'])
    print("类别编码映射:", dict(zip(le.classes_, range(len(le.classes_)))))
    
    # 生成增强数据
    X, y = create_enhanced_sequences(df, seq_length=20, noise_level=0.03)
    print("输入数据形状:", X.shape, "标签形状:", y.shape)
    
    # 按时间顺序划分数据集
    split_idx = int(len(X)*0.8)
    X_train, X_val = X[:split_idx], X[split_idx:]
    y_train, y_val = y[:split_idx], y[split_idx:]
    
    # 使用固定权重替代动态权重
    class_weights = get_fixed_weights()
    print("\n类别权重分配:", class_weights)
    
    # 构建模型
    model = build_attention_model(
        input_shape=(20, X_train.shape[2]),
        num_classes=len(le.classes_)
    )
    model.summary()
    
    # 训练配置 - 增加轮次并调整早停策略
    history = model.fit(
        X_train, y_train,
        epochs=30,  # 增加训练轮次
        batch_size=256,  # 减小批次大小以增加参数更新频率
        validation_data=(X_val, y_val),
        class_weight=class_weights,
        callbacks=[
            EarlyStopping(patience=15, monitor='val_danger_recall', mode='max', 
                         restore_best_weights=True),  # 监控危险类召回率
            ReduceLROnPlateau(monitor='val_loss', factor=0.5, patience=5, verbose=1),
            DangerFocusCallback(val_data=(X_val, y_val), danger_class=2)
        ],
        verbose=2
    )
    
    # 最终评估
    y_pred = np.argmax(model.predict(X_val, verbose=0), axis=1)
    print("\n测试集详细评估:")
    print(classification_report(y_val, y_pred, target_names=le.classes_))
    
    # 模型保存
    model.save('enhanced_crane_model_v4.h5')
    np.save('label_classes.npy', le.classes_)

    print("\n模型已保存为 enhanced_crane_model_v4.h5")

if __name__ == "__main__":
    train_enhanced_model()
