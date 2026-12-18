package com.qst.smartbuildings.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.qst.smartbuildings.util.DbUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 塔机 / 升降机 / 高支模 / 深基坑 监测分析
 */
@Service
public class DeviceService {

    private final JdbcTemplate jdbc;
    private final EquipmentService equipmentService;
    private final AlertService alertService;

    public DeviceService(JdbcTemplate jdbc, EquipmentService equipmentService, AlertService alertService) {
        this.jdbc = jdbc;
        this.equipmentService = equipmentService;
        this.alertService = alertService;
    }

    public List<Map<String, Object>> listByType(Integer typeId) {
        return equipmentService.listByType(typeId);
    }

    // ============================ 塔机 ============================

    public Map<String, Object> towerAnalysis(Integer assetId) {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Object> asset = equipmentService.detail(assetId);
        result.put("asset", asset);
        result.put("info", jdbc.queryForList(
                "SELECT * FROM tower_info WHERE asset_id = ? LIMIT 1", assetId).stream()
                .findFirst().map(DbUtil::camel).orElse(null));

        List<Map<String, Object>> latestRows = jdbc.queryForList("""
                SELECT * FROM tower_data WHERE asset_id = ? ORDER BY monitor_time DESC, id DESC LIMIT 1
                """, assetId);
        Map<String, Object> latest = latestRows.isEmpty() ? null : DbUtil.camel(latestRows.get(0));
        result.put("latest", latest);

        List<Map<String, Object>> seriesRows = jdbc.queryForList("""
                SELECT monitor_time, weight, moment, amplitude, wind_speed, height, rotation, obliguity
                FROM tower_data WHERE asset_id = ? ORDER BY monitor_time DESC, id DESC LIMIT 30
                """, assetId);
        List<Map<String, Object>> series = new ArrayList<>();
        for (int i = seriesRows.size() - 1; i >= 0; i--) {
            series.add(DbUtil.camel(seriesRows.get(i)));
        }
        result.put("series", series);

        Map<String, Object> stats = new LinkedHashMap<>();
        Map<String, Object> today = jdbc.queryForMap("""
                SELECT COUNT(*) workCount,
                       COALESCE(SUM(TIMESTAMPDIFF(MINUTE, start_time, end_time)), 0) workMinutes,
                       COALESCE(SUM(weight), 0) totalWeight,
                       COALESCE(MAX(max_load), 0) maxLoad,
                       COALESCE(MAX(max_percent), 0) maxPercent
                FROM tower_work WHERE asset_id = ? AND DATE(start_time) = CURDATE()
                """, assetId);
        double minutes = DbUtil.doubleVal(today.get("workMinutes"), 0);
        double totalWeight = DbUtil.doubleVal(today.get("totalWeight"), 0);
        stats.put("workCount", today.get("workCount"));
        stats.put("workDuration", Math.round(minutes / 60 * 100) / 100.0);
        stats.put("todayLifts", today.get("workCount"));
        stats.put("todayWeight", Math.round(totalWeight * 100) / 100.0);
        stats.put("maxLoad", today.get("maxLoad"));
        stats.put("maxPercent", today.get("maxPercent"));
        stats.put("efficiency", minutes > 0 ? Math.round(totalWeight / minutes * 100) / 100.0 : 0);
        Map<String, Object> alertStats = alertService.alertStats(assetId);
        stats.putAll(alertStats);
        result.put("stats", stats);
        result.put("alertStats", alertStats);
        result.put("trend", alertService.alertTrend(7, assetId));

        List<Map<String, Object>> works = DbUtil.camelList(jdbc.queryForList("""
                SELECT * FROM tower_work WHERE asset_id = ? ORDER BY start_time DESC LIMIT 10
                """, assetId));
        result.put("works", works);

        List<Map<String, Object>> alarms = DbUtil.camelList(jdbc.queryForList("""
                SELECT * FROM monitor_point_alert WHERE equipment_id = ?
                ORDER BY create_time DESC LIMIT 10
                """, assetId));
        result.put("alarms", alarms);
        return result;
    }

    public List<Map<String, Object>> towerWork(Integer assetId) {
        return DbUtil.camelList(jdbc.queryForList("""
                SELECT * FROM tower_work WHERE asset_id = ? ORDER BY start_time DESC LIMIT 100
                """, assetId));
    }

