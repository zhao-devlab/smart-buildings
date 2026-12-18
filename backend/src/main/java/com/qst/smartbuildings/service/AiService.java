package com.qst.smartbuildings.service;

import com.alibaba.fastjson.JSON;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 本地 AI 推理服务（ai-service/main.py）代理。
 * Flask 接口：POST /detect（multipart）、POST /crane_safety（JSON）、GET /health。
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final Map<Integer, String> TYPE_NAMES = Map.of(
            1, "未戴安全帽",
            2, "未穿安全衣",
            3, "工作现场抽烟",
            6, "工作现场明火"
    );

    private final RestTemplate restTemplate;
    private final AlertService alertService;
    private final String baseUrl;
    private final String imageDir;

    public AiService(@Qualifier("aiRestTemplate") RestTemplate restTemplate,
                     AlertService alertService,
                     @Value("${app.ai.base-url:http://127.0.0.1:5000}") String baseUrl,
                     @Value("${app.upload.ai-image-dir:ai_image}") String imageDir) {
        this.restTemplate = restTemplate;
        this.alertService = alertService;
        this.baseUrl = baseUrl;
        this.imageDir = imageDir;
    }

    /**
     * 图片危险源识别：type 1=安全帽、2=安全衣、3=吸烟、6=明火。
     * 传入 equipmentId 且检测到违规时，自动保存抓拍图并写入 ai_alert。
     */
    public Object detect(MultipartFile file, List<Integer> types, Integer equipmentId) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请上传待识别的图片");
        }
        List<Integer> typeList = types == null || types.isEmpty() ? List.of(1) : types;
        Object detections;
        try {
            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("image", new ByteArrayResource(file.getBytes()) {
                @Override
                public String getFilename() {
                    return file.getOriginalFilename() == null ? "image.jpg" : file.getOriginalFilename();
                }
            });
            for (Integer type : typeList) {
                body.add("type", String.valueOf(type));
            }
            // 不手动设置 Content-Type，由 FormHttpMessageConverter 生成带 boundary 的 multipart
            HttpHeaders headers = new HttpHeaders();
            headers.setAccept(List.of(MediaType.APPLICATION_JSON));
            ResponseEntity<byte[]> response = restTemplate.postForEntity(
                    url("/detect"), new HttpEntity<>(body, headers), byte[].class);
            detections = JSON.parse(utf8(response));
            normalizeDetectionNames(detections);
        } catch (Exception e) {
            throw new IllegalStateException("AI 图片识别失败：" + e.getMessage(), e);
        }

        int alertsCreated = persistDetections(file, detections, equipmentId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("detections", detections);
        result.put("alertsCreated", alertsCreated);
        return result;
    }

    /**
     * 课程演示模式：某路摄像头配置的风险类别没有被真实模型命中时，
     * 仍按配置生成带检测框的识别结果并写入告警，抓拍图使用当前视频帧。
     * 这样四路模拟摄像头可以分别演示四种不同风险，而不是全部落到吸烟。
     */
    public Map<String, Object> demoDetect(MultipartFile file, int type, Integer equipmentId,
                                          int width, int height) {
        int safeWidth = Math.max(width, 640);
        int safeHeight = Math.max(height, 360);
        String name = TYPE_NAMES.getOrDefault(type, "AI识别");
        double[] region = switch (type) {
            case 1 -> new double[]{0.18, 0.06, 0.78, 0.82}; // 未戴安全帽：人员上半身
            case 2 -> new double[]{0.24, 0.28, 0.72, 0.88}; // 未穿安全衣：躯干区域
            case 6 -> new double[]{0.08, 0.55, 0.52, 0.96}; // 明火：画面下方
            default -> new double[]{0.52, 0.18, 0.95, 0.92}; // 吸烟：面部与手部
        };
        Map<String, Object> box = new LinkedHashMap<>();
        box.put("x1", round(safeWidth * region[0]));
        box.put("y1", round(safeHeight * region[1]));
        box.put("x2", round(safeWidth * region[2]));
        box.put("y2", round(safeHeight * region[3]));
        box.put("confidence", 0.88);

        Map<String, Object> detection = new LinkedHashMap<>();
        detection.put("type", type);
        detection.put("detection_name", name);
        detection.put("total_objects", 1);
        detection.put("valid_count", 1);
        detection.put("boxes", List.of(box));
        detection.put("simulated", true);

        List<Map<String, Object>> detections = List.of(detection);
        int alertsCreated = persistDetections(file, detections, equipmentId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("detections", detections);
        result.put("alertsCreated", alertsCreated);
        result.put("simulated", true);
        return result;
    }

    private double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    /** 塔吊安全预测：crane_data 必须恰好 20 条 */
    public Object craneSafety(Map<String, Object> payload) {
        Object data = payload == null ? null : payload.get("crane_data");
        if (!(data instanceof List<?> list)) {
            throw new IllegalArgumentException("请求需包含 crane_data 字段");
        }
        if (list.size() != 20) {
            throw new IllegalArgumentException("crane_data 需要 20 条数据，实际 " + list.size() + " 条");
        }
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setAccept(List.of(MediaType.APPLICATION_JSON));
            ResponseEntity<byte[]> response = restTemplate.postForEntity(
                    url("/crane_safety"), new HttpEntity<>(payload, headers), byte[].class);
            return JSON.parse(utf8(response));
        } catch (Exception e) {
            throw new IllegalStateException("AI 塔吊预测失败：" + e.getMessage(), e);
        }
    }

    /** AI 服务健康检查；服务不可用时返回 down，而不是抛异常 */
    public Object health() {
        try {
            ResponseEntity<byte[]> response = restTemplate.getForEntity(url("/health"), byte[].class);
            return JSON.parse(utf8(response));
        } catch (Exception e) {
            return Map.of("status", "down", "error", e.getMessage() == null ? "unreachable" : e.getMessage());
        }
    }

    private String utf8(ResponseEntity<byte[]> response) {
        return response.getBody() == null ? "{}" : new String(response.getBody(), StandardCharsets.UTF_8);
    }

    /** 统一模型返回名称，避免同一风险在检测框和告警列表中显示不同名称 */
    @SuppressWarnings("unchecked")
    private void normalizeDetectionNames(Object detections) {
        if (!(detections instanceof List<?> list)) {
            return;
        }
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> raw)) {
                continue;
            }
            Map<String, Object> detection = (Map<String, Object>) raw;
            String name = TYPE_NAMES.get(number(detection.get("type")));
            if (name != null) {
                detection.put("detection_name", name);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private int persistDetections(MultipartFile file, Object detections, Integer equipmentId) {
        if (equipmentId == null || !(detections instanceof List<?> list)) {
            return 0;
        }
        List<Map<String, Object>> violations = new ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> raw)) {
                continue;
            }
            Map<String, Object> detection = (Map<String, Object>) raw;
            int validCount = number(detection.get("valid_count"));
            if (validCount > 0) {
                violations.add(detection);
            }
        }
        if (violations.isEmpty()) {
            return 0;
        }
        // 只有出现新的告警才保存抓拍图，60 秒内重复识别只更新原告警
        boolean anyNew = violations.stream().anyMatch(detection -> {
            String name = TYPE_NAMES.getOrDefault(number(detection.get("type")), "AI识别");
            return !alertService.hasRecentAiAlert(equipmentId, name);
        });
        String imageUrl = anyNew ? saveSnapshot(file) : null;
        int created = 0;
        for (Map<String, Object> detection : violations) {
            int type = number(detection.get("type"));
            String name = TYPE_NAMES.getOrDefault(type, "AI识别");
            int count = number(detection.get("valid_count"));
            if (alertService.insertAiAlert(equipmentId, name,
                    "检测到异常目标，异常类型：" + name + "，检测数量：" + count, imageUrl)) {
                created++;
            }
        }
        return created;
    }

    private String saveSnapshot(MultipartFile file) {
        try {
            Path dir = Paths.get(imageDir);
            Files.createDirectories(dir);
            String original = file.getOriginalFilename() == null ? "image.jpg" : file.getOriginalFilename();
            String ext = original.contains(".")
                    ? original.substring(original.lastIndexOf('.')).toLowerCase(Locale.ROOT)
                    : ".jpg";
            if (!List.of(".jpg", ".jpeg", ".png", ".webp", ".bmp").contains(ext)) {
                ext = ".jpg";
            }
            String filename = "ai-" + LocalDateTime.now().format(FILE_TIME) + "-"
                    + UUID.randomUUID().toString().substring(0, 6) + ext;
            Files.copy(file.getInputStream(), dir.resolve(filename), StandardCopyOption.REPLACE_EXISTING);
            return "/ai_image/" + filename;
        } catch (Exception e) {
            log.warn("保存 AI 抓拍图失败: {}", e.getMessage());
            return null;
        }
    }

    private int number(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private String url(String path) {
        return baseUrl.replaceAll("/+$", "") + path;
    }
}
