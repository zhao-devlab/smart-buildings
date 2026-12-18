package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.common.AuthConst;
import com.qst.smartbuildings.entity.EquipmentAssets;
import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.EquipmentService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/equipmentAssets")
public class EquipmentAssetsController {

    private final EquipmentService equipmentService;

    public EquipmentAssetsController(EquipmentService equipmentService) {
        this.equipmentService = equipmentService;
    }

    @PostMapping("/list")
    public Result<Map<String, Object>> list(@RequestBody(required = false) Map<String, Object> params) {
        return Result.ok(equipmentService.list(params == null ? Map.of() : params));
    }

    @PostMapping("/get/{assetId}")
    public Result<Map<String, Object>> get(@PathVariable Integer assetId) {
        Map<String, Object> detail = equipmentService.detail(assetId);
        if (detail == null) {
            return Result.error(404, "设备不存在");
        }
        return Result.ok(detail);
    }

    @PostMapping("/save")
    public Result<Void> save(@RequestBody EquipmentAssets asset, HttpServletRequest request) {
        equipmentService.save(asset, currentUserId(request));
        return Result.ok();
    }

    @PostMapping("/delete")
    public Result<Void> delete(@RequestBody Map<String, Object> body) {
        Object id = body.getOrDefault("assetId", body.get("id"));
        if (id == null) {
            return Result.error(400, "缺少设备ID");
        }
        equipmentService.delete(Integer.valueOf(id.toString()));
        return Result.ok();
    }

    @PostMapping("/options")
    public Result<List<Map<String, Object>>> options(@RequestBody(required = false) Map<String, Object> body) {
        Integer typeId = body == null || body.get("typeId") == null ? null
                : Integer.valueOf(body.get("typeId").toString());
        return Result.ok(equipmentService.options(typeId));
    }

    @PostMapping("/typeOptions")
    public Result<Map<String, Object>> typeOptions() {
        return Result.ok(equipmentService.typeOptions());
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