    public Map<String, Object> towerAlarm(Integer assetId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("stats", alertService.alertStats(assetId));
        result.put("trend", alertService.alertTrend(7, assetId));
        result.put("alarms", DbUtil.camelList(jdbc.queryForList("""
                SELECT * FROM monitor_point_alert WHERE equipment_id = ?
                ORDER BY create_time DESC LIMIT 30
                """, assetId)));
        return result;
    }

    // ============================ 升降机 ============================

    public Map<String, Object> elevatorAnalysis(Integer assetId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("asset", equipmentService.detail(assetId));
        result.put("info", jdbc.queryForList(
                "SELECT * FROM elevator_info WHERE asset_id = ? LIMIT 1", assetId).stream()
                .findFirst().map(DbUtil::camel).orElse(null));

        List<Map<String, Object>> latestRows = jdbc.queryForList("""
                SELECT * FROM elevator_data WHERE asset_id = ?
                ORDER BY monitor_time DESC LIMIT 1
                """, assetId);
        result.put("latest", latestRows.isEmpty() ? null : DbUtil.camel(latestRows.get(0)));

        List<Map<String, Object>> seriesRows = jdbc.queryForList("""
                SELECT monitor_time, speed, weight, height, x_angle, y_angle, number_of_people, wind
                FROM elevator_data WHERE asset_id = ? ORDER BY monitor_time DESC LIMIT 30
                """, assetId);
        List<Map<String, Object>> series = new ArrayList<>();
        for (int i = seriesRows.size() - 1; i >= 0; i--) {
            series.add(DbUtil.camel(seriesRows.get(i)));
        }
        result.put("series", series);

        Map<String, Object> stats = new LinkedHashMap<>();
        Map<String, Object> today = jdbc.queryForMap("""
                SELECT COUNT(*) workCount, COALESCE(SUM(number_of_people), 0) people,
                       COALESCE(SUM(weight), 0) weight
                FROM elevator_work WHERE asset_id = ? AND DATE(start_time) = CURDATE()
                """, assetId);
        stats.put("workCount", today.get("workCount"));
        stats.put("people", today.get("people"));
        stats.put("weight", today.get("weight"));
        Map<String, Object> alertStats = alertService.alertStats(assetId);
        stats.putAll(alertStats);
        result.put("stats", stats);
        result.put("alertStats", alertStats);
        result.put("trend", alertService.alertTrend(7, assetId));
        result.put("works", DbUtil.camelList(jdbc.queryForList("""
                SELECT * FROM elevator_work WHERE asset_id = ? ORDER BY start_time DESC LIMIT 10
                """, assetId)));
        result.put("alarms", DbUtil.camelList(jdbc.queryForList("""
                SELECT * FROM monitor_point_alert WHERE equipment_id = ?
                ORDER BY create_time DESC LIMIT 10
                """, assetId)));
        return result;
    }

    public Map<String, Object> elevatorAlarm(Integer assetId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("stats", alertService.alertStats(assetId));
        result.put("trend", alertService.alertTrend(7, assetId));
        result.put("alarms", DbUtil.camelList(jdbc.queryForList("""
                SELECT * FROM monitor_point_alert WHERE equipment_id = ?
                ORDER BY create_time DESC LIMIT 30
                """, assetId)));
        return result;
    }

    // ======================= 高支模 / 深基坑 =======================

