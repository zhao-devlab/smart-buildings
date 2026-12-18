package com.qst.smartbuildings.tcp;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.qst.smartbuildings.common.EquipmentTypeConst;
import com.qst.smartbuildings.service.AlertService;
import com.qst.smartbuildings.service.EquipmentAlarmService;
import com.qst.smartbuildings.service.MonitorPointService;
import com.qst.smartbuildings.entity.EquipmentMonitorPoint;
import com.qst.smartbuildings.entity.EnvironmentMonitorPoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TCP 设备数据解析与入库。
 * 报文格式：{"code":"td003","id":"td002","properties":{...}}
 */
@Service
public class DataIngestService {

    private static final Logger log = LoggerFactory.getLogger(DataIngestService.class);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbc;
    private final AlertService alertService;
    private final MonitorPointService monitorPointService;
    private final EquipmentAlarmService equipmentAlarmService;
    private final TransactionTemplate transactionTemplate;
    /** 同一监测点/设备的报警合并串行化，避免并发上报时重复插入 */
    private final ConcurrentHashMap<String, Object> alertLocks = new ConcurrentHashMap<>();

    public DataIngestService(JdbcTemplate jdbc, AlertService alertService,
                             MonitorPointService monitorPointService,
                             EquipmentAlarmService equipmentAlarmService,
                             TransactionTemplate transactionTemplate) {
        this.jdbc = jdbc;
        this.alertService = alertService;
        this.monitorPointService = monitorPointService;
        this.equipmentAlarmService = equipmentAlarmService;
        this.transactionTemplate = transactionTemplate;
    }

    public String handle(String message) {
        JSONObject json;
        try {
            json = JSON.parseObject(message);
        } catch (Exception e) {
            log.warn("无法解析TCP报文: {}", message);
            return error("invalid json");
        }
        String code = json.getString("code");
        Object id = json.get("id");
        JSONObject parsedProps = json.getJSONObject("properties");
        final JSONObject props = parsedProps == null ? new JSONObject() : parsedProps;
        String deviceType = resolveType(code, props);
        Integer assetId = resolveAsset(code, id, deviceType);
        LocalDateTime now = LocalDateTime.now();

        try {
            // 原始报文、在线状态、业务数据、报警在同一事务内提交
            transactionTemplate.executeWithoutResult(status -> {
                persistRaw(code, id, props, now);
                if (assetId != null) {
                    markOnline(assetId, now);
                }
                switch (deviceType) {
                    case "tower" -> handleTower(assetId, props, now);
                    case "elevator" -> handleElevator(assetId, props, now);
                    case "highFormwork" -> handleHf(assetId, props, now);
                    case "deepFoundation" -> handleDfp(assetId, props, now);
                    case "environment" -> handleEnvironment(assetId, props, now);
                    case "spray" -> handleSpray(assetId, props, now);
                    default -> log.info("未识别的设备类型 code={} id={}", code, id);
                }
            });
        } catch (Exception e) {
            log.error("处理设备数据失败 code={} id={}", code, id, e);
            return error(e.getMessage());
        }
        return "{\"code\":0,\"msg\":\"success\"}";
    }

    /** 所有报文统一留痕；失败只记录日志，不影响业务处理 */
    private void persistRaw(String code, Object id, JSONObject props, LocalDateTime now) {
        try {
            jdbc.update("INSERT INTO device_data (device_id, device_code, properties, report_time) VALUES (?,?,?,?)",
                    id == null ? String.valueOf(code) : id.toString(), code, props.toJSONString(),
                    Timestamp.valueOf(now));
        } catch (Exception e) {
            log.warn("保存设备原始报文失败: {}", e.getMessage());
        }
    }

    private String error(String msg) {
        return "{\"code\":500,\"msg\":\"" + (msg == null ? "error" : msg.replace("\"", "'")) + "\"}";
    }

    // ============================ 类型与设备识别 ============================

