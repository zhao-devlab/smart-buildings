package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.common.AuthConst;
import com.qst.smartbuildings.entity.EnvironmentMonitorPoint;
import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.MonitorPointService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/environmentMonitorPoint")
public class EnvironmentMonitorPointController {

    private final MonitorPointService monitorPointService;

    public EnvironmentMonitorPointController(MonitorPointService monitorPointService) {
        this.monitorPointService = monitorPointService;
    }

    @PostMapping("/list")
    public Result<List<Map<String, Object>>> list() {
        return Result.ok(monitorPointService.envPointList());
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody EnvironmentMonitorPoint point, HttpServletRequest request) {
        monitorPointService.saveOrUpdateEnv(point, currentUserId(request));
        return Result.ok();
    }

    private Long currentUserId(HttpServletRequest request) {
        @SuppressWarnings("unchecked")
        Map<String, Object> claims = (Map<String, Object>) request.getAttribute(AuthConst.CURRENT_USER);
        if (claims == null || claims.get("userId") == null) {
            return 1L;
        }
        return Long.valueOf(claims.get("userId").toString());
    }
}