    public Map<String, Object> hfDfpMonitor(Integer assetId) {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Object> asset = equipmentService.detail(assetId);
        result.put("asset", asset);

        List<Map<String, Object>> pointRows = jdbc.queryForList("""
                SELECT p.id, p.point_code, p.point_name, p.unit, p.alarm_upper, p.alarm_lower,
                       p.warn_upper, p.warn_lower, p.sort,
                       (SELECT v.monitor_data FROM monitor_value v
                        WHERE v.monitor_point_id = p.id ORDER BY v.monitor_time DESC, v.id DESC LIMIT 1) AS latest_value,
                       (SELECT v.monitor_time FROM monitor_value v
                        WHERE v.monitor_point_id = p.id ORDER BY v.monitor_time DESC, v.id DESC LIMIT 1) AS latest_time
                FROM equipment_monitor_point p WHERE p.equipment_id = ?
                ORDER BY p.sort ASC, p.id ASC
                """, assetId);
        result.put("points", DbUtil.camelList(pointRows));

        // 最近一次设备原始上报
        String deviceKey = asset == null ? null : String.valueOf(asset.get("platformEqCode"));
        if (deviceKey == null || "null".equals(deviceKey)) {
            deviceKey = asset == null ? null : String.valueOf(asset.get("assetCode"));
        }
        Map<String, Object> properties = null;
        List<Map<String, Object>> dataRows = jdbc.queryForList("""
                SELECT properties, report_time FROM device_data
                WHERE device_id = ? OR device_id = ? OR device_code = ?
                ORDER BY report_time DESC LIMIT 1
                """, deviceKey, asset == null ? null : asset.get("assetCode"), deviceKey);
        if (!dataRows.isEmpty()) {
            Object props = dataRows.get(0).get("properties");
            if (props != null) {
                try {
                    JSONObject json = JSON.parseObject(props.toString());
                    properties = new LinkedHashMap<>(json);
                } catch (Exception ignore) {
                }
            }
            result.put("reportTime", dataRows.get(0).get("report_time"));
        }
        result.put("properties", properties);

        // 主监测点序列（优先沉降）
        String primaryCode = pointRows.stream()
                .map(p -> String.valueOf(p.get("point_code")))
                .filter(c -> c.toUpperCase().contains("CJ"))
                .findFirst()
                .orElse(pointRows.stream()
                        .map(p -> String.valueOf(p.get("point_code")))
                        .filter(c -> c.toUpperCase().contains("DL") || c.toUpperCase().contains("YBLL"))
                        .findFirst()
                        .orElse(pointRows.isEmpty() ? null : String.valueOf(pointRows.get(0).get("point_code"))));
        List<Map<String, Object>> series = new ArrayList<>();
        if (primaryCode != null) {
            Integer pointId = jdbc.queryForObject(
                    "SELECT id FROM equipment_monitor_point WHERE point_code = ? AND equipment_id = ? LIMIT 1",
                    Integer.class, primaryCode, assetId);
            if (pointId == null) {
                pointId = jdbc.queryForObject(
                        "SELECT id FROM equipment_monitor_point WHERE point_code = ? LIMIT 1",
                        Integer.class, primaryCode);
            }
            if (pointId != null) {
                series = DbUtil.camelList(jdbc.queryForList("""
                        SELECT monitor_data AS `value`, monitor_time FROM monitor_value
                        WHERE monitor_point_id = ? ORDER BY monitor_time DESC, id DESC LIMIT 30
                        """, pointId));
                java.util.Collections.reverse(series);
            }
        }
        result.put("primaryCode", primaryCode);
        result.put("series", series);
        result.put("alertStats", alertService.alertStats(assetId));
        result.put("trend", alertService.alertTrend(7, assetId));
        result.put("pie", alarmPie(assetId));
        result.put("alarms", DbUtil.camelList(jdbc.queryForList("""
                SELECT * FROM monitor_point_alert WHERE equipment_id = ?
                ORDER BY create_time DESC LIMIT 10
                """, assetId)));
        return result;
    }

    public Map<String, Object> hfDfpAlarm(Integer assetId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("stats", alertService.alertStats(assetId));
        result.put("trend", alertService.alertTrend(7, assetId));
        result.put("pie", alarmPie(assetId));
        result.put("alarms", DbUtil.camelList(jdbc.queryForList("""
                SELECT a.*, p.point_name, p.unit
                FROM monitor_point_alert a
                LEFT JOIN equipment_monitor_point p ON a.monitor_point_id = p.id
                WHERE a.equipment_id = ? ORDER BY a.create_time DESC LIMIT 50
                """, assetId)));
        return result;
    }

    private List<Map<String, Object>> alarmPie(Integer assetId) {
        return DbUtil.camelList(jdbc.queryForList("""
                SELECT COALESCE(p.point_name, '其他') name, COUNT(*) AS `value`
                FROM monitor_point_alert a
                LEFT JOIN equipment_monitor_point p ON a.monitor_point_id = p.id
                WHERE a.equipment_id = ?
                GROUP BY p.point_name ORDER BY `value` DESC LIMIT 10
                """, assetId));
    }
}
