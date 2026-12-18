package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.AlertService;
import com.qst.smartbuildings.service.CameraStatusService;
import com.qst.smartbuildings.service.VideoAiMonitorService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/camera")
public class CameraController {

    private final AlertService alertService;
    private final CameraStatusService cameraStatusService;
    private final VideoAiMonitorService videoAiMonitorService;
    private final String hlsBaseUrl;

    public CameraController(AlertService alertService, CameraStatusService cameraStatusService,
                            VideoAiMonitorService videoAiMonitorService,
                            @Value("${app.media.hls-base-url:http://127.0.0.1:8068/hls}") String hlsBaseUrl) {
        this.alertService = alertService;
        this.cameraStatusService = cameraStatusService;
        this.videoAiMonitorService = videoAiMonitorService;
        this.hlsBaseUrl = hlsBaseUrl;
    }

    @PostMapping("/list")
    public Result<Map<String, Object>> list(@RequestBody(required = false) Map<String, Object> params) {
        Map<String, Object> data = alertService.cameraList(params == null ? Map.of() : params);
        fillStreamUrl(data);
        return Result.ok(data);
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody Map<String, Object> body) {
        alertService.updateCamera(body);
        return Result.ok();
    }

    /** 立即探测一次摄像头流状态 */
    @PostMapping("/refreshStatus")
    public Result<Integer> refreshStatus() {
        return Result.ok(cameraStatusService.probe());
    }

    /** 服务端视频 AI 巡检的最新结果（前端轮询叠加检测框） */
    @PostMapping("/aiResults")
    public Result<Map<Integer, Map<String, Object>>> aiResults() {
        return Result.ok(videoAiMonitorService.latest());
    }

    /**
     * 优先使用 device_camera.wvp_open_url；为空时按 assetCode 拼接 HLS 地址。
     */
    @SuppressWarnings("unchecked")
    private void fillStreamUrl(Map<String, Object> data) {
        Object records = data.get("records");
        if (!(records instanceof List<?> list)) {
            return;
        }
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> raw)) {
                continue;
            }
            Map<String, Object> row = (Map<String, Object>) raw;
            Object openUrl = row.get("wvpOpenUrl");
            String streamUrl = openUrl == null ? null : openUrl.toString().trim();
            if (streamUrl != null && streamUrl.startsWith("http")) {
                // 完整播放地址，直接使用
            } else if (streamUrl != null && !streamUrl.isEmpty()) {
                // wvp_open_url 存的是推流码，例如 live01
                streamUrl = hlsUrl(streamUrl);
            } else {
                Object assetCode = row.get("assetCode");
                if (assetCode != null && !assetCode.toString().isBlank()) {
                    streamUrl = hlsUrl(assetCode.toString());
                }
            }
            row.put("streamUrl", streamUrl);
        }
    }

    private String hlsUrl(String streamKey) {
        return hlsBaseUrl.replaceAll("/+$", "") + "/" + streamKey + "/index.m3u8";
    }
}
