package com.qst.smartbuildings.service;

import com.qst.smartbuildings.util.DbUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {

    private final JdbcTemplate jdbc;
    private final EnvironmentService environmentService;
    private final AlertService alertService;
    private final EquipmentService equipmentService;

    public DashboardService(JdbcTemplate jdbc, EnvironmentService environmentService,
                            AlertService alertService, EquipmentService equipmentService) {
        this.jdbc = jdbc;
        this.environmentService = environmentService;
        this.alertService = alertService;
        this.equipmentService = equipmentService;
    }

    public Map<String, Object> getDashboardData() {
        Map<String, Object> result = new LinkedHashMap<>();

        // 环境实时数据
        Map<String, Object> envInfo = environmentService.getEnvironmentInfo();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> realTime = (List<Map<String, Object>>) envInfo.get("realTime");
        Map<String, Object> env = new LinkedHashMap<>();
        if (realTime != null) {
            for (Map<String, Object> item : realTime) {
                env.put(String.valueOf(item.get("code")).toLowerCase(), item.get("value"));
            }
        }
        result.put("environment", env);

        // 机械设备统计
        List<Map<String, Object>> deviceStats = DbUtil.camelList(jdbc.queryForList("""
                SELECT t.type_id, t.type_name,
                       COUNT(a.asset_id) total,
                       COALESCE(SUM(CASE WHEN a.offline_status = '1' THEN 1 ELSE 0 END), 0) online,
                       COALESCE(SUM(CASE WHEN a.offline_status = '0' THEN 1 ELSE 0 END), 0) offline,
                       (SELECT COUNT(*) FROM monitor_point_alert m
                        JOIN equipment_assets x ON m.equipment_id = x.asset_id
                        WHERE x.type_id = t.type_id AND m.handle_state = '0') alarm
                FROM equipment_type t
                LEFT JOIN equipment_assets a ON a.type_id = t.type_id
                WHERE t.type_id IN (145, 115, 147, 148)
                GROUP BY t.type_id, t.type_name
                ORDER BY FIELD(t.type_id, 145, 115, 147, 148)
                """));
        result.put("deviceStats", deviceStats);

        // 安全隐患柱状图
        List<Map<String, Object>> hazardStats = new ArrayList<>();
        hazardStats.add(hazardItem("塔机报警", count("monitor_point_alert", "monitor_alert_type='2'")));
        hazardStats.add(hazardItem("升降机报警", count("monitor_point_alert", "monitor_alert_type='3'")));
        hazardStats.add(hazardItem("高支模/基坑", count("monitor_point_alert", "monitor_alert_type='1'")));
        hazardStats.add(hazardItem("环境报警", count("monitor_point_alert", "monitor_alert_type='4'")));
        hazardStats.add(hazardItem("AI识别", count("ai_alert", "1=1")));
        hazardStats.add(hazardItem("设备离线", count("equipment_offline", "status=2")));
        result.put("hazardStats", hazardStats);

        // 喷淋记录
        result.put("sprayRecords", DbUtil.camelList(jdbc.queryForList("""
                SELECT s.id, s.operation_type, s.operation_reason, s.operation_time,
                       a.asset_name, l.location_name
                FROM spray_system s
                LEFT JOIN equipment_assets a ON s.equipment_id = a.asset_id
                LEFT JOIN equipment_location l ON s.location_id = l.location_id
                ORDER BY s.operation_time DESC LIMIT 8
                """)));

        // 报警列表
        result.put("alarmList", alertService.latestAlarms(8));

        // 汇总
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("assetTotal", count("equipment_assets", "1=1"));
        summary.put("onlineTotal", count("equipment_assets", "offline_status='1'"));
        // 与顶部报警铃铛口径一致：统计全部未处理的监测报警与 AI 报警
        long monitorUnhandled = count("monitor_point_alert", "handle_state='0'");
        long aiUnhandled = count("ai_alert", "alert_status='1'");
        summary.put("alarmUnhandled", monitorUnhandled + aiUnhandled);
        summary.put("monitorUnhandled", monitorUnhandled);
        summary.put("aiUnhandled", aiUnhandled);
        summary.put("todaySpray", count("spray_system", "DATE(operation_time)=CURDATE() AND operation_type='1'"));
        result.put("summary", summary);
        return result;
    }

    private Map<String, Object> hazardItem(String name, long value) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", name);
        item.put("value", value);
        return item;
    }

    private long count(String table, String where) {
        Long value = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + where, Long.class);
        return value == null ? 0 : value;
    }

    /** 施工设备 3D 总览 */
    public Map<String, Object> buildViewOverview() {
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> assets = DbUtil.camelList(jdbc.queryForList("""
                SELECT a.asset_id, a.asset_code, a.asset_name, a.type_id, t.type_name,
                       a.location_id, l.location_name, a.plane_coordinate, a.plane_coordinate_pc,
                       a.offline_status, a.offline_date, a.open_status
                FROM equipment_assets a
                LEFT JOIN equipment_type t ON a.type_id = t.type_id
                LEFT JOIN equipment_location l ON a.location_id = l.location_id
                WHERE a.type_id IN (145, 115, 147, 148, 137)
                ORDER BY a.sort ASC, a.asset_id ASC
                """));
        result.put("assets", assets);

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", assets.size());
        stats.put("online", assets.stream().filter(a -> "1".equals(String.valueOf(a.get("offlineStatus")))).count());
        stats.put("offline", assets.stream().filter(a -> "0".equals(String.valueOf(a.get("offlineStatus")))).count());
        Long machineAlarm = jdbc.queryForObject("""
                SELECT COUNT(*) FROM monitor_point_alert m
                JOIN equipment_assets a ON m.equipment_id = a.asset_id
                WHERE m.handle_state = '0' AND a.type_id IN (145, 115, 147, 148)
                """, Long.class);
        stats.put("alarm", machineAlarm == null ? 0 : machineAlarm);
        stats.put("todayWork", count("tower_work", "DATE(start_time)=CURDATE()") + count("elevator_work", "DATE(start_time)=CURDATE()"));
        stats.put("sprayOn", count("equipment_assets", "type_id=137 AND open_status='1'"));
        result.put("stats", stats);

        result.put("statsByType", DbUtil.camelList(jdbc.queryForList("""
                SELECT a.type_id, t.type_name, COUNT(a.asset_id) AS total,
                       COALESCE(SUM(CASE WHEN a.offline_status = '1' THEN 1 ELSE 0 END), 0) AS online,
                       COALESCE(SUM(CASE WHEN a.offline_status = '0' THEN 1 ELSE 0 END), 0) AS offline,
                       (SELECT COUNT(*) FROM monitor_point_alert m
                        JOIN equipment_assets x ON m.equipment_id = x.asset_id
                        WHERE x.type_id = a.type_id AND m.handle_state = '0') AS alarm
                FROM equipment_assets a
                LEFT JOIN equipment_type t ON a.type_id = t.type_id
                WHERE a.type_id IN (145, 115, 147, 148, 137)
                GROUP BY a.type_id, t.type_name
                ORDER BY a.type_id
                """)));

        List<Map<String, Object>> recent = DbUtil.camelList(jdbc.queryForList("""
                SELECT a.asset_id, a.asset_name, a.offline_status, a.offline_date
                FROM equipment_assets a WHERE a.type_id IN (145, 115, 147, 148)
                ORDER BY a.offline_date DESC LIMIT 10
                """));
        result.put("recent", recent);
        result.put("summary", getDashboardData().get("summary"));
        return result;
    }
}
