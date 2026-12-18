package com.qst.smartbuildings.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * 环境周期数据聚合：每小时/每天把 real_time 数据统计为 hour_time / day_time。
 * 对应《建筑安全3》环境数据处理中的周期数据处理。
 */
@Service
public class EnvironmentAggregationService {

    private static final Logger log = LoggerFactory.getLogger(EnvironmentAggregationService.class);

    private final JdbcTemplate jdbc;
    private final boolean enabled;

    public EnvironmentAggregationService(JdbcTemplate jdbc,
                                         @Value("${app.environment.aggregation-enabled:true}") boolean enabled) {
        this.jdbc = jdbc;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${app.environment.hourly-cron:0 5 * * * ?}")
    public void hourlyJob() {
        if (!enabled) {
            return;
        }
        try {
            LocalDateTime end = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS);
            int count = aggregate(end.minusHours(1), end, "hour_time");
            if (count > 0) {
                log.info("环境小时数据聚合完成：{} 个监测点", count);
            }
        } catch (Exception e) {
            log.warn("环境小时数据聚合失败: {}", e.getMessage());
        }
    }

    @Scheduled(cron = "${app.environment.daily-cron:0 10 0 * * ?}")
    public void dailyJob() {
        if (!enabled) {
            return;
        }
        try {
            LocalDate yesterday = LocalDate.now().minusDays(1);
            int count = aggregate(yesterday.atStartOfDay(), yesterday.plusDays(1).atStartOfDay(), "day_time");
            if (count > 0) {
                log.info("环境日数据聚合完成：{} 个监测点", count);
            }
        } catch (Exception e) {
            log.warn("环境日数据聚合失败: {}", e.getMessage());
        }
    }

    /** 手动补算：最近一小时和最近一天 */
    public Map<String, Object> aggregateNow() {
        LocalDateTime end = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS);
        int hourly = aggregate(end.minusHours(1), end, "hour_time");
        LocalDate yesterday = LocalDate.now().minusDays(1);
        int daily = aggregate(yesterday.atStartOfDay(), yesterday.plusDays(1).atStartOfDay(), "day_time");
        return Map.of("hourly", hourly, "daily", daily);
    }

    private int aggregate(LocalDateTime start, LocalDateTime end, String dateType) {
        List<String> pointCodes = jdbc.queryForList(
                "SELECT point_code FROM environment_monitor_point WHERE point_code IS NOT NULL", String.class);
        int count = 0;
        Timestamp startTs = Timestamp.valueOf(start);
        Timestamp endTs = Timestamp.valueOf(end);
        for (String pointCode : pointCodes) {
            List<Double> values = jdbc.queryForList("""
                    SELECT `value` FROM environment_value
                    WHERE monitor_point_code = ? AND date_type = 'real_time'
                      AND monitor_time >= ? AND monitor_time < ? AND `value` IS NOT NULL
                    """, Double.class, pointCode, startTs, endTs);
            if (values.isEmpty()) {
                continue;
            }
            double sum = 0;
            double max = -Double.MAX_VALUE;
            double min = Double.MAX_VALUE;
            for (Double value : values) {
                sum += value;
                max = Math.max(max, value);
                min = Math.min(min, value);
            }
            double avg = sum / values.size();
            List<Map<String, Object>> existing = jdbc.queryForList("""
                    SELECT id FROM environment_value
                    WHERE monitor_point_code = ? AND date_type = ? AND monitor_time = ?
                    ORDER BY id ASC LIMIT 1
                    """, pointCode, dateType, startTs);
            if (existing.isEmpty()) {
                jdbc.update("""
                        INSERT INTO environment_value
                          (monitor_point_code, asset_id, `value`, avg_value, max_value, min_value, monitor_time, date_type)
                        VALUES (?, NULL, ?, ?, ?, ?, ?, ?)
                        """, pointCode, avg, avg, max, min, startTs, dateType);
            } else {
                jdbc.update("""
                        UPDATE environment_value
                        SET `value` = ?, avg_value = ?, max_value = ?, min_value = ?
                        WHERE id = ?
                        """, avg, avg, max, min, existing.get(0).get("id"));
            }
            count++;
        }
        return count;
    }
}
