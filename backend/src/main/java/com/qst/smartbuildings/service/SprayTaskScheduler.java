package com.qst.smartbuildings.service;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 喷淋定时任务执行器：每分钟检查到期任务，开启喷淋，按 duration 分钟自动关闭，
 * 并推进下一次执行时间。对应《建筑安全3》喷淋模块的定时任务触发。
 */
@Service
public class SprayTaskScheduler {

    private static final Logger log = LoggerFactory.getLogger(SprayTaskScheduler.class);

    private final JdbcTemplate jdbc;
    private final boolean enabled;
    private final int maxDelayMinutes;
    private final ScheduledExecutorService closeExecutor = Executors.newScheduledThreadPool(2);
    private final ConcurrentHashMap<Integer, ScheduledFuture<?>> pendingClose = new ConcurrentHashMap<>();

    public SprayTaskScheduler(JdbcTemplate jdbc,
                              @Value("${app.spray.scheduler-enabled:true}") boolean enabled,
                              @Value("${app.spray.max-delay-minutes:120}") int maxDelayMinutes) {
        this.jdbc = jdbc;
        this.enabled = enabled;
        this.maxDelayMinutes = maxDelayMinutes;
    }

    @Scheduled(fixedDelayString = "${app.spray.check-interval-ms:60000}", initialDelay = 25000)
    public void scheduledCheck() {
        if (!enabled) {
            return;
        }
        try {
            int count = runDue();
            if (count > 0) {
                log.info("喷淋定时任务执行 {} 条", count);
            }
        } catch (Exception e) {
            log.warn("喷淋定时任务检查失败: {}", e.getMessage());
        }
    }

    /** 立即检查一次到期任务，返回实际执行数量 */
    public int runDue() {
        List<Map<String, Object>> tasks = jdbc.queryForList("""
                SELECT id, task_name, next_time, duration, cycle, cycle_unit, location_id
                FROM spray_task
                WHERE is_enable = '1' AND next_time IS NOT NULL AND next_time <= NOW()
                ORDER BY next_time ASC
                """);
        int executed = 0;
        LocalDateTime now = LocalDateTime.now();
        for (Map<String, Object> task : tasks) {
            try {
                Integer taskId = intValue(task.get("id"));
                LocalDateTime nextTime = timeValue(task.get("next_time"));
                if (taskId == null || nextTime == null) {
                    continue;
                }
                if (nextTime.isBefore(now.minusMinutes(maxDelayMinutes))) {
                    // 服务停机期间错过的任务不补执行，只推进到下一次
                    advance(taskId, nextTime, task, now);
                    continue;
                }
                Map<String, Object> equipment = sprayEquipment(intValue(task.get("location_id")));
                if (equipment == null) {
                    log.warn("喷淋任务 {} 未找到可用喷淋设备", task.get("task_name"));
                    advance(taskId, nextTime, task, now);
                    continue;
                }
                Integer equipmentId = intValue(equipment.get("asset_id"));
                Integer locationId = intValue(equipment.get("location_id"));
                String taskName = String.valueOf(task.get("task_name"));
                openSpray(equipmentId, locationId, "定时喷淋任务：" + taskName);
                int duration = Math.max(1, intValue(task.get("duration")) == null ? 10 : intValue(task.get("duration")));
                scheduleClose(taskId, equipmentId, locationId, taskName, duration);
                advance(taskId, nextTime, task, now);
                executed++;
            } catch (Exception e) {
                log.warn("执行喷淋任务失败: {}", e.getMessage());
            }
        }
        return executed;
    }

    private Map<String, Object> sprayEquipment(Integer locationId) {
        if (locationId != null) {
            List<Map<String, Object>> rows = jdbc.queryForList("""
                    SELECT asset_id, location_id FROM equipment_assets
                    WHERE type_id = 137 AND location_id = ? ORDER BY asset_id ASC LIMIT 1
                    """, locationId);
            if (!rows.isEmpty()) {
                return rows.get(0);
            }
        }
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT asset_id, location_id FROM equipment_assets
                WHERE type_id = 137 ORDER BY asset_id ASC LIMIT 1
                """);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void openSpray(Integer equipmentId, Integer locationId, String reason) {
        jdbc.update("""
                INSERT INTO spray_system
                  (monitor_point_id, location_id, equipment_id, trigger_type, operation_type, operation_reason, operation_time)
                VALUES (NULL, ?, ?, 2, '1', ?, NOW())
                """, locationId, equipmentId, reason);
        jdbc.update("UPDATE equipment_assets SET open_status = '1', offline_date = NOW() WHERE asset_id = ?", equipmentId);
    }

    private void closeSpray(Integer equipmentId, Integer locationId, String taskName) {
        jdbc.update("""
                INSERT INTO spray_system
                  (monitor_point_id, location_id, equipment_id, trigger_type, operation_type, operation_reason, operation_time)
                VALUES (NULL, ?, ?, 2, '0', ?, NOW())
                """, locationId, equipmentId, "定时喷淋任务结束：" + taskName);
        jdbc.update("UPDATE equipment_assets SET open_status = '0' WHERE asset_id = ?", equipmentId);
    }

    private void scheduleClose(Integer taskId, Integer equipmentId, Integer locationId,
                               String taskName, int durationMinutes) {
        ScheduledFuture<?> previous = pendingClose.remove(taskId);
        if (previous != null) {
            previous.cancel(false);
        }
        ScheduledFuture<?> future = closeExecutor.schedule(() -> {
            try {
                closeSpray(equipmentId, locationId, taskName);
                log.info("喷淋任务 {} 已自动关闭", taskName);
            } catch (Exception e) {
                log.warn("自动关闭喷淋失败: {}", e.getMessage());
            } finally {
                pendingClose.remove(taskId);
            }
        }, durationMinutes, TimeUnit.MINUTES);
        pendingClose.put(taskId, future);
    }

    private void advance(Integer taskId, LocalDateTime nextTime, Map<String, Object> task, LocalDateTime now) {
        int cycle = Math.max(1, intValue(task.get("cycle")) == null ? 1 : intValue(task.get("cycle")));
        String unit = task.get("cycle_unit") == null ? "DAYS" : task.get("cycle_unit").toString();
        LocalDateTime next = addCycle(nextTime, cycle, unit);
        int guard = 0;
        while (!next.isAfter(now) && guard++ < 10000) {
            next = addCycle(next, cycle, unit);
        }
        jdbc.update("UPDATE spray_task SET next_time = ? WHERE id = ?", Timestamp.valueOf(next), taskId);
    }

    private LocalDateTime addCycle(LocalDateTime from, int cycle, String unit) {
        return switch (unit.toUpperCase()) {
            case "MINUTES" -> from.plusMinutes(cycle);
            case "HOURS" -> from.plusHours(cycle);
            case "WEEKS" -> from.plusWeeks(cycle);
            case "MONTHS" -> from.plusMonths(cycle);
            default -> from.plusDays(cycle);
        };
    }

    private Integer intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value != null) {
            try {
                return Integer.valueOf(value.toString());
            } catch (NumberFormatException ignore) {
                // ignore
            }
        }
        return null;
    }

    private LocalDateTime timeValue(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof LocalDateTime time) {
            return time;
        }
        return null;
    }

    @PreDestroy
    public void shutdown() {
        closeExecutor.shutdownNow();
    }
}
