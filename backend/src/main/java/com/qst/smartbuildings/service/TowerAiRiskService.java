package com.qst.smartbuildings.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 塔机 AI 风险预测：取最近 20 条塔吊实时数据调用 ai-service，
 * 危险预测 >=1 条生成报警，预警预测 >=3 条生成预警，同一设备 5 分钟内合并。
 * 对应《建筑安全3》塔机数据处理中的 AI 报警功能。
 */
@Service
public class TowerAiRiskService {

    private static final Logger log = LoggerFactory.getLogger(TowerAiRiskService.class);
    private static final int MERGE_SECONDS = 300;

    private final JdbcTemplate jdbc;
    private final AiService aiService;
    private final AlertService alertService;
    private final boolean enabled;
    private final int lookbackMinutes;
    private final ConcurrentHashMap<Integer, LocalDateTime> lastScanned = new ConcurrentHashMap<>();
    private final AtomicLong lastErrorLog = new AtomicLong(0);

    public TowerAiRiskService(JdbcTemplate jdbc, AiService aiService, AlertService alertService,
                              @Value("${app.ai.tower-enabled:true}") boolean enabled,
                              @Value("${app.ai.tower-lookback-minutes:5}") int lookbackMinutes) {
        this.jdbc = jdbc;
        this.aiService = aiService;
        this.alertService = alertService;
        this.enabled = enabled;
        this.lookbackMinutes = lookbackMinutes;
    }

    @Scheduled(fixedDelayString = "${app.ai.tower-check-interval-ms:30000}", initialDelay = 20000)
    public void scheduledCheck() {
        if (!enabled) {
            return;
        }
        try {
            check();
        } catch (Exception e) {
            logError(e);
        }
    }

    /** 立即巡检一次，返回触发告警的塔机数量 */
    public int check() {
        List<Integer> assetIds = jdbc.queryForList("""
                SELECT DISTINCT asset_id FROM tower_data
                WHERE monitor_time >= DATE_SUB(NOW(), INTERVAL ? MINUTE)
                """, Integer.class, lookbackMinutes);
        int alerted = 0;
        for (Integer assetId : assetIds) {
            try {
                if (checkAsset(assetId)) {
                    alerted++;
                }
            } catch (Exception e) {
                logError(e);
            }
        }
        return alerted;
    }

    @SuppressWarnings("unchecked")
    private boolean checkAsset(Integer assetId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT weight, amplitude, obliguity, wind_speed, moment, height, rotation, monitor_time
                FROM tower_data WHERE asset_id = ?
                ORDER BY monitor_time DESC, id DESC LIMIT 20
                """, assetId);
        if (rows.size() < 20) {
            return false;
        }
        Object timeValue = rows.get(0).get("monitor_time");
        if (!(timeValue instanceof Timestamp timestamp)) {
            return false;
        }
        LocalDateTime latestTime = timestamp.toLocalDateTime();
        LocalDateTime previous = lastScanned.get(assetId);
        if (previous != null && !latestTime.isAfter(previous)) {
            return false;
        }

        List<Map<String, Object>> craneData = new ArrayList<>();
        for (int i = rows.size() - 1; i >= 0; i--) {
            Map<String, Object> row = rows.get(i);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("weight", doubleValue(row.get("weight")));
            item.put("amplitude", doubleValue(row.get("amplitude")));
            item.put("obliguity", doubleValue(row.get("obliguity")));
            item.put("windSpeed", doubleValue(row.get("wind_speed")));
            item.put("moment", doubleValue(row.get("moment")));
            item.put("height", doubleValue(row.get("height")));
            item.put("rotation", doubleValue(row.get("rotation")));
            craneData.add(item);
        }

        Object result = aiService.craneSafety(Map.of("crane_data", craneData));
        if (!(result instanceof Map<?, ?> resultMap)) {
            return false;
        }
        Object requestInfo = resultMap.get("request_info");
        if (!(requestInfo instanceof Map<?, ?> info)) {
            lastScanned.put(assetId, latestTime);
            return false;
        }
        int danger = integerValue(info.get("danger_count"));
        int warning = integerValue(info.get("warning_count"));
        double moment = doubleValue(rows.get(0).get("moment"));

        if (danger > 0) {
            alertService.insertOrMergeEquipmentAlert(assetId, moment,
                    "AI塔吊风险预测：未来10条中危险 " + danger + " 条、预警 " + warning + " 条",
                    "1", "2", MERGE_SECONDS);
            lastScanned.put(assetId, latestTime);
            return true;
        }
        if (warning >= 3) {
            alertService.insertOrMergeEquipmentAlert(assetId, moment,
                    "AI塔吊风险预警：未来10条中危险 " + danger + " 条、预警 " + warning + " 条",
                    "0", "2", MERGE_SECONDS);
            lastScanned.put(assetId, latestTime);
            return true;
        }
        lastScanned.put(assetId, latestTime);
        return false;
    }

    private int integerValue(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private double doubleValue(Object value) {
        return value instanceof Number number ? number.doubleValue() : 0;
    }

    private void logError(Exception e) {
        long now = System.currentTimeMillis();
        long last = lastErrorLog.get();
        if (now - last > 60_000 && lastErrorLog.compareAndSet(last, now)) {
            log.warn("塔机 AI 风险巡检失败: {}", e.getMessage());
        }
    }
}
