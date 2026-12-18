"""生成近 7 天的演示数据（环境/塔吊/升降机/报警/喷淋），输出 db_recent.sql"""
import datetime
import math
import random

random.seed(2026)
lines = [
    "USE `db_build_safe`;", "SET NAMES utf8mb4;",
    # 保证脚本可重复执行
    "DELETE FROM `environment_value` WHERE `monitor_time` >= DATE_SUB(NOW(), INTERVAL 7 DAY);",
    "DELETE FROM `tower_data` WHERE `asset_id` = 373 AND `monitor_time` >= DATE_SUB(NOW(), INTERVAL 3 HOUR);",
    "DELETE FROM `tower_work` WHERE `asset_id` = 373 AND DATE(`start_time`) = CURDATE();",
    "DELETE FROM `elevator_data` WHERE `asset_id` = 360 AND `monitor_time` >= DATE_SUB(NOW(), INTERVAL 3 HOUR);",
    "DELETE FROM `elevator_work` WHERE `asset_id` = 360 AND DATE(`start_time`) = CURDATE();",
    "DELETE FROM `monitor_value` WHERE `monitor_time` >= DATE_SUB(NOW(), INTERVAL 1 DAY);",
    "DELETE FROM `monitor_point_alert` WHERE `create_time` >= DATE_SUB(NOW(), INTERVAL 1 DAY);",
    # 只清理演示抓拍图对应的 AI 告警，保留真实模型写入的 /ai_image/ai-*.png
    "DELETE FROM `ai_alert` WHERE `alert_time` >= DATE_SUB(NOW(), INTERVAL 1 DAY) "
    "AND `alert_img` IN ('/ai_image/helmet.png','/ai_image/vest.png','/ai_image/smoke.png','/ai_image/fire.png','/ai_image/night.png');",
    "DELETE FROM `spray_system` WHERE `operation_time` >= DATE_SUB(NOW(), INTERVAL 1 DAY);",
    "DELETE FROM `equipment_offline` WHERE `monitor_time` >= DATE_SUB(NOW(), INTERVAL 1 DAY);",
]
now = datetime.datetime.now().replace(minute=0, second=0, microsecond=0)

# ---------------- 环境数据：近 7 天每小时 ----------------
points = {
    "pm25": (15, 55), "pm10": (35, 110), "noise": (45, 78), "temp": (6, 30),
    "humi": (22, 60), "windSpeed": (0.2, 2.6), "airPres": (992, 1012),
    "tsp": (260, 430), "windDir": (0, 360),
}
vals = []
for i in range(168, 0, -1):
    t = now - datetime.timedelta(hours=i)
    h = t.hour
    if True:
        for code, (lo, hi) in points.items():
            if code == "temp":
                base = 18 + 10 * math.sin((h - 6) / 24 * 2 * math.pi)
                v = round(base + random.uniform(-2, 2), 1)
            elif code == "humi":
                base = 45 - 18 * math.sin((h - 6) / 24 * 2 * math.pi)
                v = round(max(15, min(90, base + random.uniform(-4, 4))), 1)
            elif code == "noise":
                v = round(random.uniform(63, 76) if 7 <= h <= 19 else random.uniform(42, 55), 1)
            elif code in ("pm25", "pm10"):
                spike = 1.6 if 9 <= h <= 11 else 1.0
                v = round(random.uniform(lo, hi) * spike * (1 + 0.25 * math.sin(h / 24 * 2 * math.pi)), 1)
            elif code == "windDir":
                v = random.randint(0, 359)
            else:
                v = round(random.uniform(lo, hi), 1)
            vals.append((code, 366, v, t.strftime("%Y-%m-%d %H:%M:%S")))
for i in range(0, len(vals), 200):
    chunk = vals[i:i + 200]
    rows = ",".join("('%s',%d,%s,'%s','real_time')" % (c, a, v, t) for c, a, v, t in chunk)
    lines.append("INSERT INTO `environment_value` (`monitor_point_code`,`asset_id`,`value`,`monitor_time`,`date_type`) VALUES " + rows + ";")

# ---------------- 塔吊实时数据 ----------------
rows = []
for i in range(60, 0, -1):
    t = (now - datetime.timedelta(minutes=i * 2)).strftime("%Y-%m-%d %H:%M:%S")
    w = round(random.uniform(8, 16), 2)
    m = round(w * 50 + random.uniform(20, 80), 2)
    rows.append("(373,'%s',%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%d)" % (
        t, w, random.uniform(35, 55), random.uniform(0, 0.8), random.uniform(2, 9),
        m, random.uniform(45, 70), random.randint(0, 360)))
lines.append("INSERT INTO `tower_data` (`asset_id`,`monitor_time`,`weight`,`amplitude`,`obliguity`,`wind_speed`,`moment`,`height`,`rotation`) VALUES " + ",".join(rows) + ";")

