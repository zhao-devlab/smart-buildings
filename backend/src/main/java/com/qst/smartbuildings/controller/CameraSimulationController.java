package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.VideoSimulationService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 视频模拟：按摄像头配置启动/停止 FFmpeg 推流，模拟真实摄像头视频信号。
 */
@RestController
@RequestMapping("/cameraSimulation")
public class CameraSimulationController {

    private final VideoSimulationService videoSimulationService;

    public CameraSimulationController(VideoSimulationService videoSimulationService) {
        this.videoSimulationService = videoSimulationService;
    }

    @PostMapping("/list")
    public Result<List<Map<String, Object>>> list() {
        return Result.ok(videoSimulationService.list());
    }

    @PostMapping("/save")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        return Result.ok(videoSimulationService.save(body == null ? Map.of() : body));
    }

    @PostMapping("/start")
    public Result<Map<String, Object>> start(@RequestBody(required = false) Map<String, Object> body) {
        Integer cameraId = cameraId(body);
        if (cameraId == null) {
            return Result.error(400, "缺少摄像头ID");
        }
        return Result.ok(videoSimulationService.start(cameraId));
    }

    @PostMapping("/stop")
    public Result<Map<String, Object>> stop(@RequestBody(required = false) Map<String, Object> body) {
        Integer cameraId = cameraId(body);
        if (cameraId == null) {
            return Result.error(400, "缺少摄像头ID");
        }
        return Result.ok(videoSimulationService.stop(cameraId));
    }

    @PostMapping("/restart")
    public Result<Map<String, Object>> restart(@RequestBody(required = false) Map<String, Object> body) {
        Integer cameraId = cameraId(body);
        if (cameraId == null) {
            return Result.error(400, "缺少摄像头ID");
        }
        return Result.ok(videoSimulationService.restart(cameraId));
    }

    @PostMapping("/startAll")
    public Result<Map<String, Object>> startAll() {
        return Result.ok(videoSimulationService.startAll());
    }

    @PostMapping("/stopAll")
    public Result<Map<String, Object>> stopAll() {
        return Result.ok(videoSimulationService.stopAll());
    }

    @PostMapping("/sources")
    public Result<List<Map<String, Object>>> sources() {
        return Result.ok(videoSimulationService.sources());
    }

    @PostMapping("/system")
    public Result<Map<String, Object>> system() {
        return Result.ok(videoSimulationService.systemStatus());
    }

    private Integer cameraId(Map<String, Object> body) {
        if (body == null) {
            return null;
        }
        Object value = body.getOrDefault("cameraId", body.get("id"));
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
