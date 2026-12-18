package com.qst.smartbuildings.service;

import com.qst.smartbuildings.entity.SpraySystem;
import com.qst.smartbuildings.entity.SprayTask;
import com.qst.smartbuildings.mapper.SpraySystemMapper;
import com.qst.smartbuildings.mapper.SprayTaskMapper;
import com.qst.smartbuildings.util.DbUtil;
import com.qst.smartbuildings.util.ParamUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class SprayService {

    private final JdbcTemplate jdbc;
    private final SprayTaskMapper taskMapper;
    private final SpraySystemMapper systemMapper;

    public SprayService(JdbcTemplate jdbc, SprayTaskMapper taskMapper, SpraySystemMapper systemMapper) {
        this.jdbc = jdbc;
        this.taskMapper = taskMapper;
        this.systemMapper = systemMapper;
    }

    /** 喷淋启停记录 */
    public Map<String, Object> records(Map<String, Object> params) {
        int page = ParamUtil.page(params);
        int limit = ParamUtil.limit(params);
        String operationType = ParamUtil.str(params, "operationType");
        String startTime = ParamUtil.str(params, "startTime");
        String endTime = ParamUtil.str(params, "endTime");
        Integer locationId = ParamUtil.integer(params, "locationId");

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (operationType != null && !operationType.isBlank()) {
            where.append(" AND s.operation_type = ? ");
            args.add(operationType);
        }
        if (startTime != null && !startTime.isBlank()) {
            where.append(" AND s.operation_time >= ? ");
            args.add(startTime);
        }
        if (endTime != null && !endTime.isBlank()) {
            where.append(" AND s.operation_time <= ? ");
            args.add(endTime);
        }
        if (locationId != null) {
            where.append(" AND s.location_id = ? ");
            args.add(locationId);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM spray_system s " + where,
                Long.class, args.toArray());
        String sql = """
                SELECT s.*, a.asset_name, a.asset_code, l.location_name,
                       p.point_name
                FROM spray_system s
                LEFT JOIN equipment_assets a ON s.equipment_id = a.asset_id
                LEFT JOIN equipment_location l ON s.location_id = l.location_id
                LEFT JOIN equipment_monitor_point p ON s.monitor_point_id = p.id
                """ + where + " ORDER BY s.operation_time DESC LIMIT ? OFFSET ?";
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(limit);
        queryArgs.add((page - 1) * limit);
        return DbUtil.page(total == null ? 0 : total, page, limit,
                DbUtil.camelList(jdbc.queryForList(sql, queryArgs.toArray())));
    }

    /** 喷淋任务列表 */
    public Map<String, Object> tasks(Map<String, Object> params) {
        int page = ParamUtil.page(params);
        int limit = ParamUtil.limit(params);
        String keyword = ParamUtil.str(params, "keyword", "taskName");
        String isEnable = ParamUtil.str(params, "isEnable");

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND t.task_name LIKE ? ");
            args.add(ParamUtil.like(keyword));
        }
        if (isEnable != null && !isEnable.isBlank()) {
            where.append(" AND t.is_enable = ? ");
            args.add(isEnable);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM spray_task t " + where,
                Long.class, args.toArray());
        String sql = """
                SELECT t.*, l.location_name
                FROM spray_task t
                LEFT JOIN equipment_location l ON t.location_id = l.location_id
                """ + where + " ORDER BY t.id ASC LIMIT ? OFFSET ?";
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(limit);
        queryArgs.add((page - 1) * limit);
        return DbUtil.page(total == null ? 0 : total, page, limit,
                DbUtil.camelList(jdbc.queryForList(sql, queryArgs.toArray())));
    }

    public void saveTask(SprayTask task) {
        if (task.getTaskName() == null || task.getTaskName().isBlank()) {
            throw new IllegalArgumentException("任务名称不能为空");
        }
        if (task.getDuration() == null) {
            task.setDuration(10);
        }
        if (task.getCycle() == null) {
            task.setCycle(1);
        }
        if (task.getIsEnable() == null) {
            task.setIsEnable("1");
        }
        LocalDateTime now = LocalDateTime.now();
        if (task.getStartTime() == null) {
            task.setStartTime(now);
        }
        // 新建或修改周期后都重新计算下一次执行时间，避免页面改了周期但 next_time 不更新
        task.setNextTime(nextFutureTime(task.getStartTime(), task.getCycle(), task.getCycleUnit(), now));
        if (task.getId() == null) {
            task.setCreateTime(LocalDateTime.now());
            taskMapper.insert(task);
        } else {
            taskMapper.updateById(task);
        }
    }

    private LocalDateTime nextFutureTime(LocalDateTime start, int cycle, String unit, LocalDateTime now) {
        LocalDateTime next = nextTime(start, Math.max(cycle, 1), unit);
        int guard = 0;
        while (!next.isAfter(now) && guard++ < 10000) {
            next = nextTime(next, Math.max(cycle, 1), unit);
        }
        return next;
    }

    private LocalDateTime nextTime(LocalDateTime start, int cycle, String unit) {
        String u = unit == null ? "DAYS" : unit.toUpperCase();
        return switch (u) {
            case "MINUTES" -> start.plusMinutes(cycle);
            case "HOURS" -> start.plusHours(cycle);
            case "WEEKS" -> start.plusWeeks(cycle);
            case "MONTHS" -> start.plusMonths(cycle);
            default -> start.plusDays(cycle);
        };
    }

    public void deleteTask(Integer id) {
        taskMapper.deleteById(id);
    }

    /** 手动开启/关闭喷淋 */
    public void control(Integer equipmentId, boolean on, String reason, Long userId) {
        if (equipmentId == null) {
            throw new IllegalArgumentException("缺少喷淋设备ID");
        }
        SpraySystem record = new SpraySystem();
        record.setEquipmentId(equipmentId);
        record.setTriggerType(2);
        record.setOperationType(on ? "1" : "0");
        record.setOperationReason(reason == null || reason.isBlank()
                ? (on ? "手动开启喷淋" : "手动关闭喷淋") : reason);
        record.setOperationTime(LocalDateTime.now());
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT location_id FROM equipment_assets WHERE asset_id = ?", equipmentId);
        if (!rows.isEmpty()) {
            record.setLocationId(DbUtil.intVal(rows.get(0).get("location_id"), 0));
        }
        systemMapper.insert(record);
        jdbc.update("UPDATE equipment_assets SET open_status = ?, offline_date = NOW() WHERE asset_id = ?",
                on ? "1" : "0", equipmentId);
    }

    public Map<String, Object> lastStatus(Integer equipmentId) {
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT * FROM spray_system WHERE equipment_id = ? ORDER BY operation_time DESC LIMIT 1
                """, equipmentId);
        Map<String, Object> last = rows.isEmpty() ? null : DbUtil.camel(rows.get(0));
        result.put("last", last);
        result.put("running", last != null && "1".equals(last.get("operationType")));
        return result;
    }
}
