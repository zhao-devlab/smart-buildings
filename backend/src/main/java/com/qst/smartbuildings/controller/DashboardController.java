package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.DashboardService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @PostMapping("/dashboard/getDashboardData")
    public Result<Map<String, Object>> getDashboardData() {
        return Result.ok(dashboardService.getDashboardData());
    }

    @PostMapping("/buildView/overview")
    public Result<Map<String, Object>> overview() {
        return Result.ok(dashboardService.buildViewOverview());
    }
}
