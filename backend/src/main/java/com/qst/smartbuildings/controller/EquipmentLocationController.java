package com.qst.smartbuildings.controller;

import com.qst.smartbuildings.common.AuthConst;
import com.qst.smartbuildings.entity.EquipmentLocation;
import com.qst.smartbuildings.entity.Result;
import com.qst.smartbuildings.service.TreeService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/equipmentLocation")
public class EquipmentLocationController {

    private final TreeService treeService;

    public EquipmentLocationController(TreeService treeService) {
        this.treeService = treeService;
    }

    @PostMapping("/queryTreeList")
    public Result<List<Map<String, Object>>> queryTreeList() {
        return Result.ok(treeService.locationTree());
    }

    @PostMapping("/save")
    public Result<Void> save(@RequestBody EquipmentLocation location, HttpServletRequest request) {
        treeService.saveLocation(location, currentUserId(request));
        return Result.ok();
    }

    @PostMapping("/delete")
    public Result<Void> delete(@RequestBody Map<String, Object> body) {
        Object id = body.getOrDefault("locationId", body.get("id"));
        if (id == null) {
            return Result.error(400, "缺少位置ID");
        }
        treeService.deleteLocation(Integer.valueOf(id.toString()));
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
