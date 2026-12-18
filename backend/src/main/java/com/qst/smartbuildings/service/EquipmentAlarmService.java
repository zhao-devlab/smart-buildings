package com.qst.smartbuildings.service;

import com.alibaba.fastjson.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 塔机/升降机额定值报警（对应《建筑安全3》第 3 章）。
 * 塔机：力矩 90%/110% 额定值，风速 10.8 / 17.2 m/s；
 * 升降机：载重 90%/110% 额定值，速度 90%/110% 额定值，倾角 5°/8°。
 */
@Service
public class EquipmentAlarmService {

    private static final Logger log = LoggerFactory.getLogger(EquipmentAlarmService.class);
    private static final int MERGE_SECONDS = 300;

    private final JdbcTemplate jdbc;
    private final AlertService alertService;
    private final double towerMomentUnitFactor;
    private final double towerWindWarn;
    private final double towerWindAlarm;
    private final double elevatorWeightUnitFactor;
    private final double elevatorSpeedUnitFactor;
    private final double elevatorAngleWarn;
    private final double elevatorAngleAlarm;
    private final double fallbackRatedWeight;
    private final double fallbackRatedSpeed;
    private final double maxPlausibleRatio;
    private final ConcurrentHashMap<String, Long> lastSkipLog = new ConcurrentHashMap<>();

    public EquipmentAlarmService(JdbcTemplate jdbc, AlertService alertService,
                                 @Value("${app.alarm.tower.moment-unit-factor:1.0}") double towerMomentUnitFactor,
                                 @Value("${app.alarm.tower.wind-warn:10.8}") double towerWindWarn,
                                 @Value("${app.alarm.tower.wind-alarm:17.2}") double towerWindAlarm,
                                 @Value("${app.alarm.elevator.weight-unit-factor:1.0}") double elevatorWeightUnitFactor,
                                 @Value("${app.alarm.elevator.speed-unit-factor:1.0}") double elevatorSpeedUnitFactor,
                                 @Value("${app.alarm.elevator.angle-warn:5}") double elevatorAngleWarn,
                                 @Value("${app.alarm.elevator.angle-alarm:8}") double elevatorAngleAlarm,
                                 @Value("${app.alarm.elevator.fallback-rated-weight:1000}") double fallbackRatedWeight,
                                 @Value("${app.alarm.elevator.fallback-rated-speed:30}") double fallbackRatedSpeed,
                                 @Value("${app.alarm.max-plausible-ratio:3.0}") double maxPlausibleRatio) {
        this.jdbc = jdbc;
        this.alertService = alertService;
        this.towerMomentUnitFactor = towerMomentUnitFactor;
        this.towerWindWarn = towerWindWarn;
        this.towerWindAlarm = towerWindAlarm;
        this.elevatorWeightUnitFactor = elevatorWeightUnitFactor;
        this.elevatorSpeedUnitFactor = elevatorSpeedUnitFactor;
        this.elevatorAngleWarn = elevatorAngleWarn;
        this.elevatorAngleAlarm = elevatorAngleAlarm;
        this.fallbackRatedWeight = fallbackRatedWeight;
        this.fallbackRatedSpeed = fallbackRatedSpeed;
        this.maxPlausibleRatio = maxPlausibleRatio;
    }

    public void checkTower(Integer assetId, JSONObject props) {
        if (assetId == null || props == null) {
            return;
        }
        Double ratedMoment = firstDouble("SELECT rated_moment FROM tower_info WHERE asset_id = ? LIMIT 1", assetId);
        double moment = props.getDoubleValue("moment");
        if (ratedMoment != null && ratedMoment > 0 && moment > 0) {
            double rated = ratedMoment * towerMomentUnitFactor;
            if (moment > rated * maxPlausibleRatio) {
                logSkip(assetId, "moment", moment, rated);
            } else if (moment > rated * 1.1) {
                alert(assetId, moment, "塔机力矩报警：当前力矩 " + fmt(moment)
                        + "，超过额定力矩110%（" + fmt(rated * 1.1) + "）", "1", "2");
            } else if (moment > rated * 0.9) {
                alert(assetId, moment, "塔机力矩预警：当前力矩 " + fmt(moment)
                        + "，超过额定力矩90%（" + fmt(rated * 0.9) + "）", "0", "2");
            }
        }

        double windSpeed = props.getDoubleValue("windSpeed");
        if (windSpeed > towerWindAlarm) {
            alert(assetId, windSpeed, "塔机风速报警：当前风速 " + fmt(windSpeed)
                    + "m/s，超过 " + fmt(towerWindAlarm) + "m/s", "1", "2");
        } else if (windSpeed > towerWindWarn) {
            alert(assetId, windSpeed, "塔机风速预警：当前风速 " + fmt(windSpeed)
                    + "m/s，超过 " + fmt(towerWindWarn) + "m/s", "0", "2");
        }
    }