# ---------------- 塔吊作业记录 ----------------
rows = []
for i in range(6):
    st = datetime.datetime.now() - datetime.timedelta(hours=6 - i)
    et = st + datetime.timedelta(minutes=random.randint(25, 50))
    rows.append("(373,'%s','%s',%.2f,'自动记录',NOW(),%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f)" % (
        st.strftime("%Y-%m-%d %H:%M:%S"), et.strftime("%Y-%m-%d %H:%M:%S"), random.uniform(8, 15),
        random.uniform(45, 55), random.uniform(300, 360), random.uniform(40, 55), random.uniform(60, 75),
        random.uniform(0, 30), random.uniform(30, 40), random.uniform(9, 14), random.uniform(2, 6),
        random.uniform(45, 60), random.uniform(15, 20), random.uniform(40, 50), random.uniform(20, 30),
        random.uniform(25, 35)))
lines.append("INSERT INTO `tower_work` (`asset_id`,`start_time`,`end_time`,`weight`,`remarks`,`create_time`,`max_radius`,`start_angle`,`max_percent`,`max_height`,`end_angle`,`min_radius`,`max_load`,`max_wind_speed`,`min_height`,`lifting_point_radius`,`lifting_point_height`,`lifting_point_radius_unload`,`lifting_point_height_unload`) VALUES " + ",".join(rows) + ";")

# ---------------- 升降机实时数据 ----------------
rows = []
for i in range(60, 0, -1):
    t = (now - datetime.timedelta(minutes=i * 2)).strftime("%Y-%m-%d %H:%M:%S")
    rows.append("(360,'%s','0','0',%.2f,%.2f,%d,%.2f,%d,%.2f,%.2f,%.2f,'2','0',%d,%.2f)" % (
        t, random.uniform(-1, 1), random.uniform(-1, 1), random.randint(40, 65),
        random.uniform(10, 28), random.randint(800, 980), random.uniform(20, 40),
        random.uniform(5, 15), random.uniform(50, 60), random.randint(5, 12), random.uniform(2, 4)))
lines.append("INSERT INTO `elevator_data` (`asset_id`,`monitor_time`,`before_lock`,`after_lock`,`x_angle`,`y_angle`,`height`,`speed`,`weight`,`weight_percent`,`start_height`,`end_height`,`lifting_direction`,`warning_state`,`number_of_people`,`wind`) VALUES " + ",".join(rows) + ";")

# ---------------- 升降机作业记录 ----------------
rows = []
for i in range(5):
    st = datetime.datetime.now() - datetime.timedelta(hours=5 - i)
    et = st + datetime.timedelta(minutes=random.randint(10, 30))
    rows.append("(360,'%s','%s',%.2f,'正常作业',NOW(),%d,2,12,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,'up')" % (
        st.strftime("%Y-%m-%d %H:%M:%S"), et.strftime("%Y-%m-%d %H:%M:%S"), random.uniform(800, 960),
        random.randint(5, 12), random.uniform(2, 4), random.uniform(1, 2), random.uniform(-1, 1),
        random.uniform(5, 15), random.uniform(50, 60), random.uniform(45, 55), random.uniform(40, 50)))
lines.append("INSERT INTO `elevator_work` (`asset_id`,`start_time`,`end_time`,`weight`,`remarks`,`create_time`,`number_of_people`,`start_floor`,`end_floor`,`wind`,`speed`,`angle`,`angle_y`,`start_height`,`end_height`,`height`,`direction`) VALUES " + ",".join(rows) + ";")

# ---------------- 监测值 ----------------
point_ids = [2851, 2852, 2853, 2854, 2855, 2856, 2857, 2858, 2859, 2860, 2861]
equip = {2851: 361, 2852: 361, 2853: 361, 2854: 362, 2855: 362, 2856: 362, 2857: 362, 2858: 362,
         2859: 331, 2860: 331, 2861: 331}
rows = []
for pid in point_ids:
    for i in range(20):
        t = (now - datetime.timedelta(minutes=i * 5)).strftime("%Y-%m-%d %H:%M:%S")
        v = round(random.uniform(0.1, 2.0), 2) if pid in (2852, 2853, 2856, 2857) else round(random.uniform(10, 80), 2)
        rows.append("(%d,%d,'%s','%s')" % (pid, equip[pid], v, t))
lines.append("INSERT INTO `monitor_value` (`monitor_point_id`,`equipment_id`,`monitor_data`,`monitor_time`) VALUES " + ",".join(rows) + ";")

