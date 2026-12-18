package com.qst.smartbuildings.service;

import com.qst.smartbuildings.util.DbUtil;
import com.qst.smartbuildings.util.ParamUtil;
import com.qst.smartbuildings.util.cache.CacheStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AlertService {

    private static final String STATS_CACHE_PREFIX = "alert_stats:";
    /** 设备级报警合并锁（塔机/升降机/AI 预测） */
    private final ConcurrentHashMap<String, Object> equipmentAlertLocks = new ConcurrentHashMap<>();

    private final JdbcTemplate jdbc;
    private final CacheStore cacheStore;

    public AlertService(JdbcTemplate jdbc, CacheStore cacheStore) {
        this.jdbc = jdbc;
        this.cacheStore = cacheStore;
    }

    /** 监测报警分页 */
    public Map<String, Object> monitorAlerts(Map<String, Object> params) {
        int page = ParamUtil.page(params);
        int limit = ParamUtil.limit(params);
        String monitorAlertType = ParamUtil.str(params, "monitorAlertType");
        String alertType = ParamUtil.str(params, "alertType");
        String handleState = ParamUtil.str(params, "handleState");
        Integer equipmentId = ParamUtil.integer(params, "equipmentId");
        String keyword = ParamUtil.str(params, "keyword");
        String startTime = ParamUtil.str(params, "startTime");
        String endTime = ParamUtil.str(params, "endTime");

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (monitorAlertType != null && !monitorAlertType.isBlank()) {
            where.append(" AND a.monitor_alert_type = ? ");
            args.add(monitorAlertType);
        }
        if (alertType != null && !alertType.isBlank()) {
            where.append(" AND a.alert_type = ? ");
            args.add(alertType);
        }
        if (handleState != null && !handleState.isBlank()) {
            where.append(" AND a.handle_state = ? ");
            args.add(handleState);
        }
        if (equipmentId != null) {
            where.append(" AND a.equipment_id = ? ");
            args.add(equipmentId);
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND a.content LIKE ? ");
            args.add(ParamUtil.like(keyword));
        }
        if (startTime != null && !startTime.isBlank()) {
            where.append(" AND a.create_time >= ? ");
            args.add(startTime);
        }
        if (endTime != null && !endTime.isBlank()) {
            where.append(" AND a.create_time <= ? ");
            args.add(endTime);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM monitor_point_alert a " + where,
                Long.class, args.toArray());
        String sql = """
                SELECT a.*, e.asset_name, e.asset_code,
                       COALESCE(ep.point_name, vp.point_name) AS point_name,
                       COALESCE(ep.unit, vp.unit) AS unit
                FROM monitor_point_alert a
                LEFT JOIN equipment_assets e ON a.equipment_id = e.asset_id
                LEFT JOIN equipment_monitor_point ep ON a.monitor_point_id = ep.id
                LEFT JOIN environment_monitor_point vp ON a.monitor_point_id = vp.id
                """ + where + " ORDER BY a.create_time DESC, a.id DESC LIMIT ? OFFSET ?";
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(limit);
        queryArgs.add((page - 1) * limit);
        return DbUtil.page(total == null ? 0 : total, page, limit,
                DbUtil.camelList(jdbc.queryForList(sql, queryArgs.toArray())));
    }

    /** 报警中心汇总：值班人员打开系统第一眼需要看到的数据 */
    public Map<String, Object> alertCenterSummary() {
        Map<String, Object> monitor = jdbc.queryForMap("""
                SELECT
                  COALESCE(SUM(handle_state = '0'), 0) AS unhandled,
                  COALESCE(SUM(handle_state = '0' AND alert_type = '1'), 0) AS unhandled_alarm,
                  COALESCE(SUM(handle_state = '0' AND alert_type = '0'), 0) AS unhandled_warn,
                  COALESCE(SUM(handle_state = '0' AND monitor_alert_type = '1'), 0) AS hf_dfp,
                  COALESCE(SUM(handle_state = '0' AND monitor_alert_type = '2'), 0) AS tower,
                  COALESCE(SUM(handle_state = '0' AND monitor_alert_type = '3'), 0) AS elevator,
                  COALESCE(SUM(handle_state = '0' AND monitor_alert_type = '4'), 0) AS environment,
                  MAX(create_time) AS latest_time
                FROM monitor_point_alert
                """);
        Long aiUnhandled = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_alert WHERE alert_status = '1'", Long.class);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("monitor", DbUtil.camel(monitor));
        result.put("aiUnhandled", aiUnhandled == null ? 0 : aiUnhandled);
        result.put("totalUnhandled", DbUtil.longVal(monitor.get("unhandled"), 0)
                + (aiUnhandled == null ? 0 : aiUnhandled));
        return result;
    }

    public int batchHandleAlerts(List<Integer> ids, Map<String, Object> body, Long userId) {
        int count = 0;
        for (Integer id : ids) {
            handleAlert(id, body, userId);
            count++;
        }
        return count;
    }

    public int batchHandleAiAlerts(List<Integer> ids, Map<String, Object> body, Long userId) {
        int count = 0;
        for (Integer id : ids) {
            handleAiAlert(id, body, userId);
            count++;
        }
        return count;
    }

    public void handleAlert(Integer id, Map<String, Object> body, Long userId) {
        String handleBy = body.get("handleBy") == null ? "管理员" : body.get("handleBy").toString();
        String measures = body.get("handleMeasures") == null ? "" : body.get("handleMeasures").toString();
        String conclu = body.get("handleConclu") == null ? "" : body.get("handleConclu").toString();
        String state = body.get("handleState") == null ? "1" : body.get("handleState").toString();
        jdbc.update("""
                UPDATE monitor_point_alert SET handle_time = NOW(), handle_by = ?, handle_measures = ?,
                       handle_conclu = ?, handle_state = ?, update_time = NOW(), update_user_id = ?
                WHERE id = ?
                """, handleBy, measures, conclu, state, userId, id);
        clearStatsCache();
    }

    /** AI 告警分页 */
    public Map<String, Object> aiAlerts(Map<String, Object> params) {
        int page = ParamUtil.page(params);
        int limit = ParamUtil.limit(params);
        String alertType = ParamUtil.str(params, "alertType");
        String alertStatus = ParamUtil.str(params, "alertStatus");
        Integer equipmentId = ParamUtil.integer(params, "equipmentId");
        String keyword = ParamUtil.str(params, "keyword", "equipmentCode");
        String startTime = ParamUtil.str(params, "startTime");
        String endTime = ParamUtil.str(params, "endTime");

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (alertType != null && !alertType.isBlank()) {
            where.append(" AND a.alert_type = ? ");
            args.add(alertType);
        }
        if (alertStatus != null && !alertStatus.isBlank()) {
            where.append(" AND a.alert_status = ? ");
            args.add(alertStatus);
        }
        if (equipmentId != null) {
            where.append(" AND a.equipment_id = ? ");
            args.add(equipmentId);
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (a.content LIKE ? OR e.asset_code LIKE ? OR e.asset_name LIKE ?) ");
            args.add(ParamUtil.like(keyword));
            args.add(ParamUtil.like(keyword));
            args.add(ParamUtil.like(keyword));
        }
        if (startTime != null && !startTime.isBlank()) {
            where.append(" AND a.alert_time >= ? ");
            args.add(startTime);
        }
        if (endTime != null && !endTime.isBlank()) {
            where.append(" AND a.alert_time <= ? ");
            args.add(endTime);
        }
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_alert a LEFT JOIN equipment_assets e ON a.equipment_id = e.asset_id
                """ + where, Long.class, args.toArray());
        String sql = """
                SELECT a.*, e.asset_name, e.asset_code
                FROM ai_alert a LEFT JOIN equipment_assets e ON a.equipment_id = e.asset_id
                """ + where + " ORDER BY a.alert_time DESC, a.id DESC LIMIT ? OFFSET ?";
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(limit);
        queryArgs.add((page - 1) * limit);
        return DbUtil.page(total == null ? 0 : total, page, limit,
                DbUtil.camelList(jdbc.queryForList(sql, queryArgs.toArray())));
    }

    public void handleAiAlert(Integer id, Map<String, Object> body, Long userId) {
        String handleBy = body.get("handleBy") == null ? "管理员" : body.get("handleBy").toString();
        String content = body.get("handleContent") == null ? "" : body.get("handleContent").toString();
        String status = body.get("alertStatus") == null ? "3" : body.get("alertStatus").toString();
        jdbc.update("""
                UPDATE ai_alert SET handle_by = ?, handle_content = ?, alert_status = ?,
                       handle_time = NOW(), update_time = NOW(), update_user_id = ?
                WHERE id = ?
                """, handleBy, content, status, userId, id);
    }

    /** 设备上下线记录 */
    public Map<String, Object> offlineRecords(Map<String, Object> params) {
        int page = ParamUtil.page(params);
        int limit = ParamUtil.limit(params);
        Integer status = ParamUtil.integer(params, "status");
        Integer equipmentId = ParamUtil.integer(params, "equipmentId");
        String keyword = ParamUtil.str(params, "keyword");
        String startTime = ParamUtil.str(params, "startTime");
        String endTime = ParamUtil.str(params, "endTime");

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (status != null) {
            where.append(" AND o.status = ? ");
            args.add(status);
        }
        if (equipmentId != null) {
            where.append(" AND o.equipment_id = ? ");
            args.add(equipmentId);
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (e.asset_name LIKE ? OR e.asset_code LIKE ?) ");
            args.add(ParamUtil.like(keyword));
            args.add(ParamUtil.like(keyword));
        }
        if (startTime != null && !startTime.isBlank()) {
            where.append(" AND o.monitor_time >= ? ");
            args.add(startTime);
        }
        if (endTime != null && !endTime.isBlank()) {
            where.append(" AND o.monitor_time <= ? ");
            args.add(endTime);
        }
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM equipment_offline o LEFT JOIN equipment_assets e ON o.equipment_id = e.asset_id
                """ + where, Long.class, args.toArray());
        String sql = """
                SELECT o.*, e.asset_name, e.asset_code, t.type_name
                FROM equipment_offline o
                LEFT JOIN equipment_assets e ON o.equipment_id = e.asset_id
                LEFT JOIN equipment_type t ON e.type_id = t.type_id
                """ + where + " ORDER BY o.monitor_time DESC, o.id DESC LIMIT ? OFFSET ?";
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(limit);
        queryArgs.add((page - 1) * limit);
        return DbUtil.page(total == null ? 0 : total, page, limit,
                DbUtil.camelList(jdbc.queryForList(sql, queryArgs.toArray())));
    }

    /** 近 N 天报警趋势 */
    public List<Map<String, Object>> alertTrend(int days, Integer equipmentId) {
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
                SELECT DATE(create_time) d, COUNT(*) count
                FROM monitor_point_alert WHERE create_time >= DATE_SUB(CURDATE(), INTERVAL ? DAY)
                """);
        args.add(Math.max(days - 1, 1));
        if (equipmentId != null) {
            sql.append(" AND equipment_id = ? ");
            args.add(equipmentId);
        }
        sql.append(" GROUP BY DATE(create_time) ORDER BY d ASC");
        List<Map<String, Object>> rows = DbUtil.camelList(jdbc.queryForList(sql.toString(), args.toArray()));
        // 补全没有报警的日期，保证趋势图连续
        Map<String, Long> countMap = new java.util.HashMap<>();
        for (Map<String, Object> row : rows) {
            countMap.put(String.valueOf(row.get("d")), DbUtil.longVal(row.get("count"), 0));
        }
        List<Map<String, Object>> result = new ArrayList<>();
        java.time.LocalDate today = java.time.LocalDate.now();
        for (int i = Math.max(days - 1, 0); i >= 0; i--) {
            java.time.LocalDate date = today.minusDays(i);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("d", date.toString());
            item.put("count", countMap.getOrDefault(date.toString(), 0L));
            result.add(item);
        }
        return result;
    }

    /** 今日/累计预警报警统计：单条聚合 SQL + 5 秒缓存 */
    @SuppressWarnings("unchecked")
    public Map<String, Object> alertStats(Integer equipmentId) {
        String cacheKey = STATS_CACHE_PREFIX + (equipmentId == null ? "all" : equipmentId);
        Object cached = cacheStore.get(cacheKey);
        if (cached instanceof Map<?, ?>) {
            return (Map<String, Object>) cached;
        }
        String sql = """
                SELECT
                  COALESCE(SUM(alert_type = '0' AND DATE(create_time) = CURDATE()), 0) AS today_warn,
                  COALESCE(SUM(alert_type = '1' AND DATE(create_time) = CURDATE()), 0) AS today_alarm,
                  COALESCE(SUM(alert_type = '0'), 0) AS total_warn,
                  COALESCE(SUM(alert_type = '1'), 0) AS total_alarm,
                  COALESCE(SUM(handle_state = '0'), 0) AS unhandled
                FROM monitor_point_alert
                WHERE 1 = 1
                """ + (equipmentId == null ? "" : " AND equipment_id = ?");
        Map<String, Object> row = equipmentId == null
                ? jdbc.queryForMap(sql)
                : jdbc.queryForMap(sql, equipmentId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("todayWarn", DbUtil.longVal(row.get("today_warn"), 0));
        result.put("todayAlarm", DbUtil.longVal(row.get("today_alarm"), 0));
        result.put("totalWarn", DbUtil.longVal(row.get("total_warn"), 0));
        result.put("totalAlarm", DbUtil.longVal(row.get("total_alarm"), 0));
        result.put("unhandled", DbUtil.longVal(row.get("unhandled"), 0));
        cacheStore.set(cacheKey, result, 5);
        return result;
    }

    /** 报警新增/处理/合并后清理统计缓存 */
    public void clearStatsCache() {
        cacheStore.keys(STATS_CACHE_PREFIX).forEach(cacheStore::delete);
    }

    public Map<String, Object> cameraList(Map<String, Object> params) {
        String keyword = ParamUtil.str(params, "keyword");
        Integer status = ParamUtil.integer(params, "status");
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (e.asset_name LIKE ? OR e.asset_code LIKE ? OR c.ai_monitor_type LIKE ?) ");
            args.add(ParamUtil.like(keyword));
            args.add(ParamUtil.like(keyword));
            args.add(ParamUtil.like(keyword));
        }
        if (status != null) {
            where.append(" AND c.status = ? ");
            args.add(status.toString());
        }
        String sql = """
                SELECT c.*, e.asset_name, e.asset_code, e.location_id, l.location_name,
                       e.offline_status, e.open_status, e.plane_coordinate
                FROM device_camera c
                LEFT JOIN equipment_assets e ON c.asset_id = e.asset_id
                LEFT JOIN equipment_location l ON e.location_id = l.location_id
                """ + where + " ORDER BY c.sort ASC, c.id ASC";
        return DbUtil.page(0, 1, 200, DbUtil.camelList(jdbc.queryForList(sql, args.toArray())));
    }

    public void updateCamera(Map<String, Object> body) {
        Object id = body.getOrDefault("id", body.get("cameraId"));
        if (id == null) {
            throw new IllegalArgumentException("缺少摄像头ID");
        }
        if (body.containsKey("wvpOpenUrl")) {
            jdbc.update("""
                    UPDATE device_camera SET ai_monitor_type = ?, is_enable = ?, status = ?, wvp_open_url = ?
                    WHERE id = ?
                    """, body.get("aiMonitorType"), body.getOrDefault("isEnable", "1"),
                    body.getOrDefault("status", "0"), body.get("wvpOpenUrl"), id);
        } else {
            jdbc.update("""
                    UPDATE device_camera SET ai_monitor_type = ?, is_enable = ?, status = ?
                    WHERE id = ?
                    """, body.get("aiMonitorType"), body.getOrDefault("isEnable", "1"),
                    body.getOrDefault("status", "0"), id);
        }
    }

    /** 用于首页报警列表（AI + 监测） */
    public List<Map<String, Object>> latestAlarms(int limit) {
        return DbUtil.camelList(jdbc.queryForList("""
                SELECT * FROM (
                    SELECT CONCAT('AI-', a.id) COLLATE utf8mb4_general_ci AS id,
                           a.alert_time AS alert_time,
                           a.alert_type COLLATE utf8mb4_general_ci AS alert_type,
                           a.alert_content COLLATE utf8mb4_general_ci AS content,
                           e.asset_name COLLATE utf8mb4_general_ci AS equipment_name,
                           l.location_name COLLATE utf8mb4_general_ci AS location_name,
                           a.alert_status COLLATE utf8mb4_general_ci AS status,
                           'AI识别' COLLATE utf8mb4_general_ci AS source,
                           NULL AS danger_level
                    FROM ai_alert a
                    LEFT JOIN equipment_assets e ON a.equipment_id = e.asset_id
                    LEFT JOIN equipment_location l ON e.location_id = l.location_id
                    UNION ALL
                    SELECT CONCAT('M-', m.id) COLLATE utf8mb4_general_ci AS id,
                           m.create_time AS alert_time,
                           CASE m.alert_type WHEN '1' THEN '监测报警' ELSE '监测预警' END COLLATE utf8mb4_general_ci AS alert_type,
                           m.content COLLATE utf8mb4_general_ci AS content,
                           e.asset_name COLLATE utf8mb4_general_ci AS equipment_name,
                           l.location_name COLLATE utf8mb4_general_ci AS location_name,
                           CASE m.handle_state WHEN '1' THEN '3' ELSE '1' END COLLATE utf8mb4_general_ci AS status,
                           '设备监测' COLLATE utf8mb4_general_ci AS source,
                           CASE m.alert_type WHEN '1' THEN '中危' ELSE '低危' END COLLATE utf8mb4_general_ci AS danger_level
                    FROM monitor_point_alert m
                    LEFT JOIN equipment_assets e ON m.equipment_id = e.asset_id
                    LEFT JOIN equipment_location l ON e.location_id = l.location_id
                ) t ORDER BY alert_time DESC LIMIT ?
                """, limit));
    }

    /** 视频连续识别时，60 秒内同设备同类型只保留一条未处理告警，避免刷屏。返回是否新增。 */
    public boolean insertAiAlert(Integer equipmentId, String type, String content, String img) {
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id FROM ai_alert
                WHERE equipment_id = ? AND alert_type = ? AND alert_status = '1'
                  AND alert_time >= DATE_SUB(NOW(), INTERVAL 60 SECOND)
                ORDER BY id DESC LIMIT 1
                """, equipmentId, type);
        if (!existing.isEmpty()) {
            jdbc.update("""
                    UPDATE ai_alert SET alert_time = NOW(), alert_content = ?,
                           alert_img = COALESCE(?, alert_img), update_time = NOW()
                    WHERE id = ?
                    """, content, img, existing.get(0).get("id"));
            return false;
        }
        jdbc.update("""
                INSERT INTO ai_alert (alert_time, alert_type, alert_content, alert_img, create_time,
                                      update_time, alert_status, equipment_id)
                VALUES (NOW(), ?, ?, ?, NOW(), NOW(), '1', ?)
                """, type, content, img, equipmentId);
        return true;
    }

    /**
     * 设备级报警合并：同一设备、同一报警类型、同一内容前缀在 rangeSeconds 内只保留一条未处理记录。
     * 用于塔机力矩/风速、升降机超重/超速/倾角、塔机 AI 预测等没有监测点配置的报警。
     */
    public void insertOrMergeEquipmentAlert(Integer equipmentId, double value, String content,
                                            String alertType, String category, int rangeSeconds) {
        if (equipmentId == null || content == null || content.isBlank()) {
            return;
        }
        String prefix = content.substring(0, Math.min(7, content.length()));
        String lockKey = equipmentId + ":" + category + ":" + prefix;
        Object lock = equipmentAlertLocks.computeIfAbsent(lockKey, key -> new Object());
        synchronized (lock) {
            List<Map<String, Object>> existing = jdbc.queryForList("""
                    SELECT id FROM monitor_point_alert
                    WHERE equipment_id = ? AND alert_type = ? AND LEFT(content, 7) = LEFT(?, 7)
                      AND handle_state = '0' AND create_time >= DATE_SUB(NOW(), INTERVAL ? SECOND)
                    ORDER BY id DESC LIMIT 1
                    """, equipmentId, alertType, prefix, Math.max(rangeSeconds, 1));
            if (!existing.isEmpty()) {
                jdbc.update("""
                        UPDATE monitor_point_alert SET monitor_data = ?, content = ?, create_time = NOW()
                        WHERE id = ?
                        """, String.valueOf(value), content, existing.get(0).get("id"));
                clearStatsCache();
                return;
            }
            insertMonitorAlert(null, equipmentId, String.valueOf(value), content, alertType, category);
        }
    }

    /** 判断 60 秒内是否已有同设备同类型的未处理 AI 告警 */
    public boolean hasRecentAiAlert(Integer equipmentId, String type) {
        if (equipmentId == null) {
            return false;
        }
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_alert
                WHERE equipment_id = ? AND alert_type = ? AND alert_status = '1'
                  AND alert_time >= DATE_SUB(NOW(), INTERVAL 60 SECOND)
                """, Long.class, equipmentId, type);
        return count != null && count > 0;
    }

    public void insertMonitorAlert(Integer monitorPointId, Integer equipmentId, String value, String content,
                                   String alertType, String monitorAlertType) {
        jdbc.update("""
                INSERT INTO monitor_point_alert (monitor_point_id, equipment_id, create_time, monitor_data,
                        content, handle_state, alert_type, monitor_alert_type)
                VALUES (?, ?, NOW(), ?, ?, '0', ?, ?)
                """, monitorPointId, equipmentId, value, content, alertType, monitorAlertType);
        clearStatsCache();
    }

    public void insertOfflineRecord(Integer equipmentId, int status) {
        jdbc.update("INSERT INTO equipment_offline (equipment_id, status, monitor_time) VALUES (?, ?, NOW())",
                equipmentId, status);
    }

    public LocalDateTime now() {
        return LocalDateTime.now();
    }
}
