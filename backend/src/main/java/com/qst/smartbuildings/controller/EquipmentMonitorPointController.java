package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.common.AuthConst;
import com.qst.smartbuildings.entity.EquipmentMonitorPoint;
import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.MonitorPointService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/equipmentMonitorPoint")
public class EquipmentMonitorPointController {

    private final MonitorPointService monitorPointService;

    public EquipmentMonitorPointController(MonitorPointService monitorPointService) {
        this.monitorPointService = monitorPointService;
    }

    @PostMapping("/list")
    public Result<Map<String, Object>> list(@RequestBody(required = false) Map<String, Object> params) {
        return Result.ok(monitorPointService.list(params == null ? Map.of() : params));
    }

    @PostMapping("/saveOrUpdate")
    public Result<Void> saveOrUpdate(@RequestBody EquipmentMonitorPoint point, HttpServletRequest request) {
        monitorPointService.saveOrUpdate(point, currentUserId(request));
        return Result.ok();
    }

    @PostMapping("/delete")
    public Result<Void> delete(@RequestBody Map<String, Object> body) {
        Object id = body.getOrDefault("id", body.get("pointId"));
        if (id == null) {
            return Result.error(400, "缺少监测点ID");
        }
        monitorPointService.delete(Integer.valueOf(id.toString()));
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