    private String resolveType(String code, JSONObject props) {
        String c = code == null ? "" : code.toLowerCase(Locale.ROOT);
        if (c.contains("tower") || c.startsWith("td") || c.contains("tc")) return "tower";
        if (c.contains("ee") || c.contains("elevator") || c.contains("sjj")) return "elevator";
        if (c.contains("hfm") || c.contains("gzm")) return "highFormwork";
        if (c.contains("dfp") || c.contains("sjk")) return "deepFoundation";
        if (c.contains("env") || c.contains("hj")) return "environment";
        if (c.contains("pl") || c.contains("spray")) return "spray";
        if (props.containsKey("moment") || props.containsKey("rotation")) return "tower";
        if (props.containsKey("weightPercent") || props.containsKey("liftingDirection")) return "elevator";
        if (props.containsKey("batteryLevel") || props.containsKey("pressure")) return "highFormwork";
        if (props.containsKey("strain") || props.containsKey("earthPressure")) return "deepFoundation";
        if (props.containsKey("pm25") || props.containsKey("temp")) return "environment";
        if (props.containsKey("status")) return "spray";
        return "unknown";
    }

    private Integer typeIdOf(String deviceType) {
        return switch (deviceType) {
            case "tower" -> EquipmentTypeConst.TOWER_TYPE_ID;
            case "elevator" -> EquipmentTypeConst.ELEVATOR_TYPE_ID;
            case "highFormwork" -> EquipmentTypeConst.HIGH_FORMWORK_TYPE_ID;
            case "deepFoundation" -> EquipmentTypeConst.Deep_Foundation_PIT_TYPE_ID;
            case "environment" -> EquipmentTypeConst.ENVIRONMENT_TYPE_ID;
            case "spray" -> EquipmentTypeConst.SPRINKLER_TYPE_ID;
            default -> null;
        };
    }

    private Integer resolveAsset(String code, Object id, String deviceType) {
        Integer typeId = typeIdOf(deviceType);
        if (typeId == null) {
            return null;
        }
        String deviceId = id == null ? null : id.toString();
        // 1. platform_eq_code 与 code 匹配
        Integer assetId = firstAsset("SELECT asset_id FROM equipment_assets WHERE type_id = ? AND " +
                "LOWER(platform_eq_code) = LOWER(?) ORDER BY asset_id LIMIT 1", typeId, code);
        // 2. platform_eq_code 与 id 匹配
        if (assetId == null && deviceId != null) {
            assetId = firstAsset("SELECT asset_id FROM equipment_assets WHERE type_id = ? AND " +
                    "LOWER(platform_eq_code) = LOWER(?) ORDER BY asset_id LIMIT 1", typeId, deviceId);
        }
        // 3. asset_code 与 id 匹配
        if (assetId == null && deviceId != null) {
            assetId = firstAsset("SELECT asset_id FROM equipment_assets WHERE type_id = ? AND " +
                    "LOWER(asset_code) = LOWER(?) ORDER BY asset_id LIMIT 1", typeId, deviceId);
        }
        // 4. 同类型第一台
        if (assetId == null) {
            assetId = firstAsset("SELECT asset_id FROM equipment_assets WHERE type_id = ? " +
                    "ORDER BY sort ASC, asset_id ASC LIMIT 1", typeId);
        }
        return assetId;
    }

