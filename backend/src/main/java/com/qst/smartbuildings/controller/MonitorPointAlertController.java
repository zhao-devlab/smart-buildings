package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.common.AuthConst;
import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.AlertService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/monitorPointAlert")
public class MonitorPointAlertController {

    private final AlertService alertService;

    public MonitorPointAlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    @PostMapping("/selectPage")
    public Result<Map<String, Object>> selectPage(@RequestBody(required = false) Map<String, Object> params) {
        return Result.ok(alertService.monitorAlerts(params == null ? Map.of() : params));
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Object id = body.getOrDefault("id", body.get("alertId"));
        if (id == null) {
            return Result.error(400, "缺少报警ID");
        }
        alertService.handleAlert(Integer.valueOf(id.toString()), body, currentUserId(request));
        return Result.ok();
    }

    @PostMapping("/summary")
    public Result<Map<String, Object>> summary() {
        return Result.ok(alertService.alertCenterSummary());
    }

    @PostMapping("/batchUpdate")
    public Result<Integer> batchUpdate(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        List<Integer> ids = ids(body);
        if (ids.isEmpty()) {
            return Result.error(400, "请选择需要处理的报警");
        }
        return Result.ok(alertService.batchHandleAlerts(ids, body, currentUserId(request)));
    }

    @PostMapping("/stats")
    public Result<Map<String, Object>> stats(@RequestBody(required = false) Map<String, Object> body) {
        Integer equipmentId = body == null || body.get("equipmentId") == null ? null
                : Integer.valueOf(body.get("equipmentId").toString());
        return Result.ok(alertService.alertStats(equipmentId));
    }

    @PostMapping("/trend")
    public Result<List<Map<String, Object>>> trend(@RequestBody(required = false) Map<String, Object> body) {
        int days = body == null || body.get("days") == null ? 7 : Integer.parseInt(body.get("days").toString());
        Integer equipmentId = body == null || body.get("equipmentId") == null ? null
                : Integer.valueOf(body.get("equipmentId").toString());
        return Result.ok(alertService.alertTrend(days, equipmentId));
    }

    private List<Integer> ids(Map<String, Object> body) {
        Object raw = body == null ? null : body.get("ids");
        if (raw instanceof List<?> list) {
            return list.stream()
                    .filter(item -> item != null)
                    .map(item -> Integer.valueOf(item.toString()))
                    .toList();
        }
        return List.of();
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
