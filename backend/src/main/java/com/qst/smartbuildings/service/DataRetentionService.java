package com.qst.smartbuildings.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * 数据保留策略：定期清理过期的原始报文与时序数据，避免生产库无限增长。
 */
@Service
public class DataRetentionService {

    private static final Logger log = LoggerFactory.getLogger(DataRetentionService.class);
    private static final int BATCH_SIZE = 5000;

    private final JdbcTemplate jdbc;
    private final boolean enabled;
    private final int deviceDataDays;
    private final int environmentDays;
    private final int monitorValueDays;
    private final int towerDays;
    private final int elevatorDays;
    private final int aiAlertDays;

    public DataRetentionService(JdbcTemplate jdbc,
                                @Value("${app.retention.enabled:true}") boolean enabled,
                                @Value("${app.retention.device-data-days:30}") int deviceDataDays,
                                @Value("${app.retention.environment-days:180}") int environmentDays,
                                @Value("${app.retention.monitor-value-days:180}") int monitorValueDays,
                                @Value("${app.retention.tower-days:180}") int towerDays,
                                @Value("${app.retention.elevator-days:180}") int elevatorDays,
                                @Value("${app.retention.ai-alert-days:365}") int aiAlertDays) {
        this.jdbc = jdbc;
        this.enabled = enabled;
        this.deviceDataDays = deviceDataDays;
        this.environmentDays = environmentDays;
        this.monitorValueDays = monitorValueDays;
        this.towerDays = towerDays;
        this.elevatorDays = elevatorDays;
        this.aiAlertDays = aiAlertDays;
    }

    @Scheduled(cron = "${app.retention.cron:0 30 2 * * ?}")
    public void cleanup() {
        if (!enabled) {
            return;
        }
        try {
            purge("device_data", "report_time", deviceDataDays);
            purge("environment_value", "monitor_time", environmentDays);
            purge("monitor_value", "monitor_time", monitorValueDays);
            purge("tower_data", "monitor_time", towerDays);
            purge("elevator_data", "monitor_time", elevatorDays);
            purge("ai_alert", "alert_time", aiAlertDays);
        } catch (Exception e) {
            log.warn("数据保留清理任务异常: {}", e.getMessage());
        }
    }

    private void purge(String table, String timeColumn, int days) {
        if (days <= 0) {
            return;
        }
        long total = 0;
        int deleted;
        int rounds = 0;
        do {
            deleted = jdbc.update(
                    "DELETE FROM " + table + " WHERE " + timeColumn
                            + " < DATE_SUB(NOW(), INTERVAL ? DAY) LIMIT " + BATCH_SIZE, days);
            total += deleted;
            rounds++;
        } while (deleted >= BATCH_SIZE && rounds < 100);
        if (total > 0) {
            log.info("数据保留清理 {}: 删除 {} 条，保留 {} 天", table, total, days);
        }
    }
}
