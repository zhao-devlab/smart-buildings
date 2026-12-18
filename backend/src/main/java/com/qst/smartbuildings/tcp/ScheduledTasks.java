package com.qst.smartbuildings.tcp;

import com.qst.smartbuildings.service.AlertService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 定时任务：设备离线检测 + 演示用 AI 告警生成
 */
@Component
public class ScheduledTasks {

    private static final Logger log = LoggerFactory.getLogger(ScheduledTasks.class);
    private static final String[] AI_TYPES = {"未戴安全帽", "未穿安全衣", "工作现场抽烟", "工作现场明火", "夜间施工"};
    private static final String[] AI_IMAGES = {"helmet", "vest", "smoke", "fire", "night"};

    private final JdbcTemplate jdbc;
    private final AlertService alertService;
    private final boolean aiDemoEnabled;
    private final Random random = new Random();

    public ScheduledTasks(JdbcTemplate jdbc, AlertService alertService,
                          @Value("${app.demo.ai-alerts:false}") boolean aiDemoEnabled) {
        this.jdbc = jdbc;
        this.alertService = alertService;
        this.aiDemoEnabled = aiDemoEnabled;
    }

    /** 每 60 秒检测一次设备离线（超过 3 分钟未上报视为离线） */
    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void checkOffline() {
        try {
            List<Map<String, Object>> offline = jdbc.queryForList("""
                    SELECT asset_id FROM equipment_assets
                    WHERE type_id IN (145, 115, 147, 148, 116, 137)
                      AND offline_status = '1'
                      AND offline_date IS NOT NULL
                      AND offline_date < DATE_SUB(NOW(), INTERVAL 3 MINUTE)
                    """);
            for (Map<String, Object> row : offline) {
                Integer assetId = Integer.valueOf(row.get("asset_id").toString());
                jdbc.update("UPDATE equipment_assets SET offline_status = '0' WHERE asset_id = ?", assetId);
                alertService.insertOfflineRecord(assetId, 2);
                log.info("设备 {} 超时未上报，标记为离线", assetId);
            }
        } catch (Exception e) {
            log.warn("离线检测任务异常: {}", e.getMessage());
        }
    }

    /** 每 5 分钟生成一条演示 AI 告警 */
    @Scheduled(fixedDelay = 300_000, initialDelay = 60_000)
    public void generateAiAlert() {
        if (!aiDemoEnabled) {
            return;
        }
        try {
            List<Map<String, Object>> cameras = jdbc.queryForList("""
                    SELECT asset_id FROM device_camera WHERE is_enable = '1' ORDER BY RAND() LIMIT 1
                    """);
            if (cameras.isEmpty()) {
                return;
            }
            int index = random.nextInt(AI_TYPES.length);
            Integer assetId = Integer.valueOf(cameras.get(0).get("asset_id").toString());
            String content = "检测到异常目标，异常类型：" + AI_TYPES[index] + ",检测人数:" + (random.nextInt(3) + 1);
            alertService.insertAiAlert(assetId, AI_TYPES[index], content,
                    "/ai_image/" + AI_IMAGES[index] + ".png");
        } catch (Exception e) {
            log.warn("生成演示 AI 告警失败: {}", e.getMessage());
        }
    }
}
