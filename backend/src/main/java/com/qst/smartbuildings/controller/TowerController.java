package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.DeviceService;
import com.qst.smartbuildings.service.TowerAiRiskService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/tower")
public class TowerController {

    private static final Integer TOWER_TYPE_ID = 145;

    private final DeviceService deviceService;
    private final TowerAiRiskService towerAiRiskService;

    public TowerController(DeviceService deviceService, TowerAiRiskService towerAiRiskService) {
        this.deviceService = deviceService;
        this.towerAiRiskService = towerAiRiskService;
    }

    @PostMapping("/selectAllTower")
    public Result<List<Map<String, Object>>> selectAllTower() {
        return Result.ok(deviceService.listByType(TOWER_TYPE_ID));
    }

    @PostMapping("/getData/{assetId}")
    public Result<Map<String, Object>> getData(@PathVariable Integer assetId) {
        return Result.ok(deviceService.towerAnalysis(assetId));
    }

    @PostMapping("/getTowerAlarmInfo/{assetId}")
    public Result<Map<String, Object>> getTowerAlarmInfo(@PathVariable Integer assetId) {
        return Result.ok(deviceService.towerAlarm(assetId));
    }

    @PostMapping("/getTowerWorkInfo/{assetId}")
    public Result<List<Map<String, Object>>> getTowerWorkInfo(@PathVariable Integer assetId) {
        return Result.ok(deviceService.towerWork(assetId));
    }

    /** 手动触发一次塔机 AI 风险巡检（自动任务每 30 秒也会执行） */
    @PostMapping("/aiCheck")
    public Result<Integer> aiCheck() {
        return Result.ok(towerAiRiskService.check());
    }
}
