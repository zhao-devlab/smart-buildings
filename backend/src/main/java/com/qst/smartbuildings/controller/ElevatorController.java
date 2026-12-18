package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.DeviceService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/elevator")
public class ElevatorController {

    private static final Integer ELEVATOR_TYPE_ID = 115;

    private final DeviceService deviceService;

    public ElevatorController(DeviceService deviceService) {
        this.deviceService = deviceService;
    }

    @PostMapping("/selectAllElevator")
    public Result<List<Map<String, Object>>> selectAllElevator() {
        return Result.ok(deviceService.listByType(ELEVATOR_TYPE_ID));
    }

    @PostMapping("/getData/{assetId}")
    public Result<Map<String, Object>> getData(@PathVariable Integer assetId) {
        return Result.ok(deviceService.elevatorAnalysis(assetId));
    }

    @PostMapping("/getElevatorAlarmInfo/{assetId}")
    public Result<Map<String, Object>> getElevatorAlarmInfo(@PathVariable Integer assetId) {
        return Result.ok(deviceService.elevatorAlarm(assetId));
    }
}
