package com.qst.smartbuildings.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 服务端视频 AI 巡检：定时从在线摄像头的 HLS 流（或本地模拟视频）抽帧，
 * 调用 AI 服务识别并自动写入告警，不依赖前端手动触发。
 */
@Service
public class VideoAiMonitorService {

    private static final Logger log = LoggerFactory.getLogger(VideoAiMonitorService.class);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final JdbcTemplate jdbc;
    private final AiService aiService;
    private final String hlsBaseUrl;
    private final String ffmpegPath;
    private final String demoFile;
    private final String demoAssetCode;
    private final boolean enabled;
    private final boolean demoFallback;
    private final int maxCameras;

    private final ConcurrentHashMap<Integer, Map<String, Object>> latest = new ConcurrentHashMap<>();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicLong lastErrorLog = new AtomicLong(0);

    public VideoAiMonitorService(JdbcTemplate jdbc, AiService aiService,
                                 @Value("${app.media.hls-base-url:http://127.0.0.1:8068/hls}") String hlsBaseUrl,
                                 @Value("${app.video.ffmpeg-path}") String ffmpegPath,
                                 @Value("${app.video.demo-file}") String demoFile,
                                 @Value("${app.video.demo-asset-code:CM-001}") String demoAssetCode,
                                 @Value("${app.video.ai-enabled:true}") boolean enabled,
                                 @Value("${app.video.ai-demo-fallback:true}") boolean demoFallback,
                                 @Value("${app.video.max-cameras:2}") int maxCameras) {
        this.jdbc = jdbc;
        this.aiService = aiService;
        this.hlsBaseUrl = hlsBaseUrl;
        this.ffmpegPath = ffmpegPath;
        this.demoFile = demoFile;
        this.demoAssetCode = demoAssetCode;
        this.enabled = enabled;
        this.demoFallback = demoFallback;
        this.maxCameras = maxCameras;
    }

    @Scheduled(fixedDelayString = "${app.video.ai-interval-ms:5000}", initialDelay = 12000)
    public void scheduledScan() {
        if (!enabled || !running.compareAndSet(false, true)) {
            return;
        }
        try {
            scan();
        } catch (Exception e) {
            logError(e);
        } finally {
            running.set(false);
        }
    }

    /** 最近一次巡检结果，key 为 device_camera.id */
    public Map<Integer, Map<String, Object>> latest() {
        return new LinkedHashMap<>(latest);
    }

    @SuppressWarnings("unchecked")
    private void scan() {
        List<CameraSource> sources = resolveSources();
        for (CameraSource source : sources) {
            try {
                byte[] frame = capture(source);
                if (frame == null || frame.length < 1000) {
                    continue;
                }
                List<Integer> types = parseTypes(source.aiMonitorType());
                if (types.isEmpty()) {
                    continue;
                }
                int[] size = imageSize(frame);
                FrameFile frameFile = new FrameFile(frame);
                Object result = aiService.detect(frameFile, types, source.assetId());
                Map<String, Object> data = result instanceof Map<?, ?> map
                        ? (Map<String, Object>) map
                        : Map.of();
                Object detections = data.get("detections");
                int alertsCreated = number(data.getOrDefault("alertsCreated", 0));
                boolean simulated = false;

                // 课程演示：每路摄像头只配置一种风险。若本地模型在该演示视频中
                // 没有命中该类别（例如明火、安全衣），补充一条模拟识别结果，
                // 保证四路摄像头分别展示四种不同风险。
                if (demoFallback && types.size() == 1 && !hasValidDetection(detections)) {
                    Map<String, Object> demo = aiService.demoDetect(
                            frameFile, types.get(0), source.assetId(), size[0], size[1]);
                    detections = demo.get("detections");
                    alertsCreated = number(demo.getOrDefault("alertsCreated", 0));
                    simulated = true;
                }

                Map<String, Object> item = new LinkedHashMap<>();
                item.put("cameraId", source.cameraId());
                item.put("assetId", source.assetId());
                item.put("detections", detections);
                item.put("alertsCreated", alertsCreated);
                item.put("scanTime", LocalDateTime.now().format(TIME_FORMAT));
                item.put("source", source.file() ? "demo" : "stream");
                item.put("simulated", simulated);
                item.put("width", size[0]);
                item.put("height", size[1]);
                latest.put(source.cameraId(), item);
            } catch (Exception e) {
                logError(e);
            }
        }
    }

