package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.common.AuthConst;
import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.AlertService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/aiAlert")
public class AiAlertController {

    private final AlertService alertService;

    public AiAlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    @PostMapping("/selectPage")
    public Result<Map<String, Object>> selectPage(@RequestBody(required = false) Map<String, Object> params) {
        return Result.ok(alertService.aiAlerts(params == null ? Map.of() : params));
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Object id = body.getOrDefault("id", body.get("alertId"));
        if (id == null) {
            return Result.error(400, "缺少告警ID");
        }
        alertService.handleAiAlert(Integer.valueOf(id.toString()), body, currentUserId(request));
        return Result.ok();
    }

    @PostMapping("/batchUpdate")
    public Result<Integer> batchUpdate(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Object raw = body == null ? null : body.get("ids");
        List<Integer> ids = raw instanceof List<?> list
                ? list.stream().filter(item -> item != null)
                .map(item -> Integer.valueOf(item.toString())).toList()
                : List.of();
        if (ids.isEmpty()) {
            return Result.error(400, "请选择需要处理的告警");
        }
        return Result.ok(alertService.batchHandleAiAlerts(ids, body, currentUserId(request)));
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
