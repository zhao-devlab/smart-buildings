package com.qst.smartbuildings.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 摄像头在线状态探测：定时请求 HLS 播放列表，成功则置在线，失败置离线。
 * 替代原先手工维护 device_camera.status 的方式。
 */
@Service
public class CameraStatusService {

    private static final Logger log = LoggerFactory.getLogger(CameraStatusService.class);

    private final JdbcTemplate jdbc;
    private final String hlsBaseUrl;
    private final boolean enabled;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public CameraStatusService(JdbcTemplate jdbc,
                               @Value("${app.media.hls-base-url:http://127.0.0.1:8068/hls}") String hlsBaseUrl,
                               @Value("${app.media.status-probe-enabled:true}") boolean enabled) {
        this.jdbc = jdbc;
        this.hlsBaseUrl = hlsBaseUrl;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${app.media.status-probe-interval-ms:30000}", initialDelay = 15000)
    public void scheduledProbe() {
        if (!enabled) {
            return;
        }
        try {
            probe();
        } catch (Exception e) {
            log.warn("摄像头状态探测任务异常: {}", e.getMessage());
        }
    }

    /** 立即探测一次，返回状态发生变化的摄像头数量 */
    public int probe() {
        List<Map<String, Object>> cameras = jdbc.queryForList("""
                SELECT c.id, c.status, c.wvp_open_url, e.asset_code,
                       COALESCE(s.enabled, '0') AS sim_enabled,
                       COALESCE(s.status, 'stopped') AS sim_status
                FROM device_camera c
                LEFT JOIN equipment_assets e ON c.asset_id = e.asset_id
                LEFT JOIN video_simulation s ON s.camera_id = c.id
                WHERE COALESCE(c.is_enable, '1') = '1'
                """);
        int changed = 0;
        for (Map<String, Object> camera : cameras) {
            // 模拟推流已停止/异常时直接判离线，避免 nginx 的 HLS 缓存让摄像头短暂“假在线”
            boolean simStopped = "1".equals(String.valueOf(camera.get("sim_enabled")))
                    && ("stopped".equals(String.valueOf(camera.get("sim_status")))
                    || "error".equals(String.valueOf(camera.get("sim_status"))));
            String target;
            if (simStopped) {
                target = "0";
            } else {
                String url = streamUrl(camera);
                if (url == null) {
                    continue;
                }
                target = playlistAvailable(url) ? "1" : "0";
            }
            String current = String.valueOf(camera.get("status"));
            if (!target.equals(current)) {
                jdbc.update("UPDATE device_camera SET status = ? WHERE id = ?", target, camera.get("id"));
                changed++;
                log.info("摄像头 {} 状态更新: {} -> {} ({})", camera.get("id"), current, target,
                        simStopped ? "模拟推流已停止" : streamUrl(camera));
            }
        }
        return changed;
    }

    private String streamUrl(Map<String, Object> camera) {
        Object openUrl = camera.get("wvp_open_url");
        String value = openUrl == null ? null : openUrl.toString().trim();
        if (value != null && value.startsWith("http")) {
            return value;
        }
        if (value == null || value.isEmpty()) {
            Object assetCode = camera.get("asset_code");
            if (assetCode == null || assetCode.toString().isBlank()) {
                return null;
            }
            value = assetCode.toString();
        }
        return hlsBaseUrl.replaceAll("/+$", "") + "/" + value + "/index.m3u8";
    }

    private boolean playlistAvailable(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200
                    && response.body() != null
                    && response.body().contains("#EXTM3U");
        } catch (Exception e) {
            return false;
        }
    }
}
