package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.AlertService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/equipmentOffline")
public class EquipmentOfflineController {

    private final AlertService alertService;

    public EquipmentOfflineController(AlertService alertService) {
        this.alertService = alertService;
    }

    @PostMapping("/selectPage")
    public Result<Map<String, Object>> selectPage(@RequestBody(required = false) Map<String, Object> params) {
        return Result.ok(alertService.offlineRecords(params == null ? Map.of() : params));
    }
}
