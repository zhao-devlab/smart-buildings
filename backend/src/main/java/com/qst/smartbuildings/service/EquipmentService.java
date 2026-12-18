package com.qst.smartbuildings.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.qst.smartbuildings.entity.EquipmentAssets;
import com.qst.smartbuildings.entity.EquipmentLocation;
import com.qst.smartbuildings.entity.EquipmentType;
import com.qst.smartbuildings.mapper.EquipmentAssetsMapper;
import com.qst.smartbuildings.mapper.EquipmentLocationMapper;
import com.qst.smartbuildings.mapper.EquipmentTypeMapper;
import com.qst.smartbuildings.util.DbUtil;
import com.qst.smartbuildings.util.ParamUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class EquipmentService {

    private final JdbcTemplate jdbc;
    private final TreeService treeService;
    private final EquipmentAssetsMapper assetsMapper;
    private final EquipmentTypeMapper typeMapper;
    private final EquipmentLocationMapper locationMapper;

    public EquipmentService(JdbcTemplate jdbc, TreeService treeService, EquipmentAssetsMapper assetsMapper,
                            EquipmentTypeMapper typeMapper, EquipmentLocationMapper locationMapper) {
        this.jdbc = jdbc;
        this.treeService = treeService;
        this.assetsMapper = assetsMapper;
        this.typeMapper = typeMapper;
        this.locationMapper = locationMapper;
    }

    public Map<String, Object> list(Map<String, Object> params) {
        int page = ParamUtil.page(params);
        int limit = ParamUtil.limit(params);
        Integer typeId = ParamUtil.integer(params, "typeId");
        Integer locationId = ParamUtil.integer(params, "locationId");
        String keyword = ParamUtil.str(params, "keyword", "assetName", "name");
        String offlineStatus = ParamUtil.str(params, "offlineStatus");
        String openStatus = ParamUtil.str(params, "openStatus");

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (typeId != null) {
            List<Integer> ids = treeService.typeIdsWithChildren(typeId);
            where.append(" AND a.type_id IN (").append(placeholders(ids.size())).append(") ");
            args.addAll(ids);
        }
        if (locationId != null) {
            List<Integer> ids = treeService.locationIdsWithChildren(locationId);
            where.append(" AND a.location_id IN (").append(placeholders(ids.size())).append(") ");
            args.addAll(ids);
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (a.asset_name LIKE ? OR a.asset_code LIKE ?) ");
            args.add(ParamUtil.like(keyword));
            args.add(ParamUtil.like(keyword));
        }
        if (offlineStatus != null && !offlineStatus.isBlank()) {
            where.append(" AND a.offline_status = ? ");
            args.add(offlineStatus);
        }
        if (openStatus != null && !openStatus.isBlank()) {
            where.append(" AND a.open_status = ? ");
            args.add(openStatus);
        }

        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM equipment_assets a " + where, Long.class, args.toArray());
        String sql = """
                SELECT a.asset_id, a.asset_code, a.asset_name, a.location_id, l.location_name,
                       a.type_id, t.type_name, a.brand, a.specification, a.model, a.status, a.sort,
                       a.level, a.platform, a.platform_eq_code, a.offline_status, a.open_status, a.offline_date,
                       a.plane_coordinate, a.plane_coordinate_pc, a.remarks
                FROM equipment_assets a
                LEFT JOIN equipment_type t ON a.type_id = t.type_id
                LEFT JOIN equipment_location l ON a.location_id = l.location_id
                """ + where + " ORDER BY a.sort ASC, a.asset_id ASC LIMIT ? OFFSET ?";
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(limit);
        queryArgs.add((page - 1) * limit);
        List<Map<String, Object>> rows = DbUtil.camelList(jdbc.queryForList(sql, queryArgs.toArray()));
        return DbUtil.page(total == null ? 0 : total, page, limit, rows);
    }

    private String placeholders(int n) {
        return String.join(",", java.util.Collections.nCopies(n, "?"));
    }

    public Map<String, Object> detail(Integer assetId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT a.*, t.type_name, l.location_name
                FROM equipment_assets a
                LEFT JOIN equipment_type t ON a.type_id = t.type_id
                LEFT JOIN equipment_location l ON a.location_id = l.location_id
                WHERE a.asset_id = ?
                """, assetId);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> result = DbUtil.camel(rows.get(0));
        List<Map<String, Object>> tower = jdbc.queryForList(
                "SELECT * FROM tower_info WHERE asset_id = ? LIMIT 1", assetId);
        List<Map<String, Object>> elevator = jdbc.queryForList(
                "SELECT * FROM elevator_info WHERE asset_id = ? LIMIT 1", assetId);
        List<Map<String, Object>> camera = jdbc.queryForList(
                "SELECT * FROM device_camera WHERE asset_id = ? LIMIT 1", assetId);
        result.put("towerInfo", tower.isEmpty() ? null : DbUtil.camel(tower.get(0)));
        result.put("elevatorInfo", elevator.isEmpty() ? null : DbUtil.camel(elevator.get(0)));
        result.put("cameraInfo", camera.isEmpty() ? null : DbUtil.camel(camera.get(0)));
        return result;
    }

    public void save(EquipmentAssets asset, Long userId) {
        if (asset.getAssetId() == null) {
            if (asset.getAssetName() == null || asset.getAssetName().isBlank()) {
                throw new IllegalArgumentException("设备名称不能为空");
            }
            if (asset.getAssetCode() == null || asset.getAssetCode().isBlank()) {
                asset.setAssetCode("EQ" + System.currentTimeMillis());
            }
            asset.setCreateTime(LocalDateTime.now());
            asset.setCreateUserId(userId == null ? 1L : userId);
            if (asset.getStatus() == null) {
                asset.setStatus("1");
            }
            if (asset.getSort() == null) {
                asset.setSort(99);
            }
            if (asset.getOfflineStatus() == null) {
                asset.setOfflineStatus("0");
            }
            if (asset.getOpenStatus() == null) {
                asset.setOpenStatus("1");
            }
            if (asset.getTypeId() == null) {
                throw new IllegalArgumentException("请选择设备类型");
            }
            assetsMapper.insert(asset);
        } else {
            if (asset.getAssetName() != null && asset.getAssetName().isBlank()) {
                throw new IllegalArgumentException("设备名称不能为空");
            }
            asset.setUpdateTime(LocalDateTime.now());
            asset.setUpdateUserId(userId);
            assetsMapper.updateById(asset);
        }
    }

    public void delete(Integer assetId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM monitor_point_alert WHERE equipment_id = ? AND handle_state = '0'",
                Integer.class, assetId);
        if (count != null && count > 0) {
            throw new IllegalArgumentException("该设备存在未处理的报警，无法删除");
        }
        assetsMapper.deleteById(assetId);
        // 同步清理该设备的专属配置，避免监测点页面出现孤立数据
        jdbc.update("DELETE FROM equipment_monitor_point WHERE equipment_id = ?", assetId);
        jdbc.update("DELETE FROM device_camera WHERE asset_id = ?", assetId);
        jdbc.update("DELETE FROM tower_info WHERE asset_id = ?", assetId);
        jdbc.update("DELETE FROM elevator_info WHERE asset_id = ?", assetId);
    }

    public List<Map<String, Object>> options(Integer typeId) {
        StringBuilder sql = new StringBuilder("""
                SELECT asset_id, asset_code, asset_name, type_id, platform_eq_code, offline_status
                FROM equipment_assets WHERE 1=1
                """);
        List<Object> args = new ArrayList<>();
        if (typeId != null) {
            List<Integer> ids = treeService.typeIdsWithChildren(typeId);
            sql.append(" AND type_id IN (").append(placeholders(ids.size())).append(")");
            args.addAll(ids);
        }
        sql.append(" ORDER BY sort ASC, asset_id ASC");
        return DbUtil.camelList(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    public List<Map<String, Object>> listByType(Integer typeId) {
        return DbUtil.camelList(jdbc.queryForList("""
                SELECT a.asset_id, a.asset_code, a.asset_name, a.type_id, t.type_name,
                       a.location_id, l.location_name, a.platform_eq_code, a.offline_status,
                       a.offline_date, a.plane_coordinate
                FROM equipment_assets a
                LEFT JOIN equipment_type t ON a.type_id = t.type_id
                LEFT JOIN equipment_location l ON a.location_id = l.location_id
                WHERE a.type_id = ?
                ORDER BY a.sort ASC, a.asset_id ASC
                """, typeId));
    }

    public EquipmentAssets getEntity(Integer assetId) {
        return assetsMapper.selectById(assetId);
    }

    public List<EquipmentType> allTypes() {
        return typeMapper.selectList(Wrappers.emptyWrapper());
    }

    public List<EquipmentLocation> allLocations() {
        return locationMapper.selectList(Wrappers.emptyWrapper());
    }

    public Map<String, Object> typeOptions() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("types", allTypes());
        result.put("locations", allLocations());
        return result;
    }
}
