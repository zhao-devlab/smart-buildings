package com.qst.smartbuildings.service;

import com.qst.smartbuildings.util.DbUtil;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 视频模拟推流管理：按摄像头配置拉起 FFmpeg，把本地文件或网络流循环推送到 nginx-rtmp，
 * 生成与真实摄像头一致的 HLS 流，供现场监控和 AI 巡检使用。
 */
@Service
public class VideoSimulationService {

    private static final Logger log = LoggerFactory.getLogger(VideoSimulationService.class);
    private static final Pattern STREAM_KEY = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");
    private static final Set<String> VIDEO_EXTENSIONS = Set.of(
            ".mp4", ".flv", ".mov", ".mkv", ".ts", ".avi", ".m4v", ".webm");

    private final JdbcTemplate jdbc;
    private final CameraStatusService cameraStatusService;
    private final boolean enabled;
    private final String ffmpegPath;
    private final String hlsBaseUrl;
    private final String rtmpBaseUrl;
    private final String rtmpHost;
    private final int rtmpPort;
    private final String aiBaseUrl;
    private final Path demoPath;
    private final Path sourceDirPath;
    private final Path logDirPath;
    private final long startDelayMs;
    private final long retryIntervalMs;

    private final ConcurrentHashMap<Integer, ManagedProcess> running = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Object> cameraLocks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Long> nextRetryAt = new ConcurrentHashMap<>();
    private final ScheduledExecutorService helper = Executors.newScheduledThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "video-simulation-helper");
        thread.setDaemon(true);
        return thread;
    });
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    public VideoSimulationService(JdbcTemplate jdbc,
                                  CameraStatusService cameraStatusService,
                                  @Value("${app.video.simulation.enabled:true}") boolean enabled,
                                  @Value("${app.video.ffmpeg-path:D:/Dev/Tools/ffmpeg/bin/ffmpeg.exe}") String ffmpegPath,
                                  @Value("${app.video.demo-file:../frontend/ConsSafetySystem/public/videos/monitor-demo.mp4}") String demoFile,
                                  @Value("${app.media.hls-base-url:http://127.0.0.1:8068/hls}") String hlsBaseUrl,
                                  @Value("${app.video.simulation.rtmp-base-url:rtmp://127.0.0.1:1935/live}") String rtmpBaseUrl,
                                  @Value("${app.video.simulation.source-dir:../frontend/ConsSafetySystem/public/videos}") String sourceDir,
                                  @Value("${app.video.simulation.start-delay-ms:5000}") long startDelayMs,
                                  @Value("${app.video.simulation.retry-interval-ms:30000}") long retryIntervalMs,
                                  @Value("${app.video.simulation.log-dir:logs/video-sim}") String logDir,
                                  @Value("${app.ai.base-url:http://127.0.0.1:5000}") String aiBaseUrl) {
        this.jdbc = jdbc;
        this.cameraStatusService = cameraStatusService;
        this.enabled = enabled;
        this.ffmpegPath = cleanPath(ffmpegPath);
        this.hlsBaseUrl = trimTrailingSlash(hlsBaseUrl);
        this.rtmpBaseUrl = trimTrailingSlash(rtmpBaseUrl);
        this.demoPath = Paths.get(demoFile).toAbsolutePath().normalize();
        this.sourceDirPath = Paths.get(sourceDir).toAbsolutePath().normalize();
        this.logDirPath = Paths.get(logDir).toAbsolutePath().normalize();
        this.startDelayMs = Math.max(0, startDelayMs);
        this.retryIntervalMs = Math.max(5000, retryIntervalMs);
        this.aiBaseUrl = trimTrailingSlash(aiBaseUrl);
        URI rtmpUri = URI.create(this.rtmpBaseUrl);
        this.rtmpHost = rtmpUri.getHost() == null ? "127.0.0.1" : rtmpUri.getHost();
        this.rtmpPort = rtmpUri.getPort() > 0 ? rtmpUri.getPort() : 1935;
    }

    // ============================ 查询 ============================

    public List<Map<String, Object>> list() {
        List<Map<String, Object>> rows = DbUtil.camelList(jdbc.queryForList("""
                SELECT c.id AS camera_id, c.asset_id, c.status AS camera_status, c.is_enable,
                       c.wvp_open_url, c.ai_monitor_type, c.sort,
                       e.asset_name, e.asset_code, e.location_id, l.location_name,
                       COALESCE(s.enabled, '1') AS sim_enabled,
                       COALESCE(s.auto_start, '0') AS auto_start,
                       s.source, COALESCE(s.loop_play, '1') AS loop_play,
                       COALESCE(s.status, 'stopped') AS sim_status,
                       s.last_error, s.started_at
                FROM device_camera c
                LEFT JOIN equipment_assets e ON c.asset_id = e.asset_id
                LEFT JOIN equipment_location l ON e.location_id = l.location_id
                LEFT JOIN video_simulation s ON s.camera_id = c.id
                ORDER BY c.sort ASC, c.id ASC
                """));
        for (Map<String, Object> row : rows) {
            Integer cameraId = intValue(row.get("cameraId"));
            if (cameraId == null) {
                continue;
            }
            String streamKey = displayStreamKey(row);
            row.put("streamKey", streamKey);
            row.put("hlsUrl", isSimpleKey(streamKey) ? hlsUrl(streamKey) : null);
            row.put("sourceEffective", effectiveSource(str(row.get("source"))));
            row.put("logPath", logPath(cameraId).toString());
            ManagedProcess process = running.get(cameraId);
            boolean alive = process != null && process.process.isAlive();
            row.put("processAlive", alive);
            row.put("pid", alive ? Long.valueOf(process.process.pid()) : null);
            String dbStatus = str(row.get("simStatus"));
            if (alive) {
                row.put("simStatus", "running");
            } else if ("running".equals(dbStatus) || "starting".equals(dbStatus)) {
                row.put("simStatus", "stopped");
            }
        }
        return rows;
    }

    public Map<String, Object> save(Map<String, Object> body) {
        Integer cameraId = intValue(body.getOrDefault("cameraId", body.get("id")));
        if (cameraId == null) {
            throw new IllegalArgumentException("缺少摄像头ID");
        }
        synchronized (lock(cameraId)) {
            Map<String, Object> camera = requireCamera(cameraId);
            String enabledFlag = flag(body.get("enabled"), "1");
            String autoStartFlag = flag(body.get("autoStart"), "0");
            String loopFlag = flag(body.get("loopPlay"), "1");
            String source = trimToNull(body.get("source"));
            String streamKey = trimToNull(body.get("streamKey"));
            if (streamKey == null) {
                streamKey = trimToNull(camera.get("wvpOpenUrl"));
            }
            if (streamKey == null) {
                streamKey = trimToNull(camera.get("assetCode"));
            }
            validateStreamKey(streamKey);
            if (source != null) {
                validateSource(source);
            }

            jdbc.update("""
                    INSERT INTO video_simulation (camera_id, enabled, auto_start, source, loop_play)
                    VALUES (?,?,?,?,?)
                    ON DUPLICATE KEY UPDATE enabled = VALUES(enabled), auto_start = VALUES(auto_start),
                        source = VALUES(source), loop_play = VALUES(loop_play), last_error = NULL
                    """, cameraId, enabledFlag, autoStartFlag, source, loopFlag);
            jdbc.update("UPDATE device_camera SET wvp_open_url = ? WHERE id = ?", streamKey, cameraId);

            boolean wasRunning = isRunning(cameraId);
            if (!"1".equals(enabledFlag)) {
                if (wasRunning) {
                    stop(cameraId);
                }
            } else if (wasRunning) {
                restart(cameraId);
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("cameraId", cameraId);
            result.put("streamKey", streamKey);
            result.put("enabled", enabledFlag);
            result.put("autoStart", autoStartFlag);
            result.put("restarted", wasRunning && "1".equals(enabledFlag));
            return result;
        }
    }

    public Map<String, Object> start(Integer cameraId) {
        synchronized (lock(cameraId)) {
            if (!enabled) {
                throw new IllegalStateException("视频模拟功能已关闭（app.video.simulation.enabled=false）");
            }
            Map<String, Object> camera = requireCamera(cameraId);
            if (!"1".equals(str(camera.get("isEnable")))) {
                throw new IllegalStateException("摄像头已禁用，无法启动模拟推流");
            }
            if (!"1".equals(str(camera.get("simEnabled")))) {
                throw new IllegalStateException("该摄像头未启用视频模拟");
            }
            ensureSimulationRow(cameraId);
            camera = requireCamera(cameraId);

            String streamKey = startStreamKey(camera);
            String rawSource = trimToNull(camera.get("source"));
            String source = resolveSource(rawSource);
            if (!isNetworkSource(source) && !Files.isRegularFile(Paths.get(source))) {
                fail(cameraId, "视频源不存在：" + source, autoStart(camera));
                throw new IllegalStateException("视频源不存在：" + source);
            }
            if (!rtmpReachable()) {
                String error = "nginx-rtmp 未启动或 1935 端口不可达";
                fail(cameraId, error, autoStart(camera));
                throw new IllegalStateException(error);
            }

            ManagedProcess current = running.get(cameraId);
            if (current != null && current.process.isAlive()) {
                return status(cameraId, current);
            }
            if (current != null) {
                running.remove(cameraId);
            }

            List<String> command = buildCommand(source, rawSource, streamKey, loopPlay(camera));
            Path logFile = logPath(cameraId);
            try {
                Files.createDirectories(logFile.getParent());
                ProcessBuilder builder = new ProcessBuilder(command);
                builder.redirectErrorStream(true);
                builder.redirectOutput(ProcessBuilder.Redirect.to(logFile.toFile()));
                Process process = builder.start();
                boolean alive = process.waitFor(1000, TimeUnit.MILLISECONDS);
                if (alive) {
                    int exitCode = process.exitValue();
                    String error = "FFmpeg 启动失败，退出码 " + exitCode + readLogTail(logFile);
                    fail(cameraId, error, autoStart(camera));
                    throw new IllegalStateException(error);
                }
                ManagedProcess managed = new ManagedProcess(process, streamKey, source, LocalDateTime.now(), logFile);
                running.put(cameraId, managed);
                nextRetryAt.remove(cameraId);
                updateStatus(cameraId, "running", null, managed.startedAt);
                log.info("视频模拟已启动: camera={}, key={}, pid={}, source={}",
                        cameraId, streamKey, process.pid(), source);
                scheduleProbe();
                return status(cameraId, managed);
            } catch (IOException e) {
                String error = "启动 FFmpeg 失败：" + e.getMessage();
                fail(cameraId, error, autoStart(camera));
                throw new IllegalStateException(error, e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                String error = "启动 FFmpeg 被中断";
                fail(cameraId, error, autoStart(camera));
                throw new IllegalStateException(error, e);
            }
        }
    }

    public Map<String, Object> stop(Integer cameraId) {
        synchronized (lock(cameraId)) {
            ManagedProcess process = running.remove(cameraId);
            nextRetryAt.remove(cameraId);
            if (process != null) {
                destroy(process.process);
                markCameraOffline(cameraId);
                log.info("视频模拟已停止: camera={}, key={}", cameraId, process.streamKey);
            }
            updateStatus(cameraId, "stopped", null, null);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("cameraId", cameraId);
            result.put("status", "stopped");
            result.put("stopped", process != null);
            return result;
        }
    }

    public Map<String, Object> restart(Integer cameraId) {
        stop(cameraId);
        return start(cameraId);
    }

    public Map<String, Object> startAll() {
        List<Map<String, Object>> cameras = jdbc.queryForList("""
                SELECT c.id
                FROM device_camera c
                JOIN video_simulation s ON s.camera_id = c.id
                WHERE c.is_enable = '1' AND s.enabled = '1'
                ORDER BY c.sort ASC, c.id ASC
                """);
        int started = 0;
        int failed = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();
        for (Map<String, Object> row : cameras) {
            Integer cameraId = intValue(row.get("id"));
            if (cameraId == null) {
                continue;
            }
            if (isRunning(cameraId)) {
                skipped++;
                continue;
            }
            try {
                start(cameraId);
                started++;
            } catch (Exception e) {
                failed++;
                errors.add("摄像头 " + cameraId + "：" + e.getMessage());
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("started", started);
        result.put("failed", failed);
        result.put("skipped", skipped);
        result.put("errors", errors);
        return result;
    }

    public Map<String, Object> stopAll() {
        List<Integer> ids = new ArrayList<>(running.keySet());
        int stopped = 0;
        for (Integer cameraId : ids) {
            try {
                Map<String, Object> result = stop(cameraId);
                if (Boolean.TRUE.equals(result.get("stopped"))) {
                    stopped++;
                }
            } catch (Exception e) {
                log.warn("停止视频模拟失败 camera={}: {}", cameraId, e.getMessage());
            }
        }
        nextRetryAt.clear();
        try {
            jdbc.update("""
                    UPDATE video_simulation
                    SET status = 'stopped', started_at = NULL, last_error = NULL
                    WHERE status IN ('running', 'starting', 'error')
                    """);
        } catch (Exception e) {
            log.warn("重置视频模拟状态失败: {}", e.getMessage());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("stopped", stopped);
        return result;
    }

    public List<Map<String, Object>> sources() {
        LinkedHashSet<Path> files = new LinkedHashSet<>();
        if (Files.isRegularFile(demoPath)) {
            files.add(demoPath);
        }
        if (Files.isDirectory(sourceDirPath)) {
            try (Stream<Path> stream = Files.list(sourceDirPath)) {
                stream.filter(Files::isRegularFile)
                        .filter(this::isVideoFile)
                        .sorted(Comparator.comparing(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)))
                        .forEach(files::add);
            } catch (IOException e) {
                log.warn("扫描视频源目录失败: {}", e.getMessage());
            }
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Path file : files) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", file.getFileName().toString() + (file.equals(demoPath) ? "（内置演示）" : ""));
            item.put("path", file.toAbsolutePath().normalize().toString());
            item.put("builtin", file.equals(demoPath));
            result.add(item);
        }
        return result;
    }

    public Map<String, Object> systemStatus() {
        boolean ffmpeg = Files.isRegularFile(Paths.get(ffmpegPath)) || "ffmpeg".equalsIgnoreCase(ffmpegPath);
        boolean nginx = rtmpReachable();
        boolean ai = aiReachable();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("simulationEnabled", enabled);
        result.put("ffmpeg", ffmpeg);
        result.put("nginx", nginx);
        result.put("ai", ai);
        result.put("ffmpegPath", ffmpegPath);
        result.put("rtmpBaseUrl", rtmpBaseUrl);
        result.put("hlsBaseUrl", hlsBaseUrl);
        result.put("sourceDir", sourceDirPath.toString());
        result.put("sourceDirExists", Files.isDirectory(sourceDirPath));
        result.put("running", running.size());
        return result;
    }

    // ============================ 生命周期 ============================

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!enabled) {
            return;
        }
        try {
            jdbc.update("""
                    UPDATE video_simulation
                    SET status = 'stopped', started_at = NULL, last_error = NULL
                    WHERE status IN ('running', 'starting', 'error')
                    """);
        } catch (Exception e) {
            log.warn("初始化视频模拟状态失败（请确认已导入完整 db_build_safe.sql）: {}", e.getMessage());
            return;
        }
        try {
            helper.schedule(this::startAutoCameras, startDelayMs, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ignore) {
            // 应用正在关闭
        }
    }

    @Scheduled(fixedDelayString = "${app.video.simulation.health-interval-ms:10000}", initialDelay = 15000)
    public void healthCheck() {
        if (!enabled) {
            return;
        }
        for (Map.Entry<Integer, ManagedProcess> entry : new ArrayList<>(running.entrySet())) {
            Integer cameraId = entry.getKey();
            ManagedProcess managed = entry.getValue();
            if (managed.process.isAlive()) {
                continue;
            }
            running.remove(cameraId);
            int exitCode = managed.process.exitValue();
            String error = "FFmpeg 已退出，退出码 " + exitCode + readLogTail(managed.logFile);
            updateStatus(cameraId, "error", error, null);
            markCameraOffline(cameraId);
            log.warn("视频模拟异常退出: camera={}, key={}, code={}", cameraId, managed.streamKey, exitCode);
            if (autoStartById(cameraId)) {
                nextRetryAt.put(cameraId, System.currentTimeMillis() + retryIntervalMs);
            }
        }

        long now = System.currentTimeMillis();
        for (Integer cameraId : new ArrayList<>(nextRetryAt.keySet())) {
            Long retryAt = nextRetryAt.get(cameraId);
            if (retryAt == null || retryAt > now) {
                continue;
            }
            nextRetryAt.remove(cameraId);
            if (!autoStartById(cameraId) || isRunning(cameraId)) {
                continue;
            }
            try {
                log.info("重试启动视频模拟: camera={}", cameraId);
                start(cameraId);
            } catch (Exception e) {
                log.warn("重试视频模拟失败 camera={}: {}", cameraId, e.getMessage());
            }
        }
    }

    @PreDestroy
    public void shutdown() {
        helper.shutdownNow();
        for (ManagedProcess managed : running.values()) {
            destroy(managed.process);
        }
        running.clear();
        nextRetryAt.clear();
        try {
            jdbc.update("""
                    UPDATE video_simulation
                    SET status = 'stopped', started_at = NULL
                    WHERE status IN ('running', 'starting')
                    """);
        } catch (Exception ignore) {
            // 数据库可能已关闭
        }
    }

    private void startAutoCameras() {
        List<Map<String, Object>> cameras;
        try {
            cameras = jdbc.queryForList("""
                    SELECT c.id
                    FROM device_camera c
                    JOIN video_simulation s ON s.camera_id = c.id
                    WHERE c.is_enable = '1' AND s.enabled = '1' AND s.auto_start = '1'
                    ORDER BY c.sort ASC, c.id ASC
                    """);
        } catch (Exception e) {
            log.warn("读取自动启动视频模拟配置失败: {}", e.getMessage());
            return;
        }
        for (Map<String, Object> row : cameras) {
            Integer cameraId = intValue(row.get("id"));
            if (cameraId == null) {
                continue;
            }
            try {
                start(cameraId);
            } catch (Exception e) {
                log.warn("自动启动视频模拟失败 camera={}: {}", cameraId, e.getMessage());
            }
        }
    }

    // ============================ 进程与状态 ============================

    private List<String> buildCommand(String source, String rawSource, String streamKey, boolean loop) {
        List<String> command = new ArrayList<>();
        command.add(ffmpegPath);
        command.add("-hide_banner");
        command.add("-loglevel");
        command.add("warning");
        command.add("-nostdin");
        if (isNetworkSource(rawSource)) {
            if (rawSource != null && rawSource.toLowerCase(Locale.ROOT).startsWith("rtsp://")) {
                command.add("-rtsp_transport");
                command.add("tcp");
            }
        } else {
            command.add("-re");
            if (loop) {
                command.add("-stream_loop");
                command.add("-1");
            }
        }
        command.add("-i");
        command.add(source);
        command.add("-c");
        command.add("copy");
        command.add("-f");
        command.add("flv");
        command.add(rtmpBaseUrl + "/" + streamKey);
        return command;
    }

    private Map<String, Object> status(Integer cameraId, ManagedProcess process) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("cameraId", cameraId);
        result.put("status", process.process.isAlive() ? "running" : "error");
        result.put("pid", process.process.pid());
        result.put("streamKey", process.streamKey);
        result.put("hlsUrl", hlsUrl(process.streamKey));
        result.put("logPath", process.logFile.toString());
        result.put("startedAt", process.startedAt);
        return result;
    }

    private boolean isRunning(Integer cameraId) {
        ManagedProcess process = running.get(cameraId);
        return process != null && process.process.isAlive();
    }

    private void destroy(Process process) {
        if (process == null || !process.isAlive()) {
            return;
        }
        process.destroy();
        try {
            if (!process.waitFor(2, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        }
    }

    private void scheduleProbe() {
        try {
            helper.schedule(() -> {
                try {
                    cameraStatusService.probe();
                } catch (Exception e) {
                    log.warn("视频模拟启动后刷新摄像头状态失败: {}", e.getMessage());
                }
            }, 10, TimeUnit.SECONDS);
        } catch (RejectedExecutionException ignore) {
            // 应用正在关闭
        }
    }

    private void fail(Integer cameraId, String error, boolean autoStart) {
        running.remove(cameraId);
        String message = truncate(error, 500);
        updateStatus(cameraId, "error", message, null);
        markCameraOffline(cameraId);
        if (autoStart) {
            nextRetryAt.put(cameraId, System.currentTimeMillis() + retryIntervalMs);
        }
        log.warn("视频模拟启动失败 camera={}: {}", cameraId, message);
    }

    private void updateStatus(Integer cameraId, String status, String error, LocalDateTime startedAt) {
        try {
            jdbc.update("""
                    UPDATE video_simulation
                    SET status = ?, last_error = ?, started_at = ?
                    WHERE camera_id = ?
                    """, status, error == null ? null : truncate(error, 500),
                    startedAt == null ? null : Timestamp.valueOf(startedAt), cameraId);
        } catch (Exception e) {
            log.warn("更新视频模拟状态失败 camera={}: {}", cameraId, e.getMessage());
        }
    }

    private void markCameraOffline(Integer cameraId) {
        try {
            jdbc.update("UPDATE device_camera SET status = '0' WHERE id = ?", cameraId);
        } catch (Exception e) {
            log.warn("更新摄像头离线状态失败 camera={}: {}", cameraId, e.getMessage());
        }
    }

    private void ensureSimulationRow(Integer cameraId) {
        try {
            jdbc.update("""
                    INSERT IGNORE INTO video_simulation (camera_id, enabled, auto_start, loop_play, status)
                    VALUES (?, '1', '0', '1', 'stopped')
                    """, cameraId);
        } catch (Exception e) {
            log.warn("补建视频模拟配置失败 camera={}: {}", cameraId, e.getMessage());
        }
    }

    // ============================ 配置与校验 ============================

    private Map<String, Object> requireCamera(Integer cameraId) {
        List<Map<String, Object>> rows = DbUtil.camelList(jdbc.queryForList("""
                SELECT c.id AS camera_id, c.asset_id, c.status AS camera_status, c.is_enable,
                       c.wvp_open_url, c.ai_monitor_type,
                       e.asset_name, e.asset_code, e.location_id, l.location_name,
                       COALESCE(s.enabled, '1') AS sim_enabled,
                       COALESCE(s.auto_start, '0') AS auto_start,
                       s.source, COALESCE(s.loop_play, '1') AS loop_play,
                       COALESCE(s.status, 'stopped') AS sim_status
                FROM device_camera c
                LEFT JOIN equipment_assets e ON c.asset_id = e.asset_id
                LEFT JOIN equipment_location l ON e.location_id = l.location_id
                LEFT JOIN video_simulation s ON s.camera_id = c.id
                WHERE c.id = ?
                """, cameraId));
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("摄像头不存在：" + cameraId);
        }
        return rows.get(0);
    }

    private String startStreamKey(Map<String, Object> camera) {
        String value = trimToNull(camera.get("wvpOpenUrl"));
        if (value == null) {
            value = trimToNull(camera.get("assetCode"));
        }
        validateStreamKey(value);
        return value;
    }

    private String displayStreamKey(Map<String, Object> row) {
        String value = trimToNull(row.get("wvpOpenUrl"));
        if (value == null) {
            value = trimToNull(row.get("assetCode"));
        }
        return value;
    }

    private void validateStreamKey(String streamKey) {
        if (streamKey == null || !STREAM_KEY.matcher(streamKey).matches()) {
            throw new IllegalArgumentException("推流码只能是字母、数字、下划线或短横线（1-64 位）");
        }
    }

    static boolean validStreamKey(String streamKey) {
        return streamKey != null && STREAM_KEY.matcher(streamKey).matches();
    }

    private void validateSource(String source) {
        if (isNetworkSource(source)) {
            String lower = source.toLowerCase(Locale.ROOT);
            if (!(lower.startsWith("http://") || lower.startsWith("https://")
                    || lower.startsWith("rtsp://") || lower.startsWith("rtmp://"))) {
                throw new IllegalArgumentException("视频源只支持 http/https/rtsp/rtmp 或本地文件");
            }
            return;
        }
        String resolved = resolveSource(source);
        if (!Files.isRegularFile(Paths.get(resolved))) {
            throw new IllegalArgumentException("视频源不存在：" + resolved);
        }
    }

    private String resolveSource(String rawSource) {
        String value = trimToNull(rawSource);
        if (value == null) {
            return demoPath.toString();
        }
        if (isNetworkSource(value)) {
            return value;
        }
        Path path = Paths.get(value);
        if (!path.isAbsolute()) {
            Path inSourceDir = sourceDirPath.resolve(value).normalize();
            if (Files.isRegularFile(inSourceDir)) {
                return inSourceDir.toString();
            }
            path = path.toAbsolutePath();
        }
        return path.normalize().toString();
    }

    private String effectiveSource(String rawSource) {
        String value = trimToNull(rawSource);
        if (value == null) {
            return demoPath.toString();
        }
        return resolveSource(value);
    }

    private boolean isNetworkSource(String source) {
        if (source == null) {
            return false;
        }
        String lower = source.toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("rtsp://") || lower.startsWith("rtmp://");
    }

    private boolean isVideoFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return VIDEO_EXTENSIONS.stream().anyMatch(name::endsWith);
    }

    private boolean loopPlay(Map<String, Object> camera) {
        return "1".equals(str(camera.get("loopPlay")));
    }

    private boolean autoStart(Map<String, Object> camera) {
        return "1".equals(str(camera.get("autoStart")));
    }

    private boolean autoStartById(Integer cameraId) {
        try {
            Map<String, Object> camera = requireCamera(cameraId);
            return "1".equals(str(camera.get("simEnabled"))) && autoStart(camera);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean rtmpReachable() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(rtmpHost, rtmpPort), 1200);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean aiReachable() {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(aiBaseUrl + "/health"))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            return response.statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

    private String readLogTail(Path logFile) {
        try {
            if (!Files.isRegularFile(logFile)) {
                return "";
            }
            String content = Files.readString(logFile, StandardCharsets.UTF_8);
            if (content.isBlank()) {
                return "";
            }
            String tail = content.length() > 700 ? content.substring(content.length() - 700) : content;
            tail = tail.replace("\r", " ").replace("\n", " ").trim();
            return tail.isBlank() ? "" : "：" + tail;
        } catch (Exception e) {
            return "";
        }
    }

    private Path logPath(Integer cameraId) {
        return logDirPath.resolve("camera-" + cameraId + ".log");
    }

    private Object lock(Integer cameraId) {
        return cameraLocks.computeIfAbsent(cameraId, key -> new Object());
    }

    private String hlsUrl(String streamKey) {
        return hlsBaseUrl + "/" + streamKey + "/index.m3u8";
    }

    private boolean isSimpleKey(String value) {
        return value != null && STREAM_KEY.matcher(value).matches();
    }

    private static String flag(Object value, String defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        String text = value.toString().trim().toLowerCase(Locale.ROOT);
        if ("1".equals(text) || "true".equals(text)) {
            return "1";
        }
        if ("0".equals(text) || "false".equals(text)) {
            return "0";
        }
        return defaultValue;
    }

    private static Integer intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value != null) {
            try {
                return Integer.valueOf(value.toString());
            } catch (NumberFormatException ignore) {
                // ignore
            }
        }
        return null;
    }

    private static String str(Object value) {
        return value == null ? null : value.toString();
    }

    private static String trimToNull(Object value) {
        String text = value == null ? null : value.toString().trim();
        return text == null || text.isEmpty() ? null : text;
    }

    private static String trimTrailingSlash(String value) {
        return value == null ? "" : value.trim().replaceAll("/+$", "");
    }

    private static String cleanPath(String value) {
        String text = value == null ? "ffmpeg" : value.trim();
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            text = text.substring(1, text.length() - 1);
        }
        return text;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private record ManagedProcess(Process process, String streamKey, String source,
                                  LocalDateTime startedAt, Path logFile) {
    }
}
