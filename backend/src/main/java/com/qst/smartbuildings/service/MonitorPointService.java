package com.qst.smartbuildings.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.qst.smartbuildings.entity.EnvironmentMonitorPoint;
import com.qst.smartbuildings.entity.EquipmentMonitorPoint;
import com.qst.smartbuildings.mapper.EnvironmentMonitorPointMapper;
import com.qst.smartbuildings.mapper.EquipmentMonitorPointMapper;
import com.qst.smartbuildings.util.DbUtil;
import com.qst.smartbuildings.util.ParamUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class MonitorPointService {

    private final JdbcTemplate jdbc;
    private final EquipmentMonitorPointMapper pointMapper;
    private final EnvironmentMonitorPointMapper envPointMapper;

    public MonitorPointService(JdbcTemplate jdbc, EquipmentMonitorPointMapper pointMapper,
                               EnvironmentMonitorPointMapper envPointMapper) {
        this.jdbc = jdbc;
        this.pointMapper = pointMapper;
        this.envPointMapper = envPointMapper;
    }

    public Map<String, Object> list(Map<String, Object> params) {
        int page = ParamUtil.page(params);
        int limit = ParamUtil.limit(params);
        String monitorType = ParamUtil.str(params, "monitorType");
        String pointName = ParamUtil.str(params, "pointName", "keyword");
        Integer equipmentId = ParamUtil.integer(params, "equipmentId");

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (monitorType != null && !monitorType.isBlank()) {
            where.append(" AND p.monitor_type = ? ");
            args.add(monitorType);
        }
        if (pointName != null && !pointName.isBlank()) {
            where.append(" AND p.point_name LIKE ? ");
            args.add(ParamUtil.like(pointName));
        }
        if (equipmentId != null) {
            where.append(" AND p.equipment_id = ? ");
            args.add(equipmentId);
        }
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM equipment_monitor_point p " + where, Long.class, args.toArray());
        String sql = """
                SELECT p.*, a.asset_name, a.asset_code
                FROM equipment_monitor_point p
                LEFT JOIN equipment_assets a ON p.equipment_id = a.asset_id
                """ + where + " ORDER BY p.sort ASC, p.id ASC LIMIT ? OFFSET ?";
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(limit);
        queryArgs.add((page - 1) * limit);
        List<Map<String, Object>> rows = DbUtil.camelList(jdbc.queryForList(sql, queryArgs.toArray()));
        return DbUtil.page(total == null ? 0 : total, page, limit, rows);
    }

    public void saveOrUpdate(EquipmentMonitorPoint point, Long userId) {
        if (point.getPointName() == null || point.getPointName().isBlank()) {
            throw new IllegalArgumentException("监测点名称不能为空");
        }
        if (point.getSort() == null) {
            point.setSort("99");
        }
        if (point.getStatus() == null) {
            point.setStatus("1");
        }
        if (point.getRangeTime() == null) {
            point.setRangeTime(300);
        }
        if (point.getId() == null) {
            point.setCreateTime(LocalDateTime.now());
            point.setCreateUserId(userId == null ? 1L : userId);
            pointMapper.insert(point);
        } else {
            point.setUpdateTime(LocalDateTime.now());
            point.setUpdateUserId(userId);
            pointMapper.updateById(point);
        }
    }

    public void delete(Integer id) {
        pointMapper.deleteById(id);
    }

    public List<Map<String, Object>> envPointList() {
        return DbUtil.camelList(jdbc.queryForList("""
                SELECT * FROM environment_monitor_point ORDER BY id ASC
                """));
    }

    public void saveOrUpdateEnv(EnvironmentMonitorPoint point, Long userId) {
        if (point.getId() == null) {
            point.setUpdateTime(LocalDateTime.now());
            point.setUpdateUserId(userId == null ? 1L : userId);
            envPointMapper.insert(point);
        } else {
            point.setUpdateTime(LocalDateTime.now());
            point.setUpdateUserId(userId);
            envPointMapper.updateById(point);
        }
    }

    public List<EquipmentMonitorPoint> pointsOfAsset(Integer assetId) {
        return pointMapper.selectList(Wrappers.<EquipmentMonitorPoint>lambdaQuery()
                .eq(EquipmentMonitorPoint::getEquipmentId, assetId)
                .eq(EquipmentMonitorPoint::getStatus, "1")
                .orderByAsc(EquipmentMonitorPoint::getSort));
    }
}