    private List<CameraSource> resolveSources() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT c.id, c.asset_id, c.wvp_open_url, c.ai_monitor_type, e.asset_code
                FROM device_camera c
                LEFT JOIN equipment_assets e ON c.asset_id = e.asset_id
                WHERE COALESCE(c.is_enable, '1') = '1' AND c.status = '1'
                ORDER BY c.sort ASC, c.id ASC
                LIMIT ?
                """, Math.max(maxCameras, 1));
        List<CameraSource> sources = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String url = streamUrl(row);
            if (url != null) {
                sources.add(toSource(row, url, false));
            }
        }
        if (!sources.isEmpty()) {
            return sources;
        }

        // 没有在线流时，用本地模拟视频持续巡检，保证“自动识别”始终运行
        Path demo = Paths.get(demoFile).toAbsolutePath().normalize();
        if (!Files.isRegularFile(demo)) {
            return sources;
        }
        List<Map<String, Object>> demoCameras = jdbc.queryForList("""
                SELECT c.id, c.asset_id, c.wvp_open_url, c.ai_monitor_type, e.asset_code
                FROM device_camera c
                LEFT JOIN equipment_assets e ON c.asset_id = e.asset_id
                WHERE e.asset_code = ?
                ORDER BY c.sort ASC, c.id ASC
                LIMIT 1
                """, demoAssetCode);
        if (demoCameras.isEmpty()) {
            demoCameras = jdbc.queryForList("""
                    SELECT c.id, c.asset_id, c.wvp_open_url, c.ai_monitor_type, e.asset_code
                    FROM device_camera c
                    LEFT JOIN equipment_assets e ON c.asset_id = e.asset_id
                    ORDER BY c.sort ASC, c.id ASC
                    LIMIT 1
                    """);
        }
        if (!demoCameras.isEmpty()) {
            sources.add(toSource(demoCameras.get(0), demo.toString(), true));
        }
        return sources;
    }

    private CameraSource toSource(Map<String, Object> row, String source, boolean file) {
        return new CameraSource(
                number(row.get("id")),
                number(row.get("asset_id")),
                row.get("ai_monitor_type") == null ? null : row.get("ai_monitor_type").toString(),
                source,
                file
        );
    }

    private String streamUrl(Map<String, Object> row) {
        Object openUrl = row.get("wvp_open_url");
        String value = openUrl == null ? null : openUrl.toString().trim();
        if (value != null && value.startsWith("http")) {
            return value;
        }
        if (value == null || value.isEmpty()) {
            Object assetCode = row.get("asset_code");
            if (assetCode == null || assetCode.toString().isBlank()) {
                return null;
            }
            value = assetCode.toString();
        }
        return hlsBaseUrl.replaceAll("/+$", "") + "/" + value + "/index.m3u8";
    }

    private byte[] capture(CameraSource source) throws Exception {
        Path temp = Files.createTempFile("camera-ai-", ".jpg");
        try {
            List<String> command = new ArrayList<>();
            command.add(ffmpegPath);
            command.add("-y");
            command.add("-loglevel");
            command.add("error");
            command.add("-rw_timeout");
            command.add("5000000");
            if (source.file()) {
                long offset = (System.currentTimeMillis() / 1000) % 9;
                command.add("-ss");
                command.add(String.valueOf(offset));
            }
            command.add("-i");
            command.add(source.source());
            command.add("-frames:v");
            command.add("1");
            command.add("-q:v");
            command.add("3");
            command.add(temp.toString());

            ProcessBuilder builder = new ProcessBuilder(command);
            builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            Process process = builder.start();
            if (!process.waitFor(8, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return null;
            }
            if (process.exitValue() != 0 || Files.size(temp) < 1000) {
                return null;
            }
            return Files.readAllBytes(temp);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private List<Integer> parseTypes(String value) {
        if (value == null || value.isBlank()) {
            return List.of(1, 2, 3, 6);
        }
        List<Integer> types = new ArrayList<>();
        for (String part : value.split(",")) {
            try {
                int type = Integer.parseInt(part.trim());
                // 风险识别设置中 5=明火，AI 服务使用 6；4=夜间施工暂无模型
                if (type == 5) {
                    type = 6;
                }
                if ((type == 1 || type == 2 || type == 3 || type == 6) && !types.contains(type)) {
                    types.add(type);
                }
            } catch (NumberFormatException ignore) {
                // 跳过非法配置
            }
        }
        return types;
    }

    /** 判断 AI 返回结果中是否有任一风险类别真正命中 */
    private boolean hasValidDetection(Object detections) {
        if (!(detections instanceof List<?> list)) {
            return false;
        }
        for (Object item : list) {
            if (item instanceof Map<?, ?> map && number(map.get("valid_count")) > 0) {
                return true;
            }
        }
        return false;
    }

    private int[] imageSize(byte[] frame) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(frame));
            if (image != null) {
                return new int[]{image.getWidth(), image.getHeight()};
            }
        } catch (Exception ignore) {
            // ignore
        }
        return new int[]{0, 0};
    }

    private int number(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private void logError(Exception e) {
        long now = System.currentTimeMillis();
        long last = lastErrorLog.get();
        if (now - last > 60_000 && lastErrorLog.compareAndSet(last, now)) {
            log.warn("AI 视频巡检失败: {}", e.getMessage());
        }
    }

    private record CameraSource(Integer cameraId, Integer assetId, String aiMonitorType,
                                String source, boolean file) {
    }

    /** 供 AiService 使用的最小 MultipartFile 实现 */
    private static final class FrameFile implements MultipartFile {
        private final byte[] bytes;

        private FrameFile(byte[] bytes) {
            this.bytes = bytes;
        }

        @Override
        public String getName() {
            return "file";
        }

        @Override
        public String getOriginalFilename() {
            return "frame.jpg";
        }

        @Override
        public String getContentType() {
            return "image/jpeg";
        }

        @Override
        public boolean isEmpty() {
            return bytes.length == 0;
        }

        @Override
        public long getSize() {
            return bytes.length;
        }

        @Override
        public byte[] getBytes() {
            return bytes;
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(bytes);
        }

        @Override
        public void transferTo(File dest) throws IOException {
            Files.write(dest.toPath(), bytes);
        }
    }
}