    public void checkElevator(Integer assetId, JSONObject props) {
        if (assetId == null || props == null) {
            return;
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT rated_weight, ascending_speed FROM elevator_info WHERE asset_id = ? LIMIT 1", assetId);
        double ratedWeight = fallbackRatedWeight;
        double ratedSpeed = fallbackRatedSpeed;
        if (!rows.isEmpty()) {
            ratedWeight = doubleValue(rows.get(0).get("rated_weight"), fallbackRatedWeight);
            ratedSpeed = doubleValue(rows.get(0).get("ascending_speed"), fallbackRatedSpeed);
        }
        ratedWeight *= elevatorWeightUnitFactor;
        ratedSpeed *= elevatorSpeedUnitFactor;

        double weight = props.getDoubleValue("weight");
        if (weight > 0 && ratedWeight > 0) {
            if (weight > ratedWeight * maxPlausibleRatio) {
                logSkip(assetId, "weight", weight, ratedWeight);
            } else if (weight > ratedWeight * 1.1) {
                alert(assetId, weight, "升降机超重报警：当前载重 " + fmt(weight)
                        + "，超过额定重量110%（" + fmt(ratedWeight * 1.1) + "）", "1", "3");
            } else if (weight > ratedWeight * 0.9) {
                alert(assetId, weight, "升降机超重预警：当前载重 " + fmt(weight)
                        + "，超过额定重量90%（" + fmt(ratedWeight * 0.9) + "）", "0", "3");
            }
        }

        double speed = props.getDoubleValue("speed");
        if (speed > 0 && ratedSpeed > 0) {
            if (speed > ratedSpeed * maxPlausibleRatio) {
                logSkip(assetId, "speed", speed, ratedSpeed);
            } else if (speed > ratedSpeed * 1.1) {
                alert(assetId, speed, "升降机超速报警：当前速度 " + fmt(speed)
                        + "，超过额定速度110%（" + fmt(ratedSpeed * 1.1) + "）", "1", "3");
            } else if (speed > ratedSpeed * 0.9) {
                alert(assetId, speed, "升降机超速预警：当前速度 " + fmt(speed)
                        + "，超过额定速度90%（" + fmt(ratedSpeed * 0.9) + "）", "0", "3");
            }
        }

        double angle = Math.max(Math.abs(props.getDoubleValue("xAngle")), Math.abs(props.getDoubleValue("yAngle")));
        if (angle > elevatorAngleAlarm) {
            alert(assetId, angle, "升降机倾角报警：当前倾角 " + fmt(angle)
                    + "°，超过 " + fmt(elevatorAngleAlarm) + "°", "1", "3");
        } else if (angle > elevatorAngleWarn) {
            alert(assetId, angle, "升降机倾角预警：当前倾角 " + fmt(angle)
                    + "°，超过 " + fmt(elevatorAngleWarn) + "°", "0", "3");
        }
    }

    private void alert(Integer assetId, double value, String content, String alertType, String category) {
        alertService.insertOrMergeEquipmentAlert(assetId, value, content, alertType, category, MERGE_SECONDS);
    }

    private Double firstDouble(String sql, Object... args) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
            if (rows.isEmpty()) {
                return null;
            }
            return doubleValue(rows.get(0).values().iterator().next(), 0);
        } catch (Exception e) {
            return null;
        }
    }

    private double doubleValue(Object value, double def) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value != null) {
            try {
                return Double.parseDouble(value.toString());
            } catch (NumberFormatException ignore) {
                // ignore
            }
        }
        return def;
    }

    private String fmt(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private void logSkip(Integer assetId, String metric, double actual, double rated) {
        String key = assetId + ":" + metric;
        long now = System.currentTimeMillis();
        Long last = lastSkipLog.get(key);
        if (last == null || now - last > 600_000) {
            lastSkipLog.put(key, now);
            log.warn("设备 {} 的 {} 实际值 {} 与额定值 {} 量纲差异过大，已跳过额定比例判断；请检查设备基础参数单位",
                    assetId, metric, fmt(actual), fmt(rated));
        }
    }
}
