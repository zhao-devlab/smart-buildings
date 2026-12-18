package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.DeviceService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/hfAndDfp")
public class HfAndDfpController {

    private static final Integer HF_TYPE_ID = 147;
    private static final Integer DFP_TYPE_ID = 148;

    private final DeviceService deviceService;

    public HfAndDfpController(DeviceService deviceService) {
        this.deviceService = deviceService;
    }

    @PostMapping("/hfList")
    public Result<List<Map<String, Object>>> hfList() {
        return Result.ok(deviceService.listByType(HF_TYPE_ID));
    }

    @PostMapping("/dfpList")
    public Result<List<Map<String, Object>>> dfpList() {
        return Result.ok(deviceService.listByType(DFP_TYPE_ID));
    }

    @PostMapping("/monitor/{assetId}")
    public Result<Map<String, Object>> monitor(@PathVariable Integer assetId) {
        return Result.ok(deviceService.hfDfpMonitor(assetId));
    }

    @PostMapping("/alarm/{assetId}")
    public Result<Map<String, Object>> alarm(@PathVariable Integer assetId) {
        return Result.ok(deviceService.hfDfpAlarm(assetId));
    }
}
