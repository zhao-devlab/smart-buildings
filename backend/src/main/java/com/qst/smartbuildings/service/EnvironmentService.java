package com.qst.smartbuildings.service;

import com.qst.smartbuildings.util.DbUtil;
import com.qst.smartbuildings.util.ParamUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class EnvironmentService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("MM-dd");

    private final JdbcTemplate jdbc;

    public EnvironmentService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> points() {
        return DbUtil.camelList(jdbc.queryForList(
                "SELECT * FROM environment_monitor_point ORDER BY id ASC"));
    }

    /** 环境实时监测大屏数据 */
    public Map<String, Object> getEnvironmentInfo() {
        List<Map<String, Object>> points = points();
        Map<String, Map<String, Object>> pointByCode = new LinkedHashMap<>();
        points.forEach(p -> pointByCode.put(String.valueOf(p.get("pointCode")).toLowerCase(), p));

        // 每个监测点最新一条
        List<Map<String, Object>> latestRows = jdbc.queryForList("""
                SELECT v.* FROM environment_value v
                JOIN (SELECT monitor_point_code, MAX(id) mid FROM environment_value
                      WHERE date_type = 'real_time' GROUP BY monitor_point_code) x ON v.id = x.mid
                """);
        Map<String, Map<String, Object>> latestByCode = new LinkedHashMap<>();
        for (Map<String, Object> row : DbUtil.camelList(latestRows)) {
            latestByCode.put(String.valueOf(row.get("monitorPointCode")).toLowerCase(), row);
        }

        // 实时卡片
        List<Map<String, Object>> realTime = new ArrayList<>();
        for (Map.Entry<String, Map<String, Object>> entry : pointByCode.entrySet()) {
            String code = entry.getKey();
            Map<String, Object> point = entry.getValue();
            Map<String, Object> latest = latestByCode.get(code);
            Map<String, Object> card = new LinkedHashMap<>();
            card.put("code", point.get("pointCode"));
            card.put("name", point.get("pointName"));
            card.put("unit", point.get("unit"));
            card.put("alarmUpper", point.get("alarmUpper"));
            card.put("warnUpper", point.get("warnUpper"));
            card.put("value", latest == null ? null : latest.get("value"));
            card.put("monitorTime", latest == null ? null : latest.get("monitorTime"));
            realTime.add(card);
        }

        // 最近24小时序列
        List<Map<String, Object>> rows24 = DbUtil.camelList(jdbc.queryForList("""
                SELECT monitor_point_code, `value`, monitor_time FROM environment_value
                WHERE date_type = 'real_time' AND monitor_time >= DATE_SUB(NOW(), INTERVAL 24 HOUR)
                ORDER BY monitor_time ASC
                """));
        Map<String, List<Map<String, Object>>> series24 = new LinkedHashMap<>();
        for (Map<String, Object> row : rows24) {
            String code = String.valueOf(row.get("monitorPointCode")).toLowerCase();
            series24.computeIfAbsent(code, k -> new ArrayList<>()).add(seriesPoint(row));
        }
        // 每隔 1 小时抽样，避免曲线过密
        series24.replaceAll((k, v) -> sampleHourly(v));

        // 近7天温度最高/最低
        List<Map<String, Object>> tempDaily = DbUtil.camelList(jdbc.queryForList("""
                SELECT DATE(monitor_time) d, MAX(`value`) AS `maxValue`, MIN(`value`) AS `minValue`
                FROM environment_value WHERE monitor_point_code = 'temp'
                  AND date_type = 'real_time' AND monitor_time >= DATE_SUB(CURDATE(), INTERVAL 6 DAY)
                GROUP BY DATE(monitor_time) ORDER BY d ASC
                """));
        List<Map<String, Object>> tempSeries = new ArrayList<>();
        for (Map<String, Object> row : tempDaily) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("time", DAY_FMT.format(java.time.LocalDate.parse(String.valueOf(row.get("d")))));
            item.put("max", row.get("maxValue"));
            item.put("min", row.get("minValue"));
            tempSeries.add(item);
        }

        // 近7天空气质量均值
        List<Map<String, Object>> airDailyRows = DbUtil.camelList(jdbc.queryForList("""
                SELECT DATE(monitor_time) d, AVG(`value`) v FROM environment_value
                WHERE monitor_point_code = 'pm25' AND date_type = 'real_time'
                  AND monitor_time >= DATE_SUB(CURDATE(), INTERVAL 6 DAY)
                GROUP BY DATE(monitor_time) ORDER BY d ASC
                """));
        List<Map<String, Object>> airDaily = new ArrayList<>();
        for (Map<String, Object> row : airDailyRows) {
            double value = DbUtil.doubleVal(row.get("v"), 0);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("time", DAY_FMT.format(java.time.LocalDate.parse(String.valueOf(row.get("d")))));
            item.put("value", Math.round(value * 10) / 10.0);
            item.put("level", levelOf(value));
            airDaily.add(item);
        }

        // 近24小时空气质量等级分布
        Map<String, Integer> distributionMap = new LinkedHashMap<>();
        distributionMap.put("优", 0);
        distributionMap.put("良", 0);
        distributionMap.put("轻度污染", 0);
        distributionMap.put("中度污染", 0);
        distributionMap.put("重度污染", 0);
        List<Map<String, Object>> pm25Rows = jdbc.queryForList("""
                SELECT `value` FROM environment_value WHERE monitor_point_code = 'pm25'
                  AND date_type = 'real_time' AND monitor_time >= DATE_SUB(NOW(), INTERVAL 24 HOUR)
                """);
        for (Map<String, Object> row : pm25Rows) {
            distributionMap.merge(levelOf(DbUtil.doubleVal(row.get("value"), 0)), 1, Integer::sum);
        }
        List<Map<String, Object>> distribution = new ArrayList<>();
        distributionMap.forEach((k, v) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", k);
            item.put("value", v);
            distribution.add(item);
        });

        // 最近喷淋记录
        List<Map<String, Object>> sprayRecords = DbUtil.camelList(jdbc.queryForList("""
                SELECT s.id, s.operation_type, s.operation_reason, s.operation_time,
                       a.asset_name, l.location_name
                FROM spray_system s
                LEFT JOIN equipment_assets a ON s.equipment_id = a.asset_id
                LEFT JOIN equipment_location l ON s.location_id = l.location_id
                ORDER BY s.operation_time DESC LIMIT 8
                """));

        // 今日统计
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("pm25Max", oneValue("SELECT MAX(`value`) FROM environment_value WHERE monitor_point_code='pm25' AND DATE(monitor_time)=CURDATE()"));
        stats.put("noiseMax", oneValue("SELECT MAX(`value`) FROM environment_value WHERE monitor_point_code='noise' AND DATE(monitor_time)=CURDATE()"));
        stats.put("sprayCount", oneValue("SELECT COUNT(*) FROM spray_system WHERE DATE(operation_time)=CURDATE() AND operation_type='1'"));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("realTime", realTime);
        result.put("series24", series24);
        result.put("tempSeries", tempSeries);
        result.put("airDaily", airDaily);
        result.put("distribution", distribution);
        result.put("sprayRecords", sprayRecords);
        result.put("stats", stats);
        result.put("updateTime", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        return result;
    }

    private Map<String, Object> seriesPoint(Map<String, Object> row) {
        Map<String, Object> point = new LinkedHashMap<>();
        Object time = row.get("monitorTime");
        point.put("time", time == null ? "" : time.toString().substring(11, 16));
        point.put("value", row.get("value"));
        return point;
    }

    private List<Map<String, Object>> sampleHourly(List<Map<String, Object>> rows) {
        Map<String, Map<String, Object>> byHour = new TreeMap<>();
        for (Map<String, Object> row : rows) {
            byHour.put(String.valueOf(row.get("time")), row);
        }
        return new ArrayList<>(byHour.values());
    }

    private String levelOf(double pm25) {
        if (pm25 <= 35) return "优";
        if (pm25 <= 75) return "良";
        if (pm25 <= 115) return "轻度污染";
        if (pm25 <= 150) return "中度污染";
        return "重度污染";
    }

    private Object oneValue(String sql) {
        try {
            return jdbc.queryForObject(sql, Object.class);
        } catch (Exception e) {
            return null;
        }
    }

    /** 环境监测历史数据 */
    public Map<String, Object> list(Map<String, Object> params) {
        int page = ParamUtil.page(params);
        int limit = ParamUtil.limit(params);
        String pointCode = ParamUtil.str(params, "pointCode", "monitorPointCode");
        String startTime = ParamUtil.str(params, "startTime", "beginTime");
        String endTime = ParamUtil.str(params, "endTime");
        String dateType = ParamUtil.str(params, "dateType");

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (pointCode != null && !pointCode.isBlank()) {
            where.append(" AND v.monitor_point_code = ? ");
            args.add(pointCode);
        }
        if (startTime != null && !startTime.isBlank()) {
            where.append(" AND v.monitor_time >= ? ");
            args.add(startTime);
        }
        if (endTime != null && !endTime.isBlank()) {
            where.append(" AND v.monitor_time <= ? ");
            args.add(endTime);
        }
        if (dateType != null && !dateType.isBlank()) {
            where.append(" AND v.date_type = ? ");
            args.add(dateType);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM environment_value v " + where,
                Long.class, args.toArray());
        String sql = """
                SELECT v.*, p.point_name, p.unit
                FROM environment_value v
                LEFT JOIN environment_monitor_point p ON v.monitor_point_code = p.point_code
                """ + where + " ORDER BY v.monitor_time DESC, v.id DESC LIMIT ? OFFSET ?";
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(limit);
        queryArgs.add((page - 1) * limit);
        return DbUtil.page(total == null ? 0 : total, page, limit,
                DbUtil.camelList(jdbc.queryForList(sql, queryArgs.toArray())));
    }

    /** 历史数据按天聚合（用于图表） */
    public List<Map<String, Object>> dailySeries(String pointCode, int days) {
        return dailySeries(pointCode, days, null, null);
    }

    public List<Map<String, Object>> dailySeries(String pointCode, int days, String startDate, String endDate) {
        String code = pointCode == null || pointCode.isBlank() ? "pm25" : pointCode;
        if (startDate != null && !startDate.isBlank() && endDate != null && !endDate.isBlank()) {
            return DbUtil.camelList(jdbc.queryForList("""
                    SELECT DATE(monitor_time) d, AVG(`value`) AS `avgValue`, MAX(`value`) AS `maxValue`, MIN(`value`) AS `minValue`
                    FROM environment_value WHERE monitor_point_code = ?
                      AND date_type = 'real_time'
                      AND monitor_time >= ? AND monitor_time < DATE_ADD(?, INTERVAL 1 DAY)
                    GROUP BY DATE(monitor_time) ORDER BY d ASC
                    """, code, startDate + " 00:00:00", endDate));
        }
        return DbUtil.camelList(jdbc.queryForList("""
                SELECT DATE(monitor_time) d, AVG(`value`) AS `avgValue`, MAX(`value`) AS `maxValue`, MIN(`value`) AS `minValue`
                FROM environment_value WHERE monitor_point_code = ?
                  AND date_type = 'real_time' AND monitor_time >= DATE_SUB(CURDATE(), INTERVAL ? DAY)
                GROUP BY DATE(monitor_time) ORDER BY d ASC
                """, code, Math.max(days, 1)));
    }
}
