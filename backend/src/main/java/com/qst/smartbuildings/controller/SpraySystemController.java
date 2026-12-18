package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.common.AuthConst;
import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.entity.SprayTask;
import com.qst.smartbuildings.service.SprayService;
import com.qst.smartbuildings.service.SprayTaskScheduler;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/spraySystem")
public class SpraySystemController {

    private final SprayService sprayService;
    private final SprayTaskScheduler sprayTaskScheduler;

    public SpraySystemController(SprayService sprayService, SprayTaskScheduler sprayTaskScheduler) {
        this.sprayService = sprayService;
        this.sprayTaskScheduler = sprayTaskScheduler;
    }

    @PostMapping("/list")
    public Result<Map<String, Object>> list(@RequestBody(required = false) Map<String, Object> params) {
        return Result.ok(sprayService.records(params == null ? Map.of() : params));
    }

    @PostMapping("/taskList")
    public Result<Map<String, Object>> taskList(@RequestBody(required = false) Map<String, Object> params) {
        return Result.ok(sprayService.tasks(params == null ? Map.of() : params));
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody SprayTask task) {
        sprayService.saveTask(task);
        return Result.ok();
    }

    @PostMapping("/delete")
    public Result<Void> delete(@RequestBody Map<String, Object> body) {
        Object id = body.getOrDefault("id", body.get("taskId"));
        if (id == null) {
            return Result.error(400, "缺少任务ID");
        }
        sprayService.deleteTask(Integer.valueOf(id.toString()));
        return Result.ok();
    }

    @PostMapping("/control")
    public Result<Void> control(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Object equipmentId = body.getOrDefault("equipmentId", body.get("assetId"));
        if (equipmentId == null) {
            return Result.error(400, "缺少喷淋设备ID");
        }
        boolean on = "1".equals(String.valueOf(body.getOrDefault("on", body.getOrDefault("operationType", "1"))))
                || Boolean.TRUE.equals(body.get("on"));
        String reason = body.get("reason") == null ? null : body.get("reason").toString();
        sprayService.control(Integer.valueOf(equipmentId.toString()), on, reason, currentUserId(request));
        return Result.ok();
    }

    /** 手动触发一次到期喷淋任务检查 */
    @PostMapping("/runDue")
    public Result<Integer> runDue() {
        return Result.ok(sprayTaskScheduler.runDue());
    }

    @PostMapping("/lastStatus")
    public Result<Map<String, Object>> lastStatus(@RequestBody(required = false) Map<String, Object> body) {
        Integer equipmentId = body == null || body.get("equipmentId") == null ? null
                : Integer.valueOf(body.get("equipmentId").toString());
        return Result.ok(sprayService.lastStatus(equipmentId));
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