    private Integer firstAsset(String sql, Object... args) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
            return rows.isEmpty() ? null : Integer.valueOf(rows.get(0).get("asset_id").toString());
        } catch (Exception e) {
            return null;
        }
    }

    private void markOnline(Integer assetId, LocalDateTime now) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT offline_status, location_id FROM equipment_assets WHERE asset_id = ?", assetId);
            if (rows.isEmpty()) {
                return;
            }
            String status = String.valueOf(rows.get(0).get("offline_status"));
            if (!"1".equals(status)) {
                jdbc.update("UPDATE equipment_assets SET offline_status = '1', offline_date = ? WHERE asset_id = ?",
                        Timestamp.valueOf(now), assetId);
                alertService.insertOfflineRecord(assetId, 1);
            } else {
                jdbc.update("UPDATE equipment_assets SET offline_date = ? WHERE asset_id = ?",
                        Timestamp.valueOf(now), assetId);
            }
        } catch (Exception e) {
            log.warn("更新设备在线状态失败: {}", e.getMessage());
        }
    }

    // ============================ 塔机 ============================

    private void handleTower(Integer assetId, JSONObject p, LocalDateTime now) {
        if (assetId == null) {
            return;
        }
        boolean workData = p.containsKey("startTime") && p.containsKey("liftingPointHeight");
        if (workData) {
            jdbc.update("""
                    INSERT INTO tower_work (asset_id, start_time, end_time, weight, remarks, create_time,
                        max_radius, start_angle, max_percent, max_height, end_angle, min_radius, max_load,
                        max_wind_speed, min_height, lifting_point_radius, lifting_point_height,
                        lifting_point_radius_unload, lifting_point_height_unload)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """, assetId, timestamp(p.getString("startTime"), now), timestamp(p.getString("endTime"), now),
                    num(p, "weight"), "TCP模拟上报", Timestamp.valueOf(now), num(p, "maxRadius"),
                    num(p, "startAngle"), num(p, "maxPercent"), num(p, "maxHeight"), num(p, "endAngle"),
                    num(p, "minRadius"), num(p, "maxLoad"), num(p, "maxWindSpeed"), num(p, "minHeight"),
                    num(p, "liftingPointRadius"), num(p, "liftingPointHeight"),
                    num(p, "liftingPointRadiusUnload"), num(p, "liftingPointHeightUnload"));
            return;
        }
        LocalDateTime monitorTime = timestamp(p.getString("monitorTime"), now);
        jdbc.update("""
                INSERT INTO tower_data (asset_id, monitor_time, weight, amplitude, obliguity, wind_speed,
                    moment, height, rotation)
                VALUES (?,?,?,?,?,?,?,?,?)
                """, assetId, Timestamp.valueOf(monitorTime), num(p, "weight"), num(p, "amplitude"),
                num(p, "obliguity"), num(p, "windSpeed"), num(p, "moment"), num(p, "height"),
                (int) num(p, "rotation"));
        evaluateEquipmentPoints(assetId, p, monitorTime, "2");
        equipmentAlarmService.checkTower(assetId, p);
    }

    // ============================ 升降机 ============================

    private void handleElevator(Integer assetId, JSONObject p, LocalDateTime now) {
        if (assetId == null) {
            return;
        }
        boolean workData = p.containsKey("startTime") && p.containsKey("startFloor");
        if (workData) {
            jdbc.update("""
                    INSERT INTO elevator_work (asset_id, start_time, end_time, weight, remarks, create_time,
                        number_of_people, start_floor, end_floor, wind, speed, angle, angle_y, start_height,
                        end_height, height, direction)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """, assetId, timestamp(p.getString("startTime"), now), timestamp(p.getString("endTime"), now),
                    num(p, "weight"), p.getString("remarks") == null ? "TCP模拟上报" : p.getString("remarks"),
                    Timestamp.valueOf(now), (int) num(p, "numberOfPeople"), (int) num(p, "startFloor"),
                    (int) num(p, "endFloor"), num(p, "wind"), num(p, "speed"), num(p, "angle"),
                    num(p, "angleY"), num(p, "startHeight"), num(p, "endHeight"), num(p, "height"),
                    p.getString("direction"));
            return;
        }
        LocalDateTime monitorTime = timestamp(p.getString("monitorTime"), now);
        jdbc.update("""
                INSERT INTO elevator_data (asset_id, monitor_time, before_lock, after_lock, x_angle, y_angle,
                    height, speed, weight, weight_percent, start_height, end_height, lifting_direction,
                    warning_state, number_of_people, wind)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """, assetId, Timestamp.valueOf(monitorTime), p.getString("beforeLock"),
                p.getString("afterLock"), num(p, "xAngle"), num(p, "yAngle"), (int) num(p, "height"),
                num(p, "speed"), num(p, "weight"), num(p, "weightPercent"), num(p, "startHeight"),
                num(p, "endHeight"), p.getString("liftingDirection"), p.getString("warningState"),
                (int) num(p, "numberOfPeople"), num(p, "wind"));
        evaluateEquipmentPoints(assetId, p, monitorTime, "3");
        equipmentAlarmService.checkElevator(assetId, p);
    }

    // ============================ 高支模 / 深基坑 ============================

    private void handleHf(Integer assetId, JSONObject p, LocalDateTime now) {
        evaluateEquipmentPoints(assetId, p, timestamp(p.getString("monitorTime"), now), "1");
    }

    private void handleDfp(Integer assetId, JSONObject p, LocalDateTime now) {
        evaluateEquipmentPoints(assetId, p, timestamp(p.getString("monitorTime"), now), "1");
    }

    // ============================ 环境监测 ============================

    private void handleEnvironment(Integer assetId, JSONObject p, LocalDateTime now) {
        LocalDateTime monitorTime = timestamp(p.getString("monitorTime"), now);
        List<EnvironmentMonitorPoint> points = monitorPointService.envPointList().stream()
                .map(m -> JSON.parseObject(JSON.toJSONString(m), EnvironmentMonitorPoint.class))
                .toList();
        for (EnvironmentMonitorPoint point : points) {
            Double value = envValue(point.getPointCode(), p);
            if (value == null) {
                continue;
            }
            try {
                jdbc.update("""
                        INSERT INTO environment_value (monitor_point_code, asset_id, `value`, monitor_time, date_type)
                        VALUES (?,?,?,?,'real_time')
                        """, point.getPointCode(), assetId, value, Timestamp.valueOf(monitorTime));
            } catch (Exception e) {
                log.warn("保存环境数据失败 {}: {}", point.getPointCode(), e.getMessage());
            }
            evaluateEnvPoint(assetId, point, value, monitorTime);
        }
        // PM2.5 联动喷淋
        Double pm25 = envValue("pm25", p);
        if (pm25 != null) {
            handleSprayLinkage(assetId, pm25);
        }
    }

    private Double envValue(String code, JSONObject p) {
        if (code == null) {
            return null;
        }
        String key = switch (code.toLowerCase(Locale.ROOT)) {
            case "pm2.5" -> "pm25";
            case "pm10" -> "pm10";
            case "noise" -> "noise";
            case "temp" -> "temp";
            case "humi" -> "humi";
            case "winddir" -> "windDir";
            case "windspeed" -> "windSpeed";
            case "tsp" -> "tsp";
            case "airpres" -> "airPres";
            default -> code;
        };
        return p.containsKey(key) ? p.getDouble(key) : null;
    }

    private void evaluateEnvPoint(Integer assetId, EnvironmentMonitorPoint point, double value, LocalDateTime time) {
        String alertType = null;
        String limitText = null;
        if (point.getAlarmUpper() != null && point.getAlarmUpper().compareTo(BigDecimal.ZERO) != 0
                && value > point.getAlarmUpper().doubleValue()) {
            alertType = "1";
            limitText = "报警上限 " + point.getAlarmUpper().stripTrailingZeros().toPlainString();
        } else if (point.getAlarmLower() != null && point.getAlarmLower().compareTo(BigDecimal.ZERO) != 0
                && value < point.getAlarmLower().doubleValue()) {
            alertType = "1";
            limitText = "报警下限 " + point.getAlarmLower().stripTrailingZeros().toPlainString();
        } else if (point.getWarnUpper() != null && point.getWarnUpper().compareTo(BigDecimal.ZERO) != 0
                && value > point.getWarnUpper().doubleValue()) {
            alertType = "0";
            limitText = "预警上限 " + point.getWarnUpper().stripTrailingZeros().toPlainString();
        } else if (point.getWarnLower() != null && point.getWarnLower().compareTo(BigDecimal.ZERO) != 0
                && value < point.getWarnLower().doubleValue()) {
            alertType = "0";
            limitText = "预警下限 " + point.getWarnLower().stripTrailingZeros().toPlainString();
        }
        if (alertType == null) {
            return;
        }
        String content = "环境监测点【" + point.getPointName() + "】监测值 " + value
                + (point.getUnit() == null ? "" : point.getUnit()) + " 超过" + limitText;
        mergeAlert(null, assetId, point.getId(), point.getPointCode(), value, content, alertType, "4", 300, time);
    }

    private void handleSprayLinkage(Integer envAssetId, double pm25) {
        List<Map<String, Object>> sprayAssets = jdbc.queryForList(
                "SELECT asset_id, location_id FROM equipment_assets WHERE type_id = 137 ORDER BY asset_id LIMIT 1");
        if (sprayAssets.isEmpty()) {
            return;
        }
        Integer sprayId = Integer.valueOf(sprayAssets.get(0).get("asset_id").toString());
        Object locationId = sprayAssets.get(0).get("location_id");
        // 手动控制后 10 分钟内不做 PM2.5 自动联动，避免刚开启就被自动关闭
        List<Map<String, Object>> manualRows = jdbc.queryForList("""
                SELECT operation_time FROM spray_system
                WHERE equipment_id = ? AND trigger_type = 2
                  AND operation_reason NOT LIKE '定时喷淋%'
                  AND operation_time >= DATE_SUB(NOW(), INTERVAL 10 MINUTE)
                ORDER BY operation_time DESC LIMIT 1
                """, sprayId);
        if (!manualRows.isEmpty()) {
            return;
        }
        List<Map<String, Object>> lastRows = jdbc.queryForList("""
                SELECT operation_type, operation_time FROM spray_system
                WHERE equipment_id = ? ORDER BY operation_time DESC LIMIT 1
                """, sprayId);
        String lastType = lastRows.isEmpty() ? null : String.valueOf(lastRows.get(0).get("operation_type"));
        try {
            if (pm25 > 75 && !"1".equals(lastType)) {
                jdbc.update("""
                        INSERT INTO spray_system (monitor_point_id, location_id, equipment_id, trigger_type,
                            operation_type, operation_reason, operation_time)
                        VALUES (NULL, ?, ?, 1, '1', ?, NOW())
                        """, locationId, sprayId,
                        "PM2.5 监测值 " + pm25 + "μg/m³ 超过启动阈值 75μg/m³，自动开启喷淋");
            } else if (pm25 < 35 && "1".equals(lastType)) {
                jdbc.update("""
                        INSERT INTO spray_system (monitor_point_id, location_id, equipment_id, trigger_type,
                            operation_type, operation_reason, operation_time)
                        VALUES (NULL, ?, ?, 1, '0', ?, NOW())
                        """, locationId, sprayId,
                        "PM2.5 监测值 " + pm25 + "μg/m³ 低于关闭阈值 35μg/m³，自动关闭喷淋");
            }
        } catch (Exception e) {
            log.warn("喷淋联动失败: {}", e.getMessage());
        }
    }

    // ============================ 喷淋设备 ============================

    private void handleSpray(Integer assetId, JSONObject p, LocalDateTime now) {
        if (assetId == null) {
            return;
        }
        String status = p.getString("status");
        if (status == null) {
            status = String.valueOf(p.getIntValue("status"));
        }
        String normalized = "1".equals(status) ? "1" : "0";
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT location_id FROM equipment_assets WHERE asset_id = ?", assetId);
        Object locationId = rows.isEmpty() ? null : rows.get(0).get("location_id");
        jdbc.update("""
                INSERT INTO spray_system (monitor_point_id, location_id, equipment_id, trigger_type,
                    operation_type, operation_reason, operation_time)
                VALUES (NULL, ?, ?, 2, ?, ?, ?)
                """, locationId, assetId, normalized,
                "1".equals(normalized) ? "设备上报：喷淋开启" : "设备上报：喷淋关闭",
                Timestamp.valueOf(now));
        jdbc.update("UPDATE equipment_assets SET open_status = ? WHERE asset_id = ?", normalized, assetId);
    }

    // ============================ 监测点阈值判定 ============================

    private void evaluateEquipmentPoints(Integer assetId, JSONObject p, LocalDateTime time, String alertCategory) {
        if (assetId == null) {
            return;
        }
        List<EquipmentMonitorPoint> points = monitorPointService.pointsOfAsset(assetId);
        for (EquipmentMonitorPoint point : points) {
            Double value = valueForPoint(point.getPointCode(), p);
            if (value == null) {
                continue;
            }
            try {
                jdbc.update("""
                        INSERT INTO monitor_value (monitor_point_id, equipment_id, monitor_data, monitor_time)
                        VALUES (?,?,?,?)
                        """, point.getId(), assetId, String.valueOf(value), Timestamp.valueOf(time));
            } catch (Exception e) {
                log.warn("保存监测值失败 {}: {}", point.getPointCode(), e.getMessage());
            }
            String alertType = null;
            String limitText = null;
            if (point.getAlarmUpper() != null && value > point.getAlarmUpper().doubleValue()) {
                alertType = "1";
                limitText = "报警上限 " + point.getAlarmUpper().stripTrailingZeros().toPlainString();
            } else if (point.getWarnUpper() != null && value > point.getWarnUpper().doubleValue()) {
                alertType = "0";
                limitText = "预警上限 " + point.getWarnUpper().stripTrailingZeros().toPlainString();
            } else if (point.getAlarmLower() != null && value < point.getAlarmLower().doubleValue()) {
                alertType = "1";
                limitText = "报警下限 " + point.getAlarmLower().stripTrailingZeros().toPlainString();
            } else if (point.getWarnLower() != null && value < point.getWarnLower().doubleValue()) {
                alertType = "0";
                limitText = "预警下限 " + point.getWarnLower().stripTrailingZeros().toPlainString();
            }
            if (alertType == null) {
                continue;
            }
            String content = "监测点【" + point.getPointName() + "】监测值 " + value
                    + (point.getUnit() == null ? "" : point.getUnit()) + " 超过" + limitText;
            int range = point.getRangeTime() == null ? 300 : point.getRangeTime();
            mergeAlert(point.getId(), assetId, null, point.getPointCode(), value, content, alertType,
                    alertCategory, range, time);
        }
    }

    private Double valueForPoint(String pointCode, JSONObject p) {
        if (pointCode == null) {
            return null;
        }
        String c = pointCode.toUpperCase(Locale.ROOT);
        if (c.endsWith("_DZ")) return p.getDouble("weight");
        if (c.endsWith("_LJ")) return p.getDouble("moment");
        if (c.endsWith("_FD")) return p.getDouble("amplitude");
        if (c.endsWith("_FS")) return p.getDouble("windSpeed");
        if (c.endsWith("_QJ")) return p.getDouble("xAngle") != null ? p.getDouble("xAngle") : p.getDouble("obliquity");
        if (c.endsWith("_X")) return p.getDouble("xAngle");
        if (c.endsWith("_Y")) return p.getDouble("yAngle");
        if (c.endsWith("_DL")) return p.getDouble("batteryLevel");
        if (c.endsWith("_YL")) return p.getDouble("pressure");
        if (c.endsWith("_CJ")) return p.getDouble("settlement");
        if (c.endsWith("_YBLL")) return p.getDouble("strain");
        if (c.endsWith("_CJL")) return p.getDouble("settlementRate");
        if (c.endsWith("_TSYL")) return p.getDouble("earthPressure");
        if (c.endsWith("_DXSW") || c.endsWith("_WL")) return p.getDouble("waterLevel");
        if (c.contains("PM25")) return p.getDouble("pm25");
        if (c.contains("PM10")) return p.getDouble("pm10");
        return null;
    }

    /**
     * 报警合并：同一监测点、同一提醒级别在 rangeTime 秒内只保留一条未处理记录
     */
    private void mergeAlert(Integer equipmentPointId, Integer assetId, Integer envPointId, String pointCode,
                            double value, String content, String alertType, String category, int rangeSeconds,
                            LocalDateTime time) {
        Integer monitorPointId = equipmentPointId != null ? equipmentPointId : envPointId;
        String contentPrefix = content == null ? "" : content.substring(0, Math.min(7, content.length()));
        String lockKey = monitorPointId != null
                ? "point:" + monitorPointId
                : "asset:" + assetId + ":" + category + ":" + contentPrefix;
        Object lock = alertLocks.computeIfAbsent(lockKey, key -> new Object());
        synchronized (lock) {
            try {
                List<Map<String, Object>> existing;
                if (monitorPointId != null) {
                    existing = jdbc.queryForList("""
                            SELECT id FROM monitor_point_alert
                            WHERE monitor_point_id = ? AND alert_type = ? AND handle_state = '0'
                              AND create_time >= DATE_SUB(NOW(), INTERVAL ? SECOND)
                            ORDER BY id DESC LIMIT 1
                            """, monitorPointId, alertType, Math.max(rangeSeconds, 1));
                } else {
                    existing = jdbc.queryForList("""
                            SELECT id FROM monitor_point_alert
                            WHERE equipment_id = ? AND alert_type = ? AND LEFT(content, 7) = LEFT(?, 7)
                              AND handle_state = '0' AND create_time >= DATE_SUB(NOW(), INTERVAL ? SECOND)
                            ORDER BY id DESC LIMIT 1
                            """, assetId, alertType, contentPrefix, Math.max(rangeSeconds, 1));
                }
                if (!existing.isEmpty()) {
                    String id = existing.get(0).get("id").toString();
                    jdbc.update("""
                            UPDATE monitor_point_alert SET monitor_data = ?, content = ?, create_time = ?
                            WHERE id = ?
                            """, String.valueOf(value), content, Timestamp.valueOf(time), id);
                    alertService.clearStatsCache();
                    return;
                }
                alertService.insertMonitorAlert(monitorPointId, assetId, String.valueOf(value), content,
                        alertType, category);
            } catch (Exception e) {
                log.warn("写入/合并报警失败: {}", e.getMessage());
            }
        }
    }

    // ============================ 工具 ============================

    private double num(JSONObject p, String key) {
        if (p == null || !p.containsKey(key)) {
            return 0;
        }
        try {
            return p.getDoubleValue(key);
        } catch (Exception e) {
            return 0;
        }
    }

    private LocalDateTime timestamp(String text, LocalDateTime def) {
        if (text == null || text.isBlank()) {
            return def;
        }
        try {
            return LocalDateTime.parse(text.replace('/', '-').trim(), TIME_FORMAT);
        } catch (Exception e) {
            return def;
        }
    }
}