# ---------------- 监测报警 ----------------
alerts = [
    (2851, 361, "69.2", "监测点【设备电量】监测值 69.2w/h 低于预警下限 20w/h", "0", "1"),
    (2852, 361, "1.36", "监测点【x倾角】监测值 1.36° 超过预警上限 1°", "0", "1"),
    (2854, 362, "206.4", "监测点【应变拉力】监测值 206.4kN 超过预警上限 200kN", "0", "1"),
    (2855, 362, "12.8", "监测点【沉降值】监测值 12.8cm 超过预警上限 12cm", "0", "1"),
    (2859, 331, "7.62", "监测点【吊重】监测值 7.62kg 超过预警上限 6kg", "0", "2"),
    (2860, 331, "13.5", "监测点【风速】监测值 13.5m/s 超过预警上限 12m/s", "0", "2"),
    (1001, 366, "82.4", "环境监测点【PM2.5】监测值 82.4μg/m 超过预警上限 75", "0", "4"),
    (1003, 366, "73.2", "环境监测点【噪音】监测值 73.2dB 超过预警上限 70", "0", "4"),
    (1008, 366, "435", "环境监测点【TSP】监测值 435μg/m³ 超过预警上限 400", "0", "4"),
    (1001, 366, "128", "环境监测点【PM2.5】监测值 128μg/m 超过报警上限 115", "1", "4"),
]
rows = []
for i, (pid, eid, val, content, atype, cat) in enumerate(alerts):
    t = (datetime.datetime.now() - datetime.timedelta(minutes=25 + i * 17)).strftime("%Y-%m-%d %H:%M:%S")
    rows.append("(%d,%d,'%s','%s',NULL,NULL,'%s','0',NULL,NULL,NULL,'%s','%s')" % (
        pid, eid, t, val, content, atype, cat))
lines.append("INSERT INTO `monitor_point_alert` (`monitor_point_id`,`equipment_id`,`create_time`,`monitor_data`,`recovery_data`,`recovery_time`,`content`,`handle_state`,`handle_time`,`handle_by`,`handle_measures`,`alert_type`,`monitor_alert_type`) VALUES " + ",".join(rows) + ";")

# ---------------- AI 告警 ----------------
ai = [(339, "工作现场抽烟", "smoke"), (369, "未戴安全帽", "helmet"), (370, "未穿安全衣", "vest"),
      (371, "工作现场明火", "fire"), (339, "夜间施工", "night"), (369, "工作现场抽烟", "smoke"),
      (370, "未戴安全帽", "helmet"), (371, "未穿安全衣", "vest")]
rows = []
for i, (eid, atype, img) in enumerate(ai):
    t = (datetime.datetime.now() - datetime.timedelta(minutes=12 + i * 23)).strftime("%Y-%m-%d %H:%M:%S")
    rows.append("('%s','%s','检测到异常目标，异常类型：%s,检测人数:%d','/ai_image/%s.png',NULL,NULL,NULL,NOW(),NOW(),'1',%d)" % (
        t, atype, atype, random.randint(0, 2), img, eid))
lines.append("INSERT INTO `ai_alert` (`alert_time`,`alert_type`,`alert_content`,`alert_img`,`handle_by`,`handle_content`,`handle_time`,`create_time`,`update_time`,`alert_status`,`equipment_id`) VALUES " + ",".join(rows) + ";")

# ---------------- 喷淋记录 ----------------
rows = []
for i in range(8):
    t = (datetime.datetime.now() - datetime.timedelta(minutes=18 + i * 37)).strftime("%Y-%m-%d %H:%M:%S")
    op = "1" if i % 2 == 0 else "0"
    reason = "PM2.5 超阈值自动开启喷淋" if op == "1" else "PM2.5 恢复正常自动关闭喷淋"
    rows.append("(NULL,25,368,1,'%s','%s','%s')" % (op, reason, t))
lines.append("INSERT INTO `spray_system` (`monitor_point_id`,`location_id`,`equipment_id`,`trigger_type`,`operation_type`,`operation_reason`,`operation_time`) VALUES " + ",".join(rows) + ";")

# ---------------- 上下线记录 ----------------
rows = []
for i, eid in enumerate([375, 376, 377, 369, 371, 331, 360, 361]):
    t = (datetime.datetime.now() - datetime.timedelta(minutes=15 + i * 21)).strftime("%Y-%m-%d %H:%M:%S")
    rows.append("(%d,2,'%s')" % (eid, t))
lines.append("INSERT INTO `equipment_offline` (`equipment_id`,`status`,`monitor_time`) VALUES " + ",".join(rows) + ";")

# 演示环境：设备置为在线
lines.append("UPDATE `equipment_assets` SET `offline_status` = '1', `offline_date` = NOW() "
             "WHERE `type_id` IN (145, 115, 147, 148, 116, 137);")

with open("db_recent.sql", "w", encoding="utf-8") as f:
    f.write("\n".join(lines))
print("generated bytes:", len("\n".join(lines)))
