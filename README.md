# 建筑安全智能监控平台

基于 Vue 3 + Spring Boot + MySQL 的建筑工地安全智能监控平台，覆盖设备管理、监测配置、施工环境、施工设备、施工场地（视频监控 / AI 风险识别）以及 TCP 设备数据接入与设备模拟器。

> **公开仓库说明**
>
> 本仓库为**源码版**，不包含真实业务数据、演示/训练数据、现场视频、数据库转储、参考 PDF 和本机密码。
>
> - 数据库仅提供 `schema.sql`（22 张表结构与索引，**不含任何 INSERT 数据**）。
> - `db_build_safe.sql`、`db_recent.sql`、`frontend/ConsSafetySystem/public/videos/*.mp4`、`docs/reference/` 等演示资源未包含。
> - 首次运行需要自行建库、导入表结构并创建管理员账号，见「四、快速开始」。
> - `scripts/` 中的部分脚本来自原 Windows 演示机，含本机路径，使用前请按环境变量调整；在非原环境建议按本文手动启动。

## 一、技术栈

| 模块 | 技术 |
| --- | --- |
| 前端 | Vue 3、Vite 7、Vue Router 4、Vuex 4、Element Plus、Tailwind CSS、ECharts、axios |
| 服务端 | Java 21、Spring Boot 3.5、MyBatis-Plus 3.5、MySQL 8.0、Redis（可选）、springdoc-openapi |
| 设备接入 | 原生 TCP（4 字节大端长度 + UTF-8 JSON），端口 8888 |
| 设备模拟器 | Node.js + Express + Socket.IO + net，HTTP 3000 / TCP 客户端 |
| AI 服务 | Python 3.10 + Flask + TensorFlow 2.10 / Ultralytics（可选） |
| 数据库 | MySQL 8.0，库名 `db_build_safe`，22 张表 |

## 二、目录结构

```text
smart-buildings/
├── schema.sql                    # 数据库表结构（22 张表，无演示数据）
├── scripts/                      # Windows 辅助脚本（部分依赖原开发机路径）
├── backend/                      # Spring Boot 服务端（Maven 工程）
│   ├── pom.xml
│   ├── ai_image/                 # AI 告警抓拍图保存目录
│   └── src/main/java/com/qst/smartbuildings/
│       ├── auth/                 # Token 服务、登录拦截器
│       ├── common/               # 常量、枚举、放行接口
│       ├── config/               # MyBatis-Plus、Redis、CORS、静态资源、异常处理
│       ├── controller/           # REST 接口
│       ├── entity/               # 实体类
│       ├── mapper/               # MyBatis-Plus Mapper
│       ├── service/              # 业务逻辑
│       ├── tcp/                  # TCP 服务端、报文解析入库、定时任务
│       └── util/                 # 缓存、数据库、参数工具
├── frontend/ConsSafetySystem/    # Vue 3 前端
│   ├── src/
│   │   ├── api/                  # 按模块拆分的接口
│   │   ├── components/           # Chart / TreePanel / PageHeader / AlarmBell / Structure3D
│   │   ├── layout/               # 顶部导航 + 面包屑布局
│   │   ├── router/               # 页面路由
│   │   ├── store/                # token / 用户信息
│   │   ├── utils/                # axios 封装、格式化
│   │   └── views/                # 页面
│   └── public/                   # 静态资源（演示视频需自行放入）
├── ai-service/                   # Flask AI 推理服务（端口 5000）
├── deploy/                       # nginx-rtmp 配置模板
└── tcpClient/tcpClient/          # 设备模拟器（自动演示模式）
```

> `node_modules/`、`backend/target/`、`frontend/dist/`、日志和本机配置不会提交。首次运行请执行 `npm install`（或 `npm ci`）、`mvn package`、`npm run build`。

## 三、已实现功能

### 1. 登录与权限
- 账号密码登录，BCrypt 校验，登录令牌 `Admin-Token` 存放于内存缓存（默认）或 Redis。
- 未登录访问接口返回 `code=302`，前端自动跳转登录页。
- 仓库不预置账号；按「四、快速开始」创建管理员后登录。

### 2. 设备管理
- 设备类型树：新增 / 修改 / 删除、上下级、排序。
- 设备位置树：新增 / 修改 / 删除。
- 设备台账：分页、按类型/位置/关键字/在线状态筛选、新增、编辑、删除、启停、对接配置。

### 3. 监测配置
- 设备监测点：分页、筛选、新增、修改、删除，配置预警/报警上下限。
- 环境监测点：修改 PM2.5、PM10、噪音、温度、湿度、风速、气压、TSP 阈值。

### 4. 施工环境
- 环境实时监测大屏：24 小时空气质量、噪音、温湿度/风速/风向/气压、空气质量仪表盘、历史等级分布、近 7 天温度与空气质量、喷淋记录。
- 环境历史数据：按监测点/日期查询，趋势图跟随日期范围 + 分页明细。
- 喷淋任务：增删改查、列表内启停、周期单位、下次执行时间。
- 自动喷淋记录：按操作类型/时间筛选，支持手动开启/关闭，并显示喷淋设备当前状态与最近操作。
- 环境监测报警：分页、筛选、批量处理、超时标识、只读处理详情。

### 5. 施工设备
- 机械设备总览：施工现场底图 + PC 坐标点位、按类型统计、设备列表和“进入监测”下钻。
- 塔机监测分析：今日吊次/吊重/工作时长/功效、回转角度、实时工作数据、力矩/吊重曲线、报警趋势、最近作业/报警、AI 自动预测。
- 升降机监测分析：重量/高度/速度/倾斜度/人数、方向/门锁/运行状态、速度/载重/高度曲线、最近报警。
- 高支模监测分析：实时监测点、沉降/压力/电量/倾角、可旋转 Three.js 3D 架体（立柱/横梁/模板、状态着色、监测点标签）、报警趋势和报警类型占比。
- 深基坑监测分析：应变拉力、沉降值、倾角、地下水位、可旋转 Three.js 3D 基坑（围护墙/多层支撑、状态着色、监测点标签）、报警分析。
- 3D 场景支持旋转/缩放/平移、重置视角、自动旋转和全屏；结构尺寸按设备类型使用默认参数，后续可在数据库补充精确尺寸配置。
- 设备上下线记录、监测报警记录（含处理流程）。

### 6. 施工场地
- 现场监控：摄像头列表、在线状态、单/四/九画面、全屏、HLS/HTTP-FLV 播放、刷新恢复、AI 检测框。
- 风险识别设置：摄像头 AI 识别类别（未戴安全帽、未穿安全衣、抽烟、明火、夜间施工）配置。
- AI 风险识别与处理：按设备/类型/状态/时间筛选，抓拍详情、处理流程。

### 7. TCP 设备接入
- 服务端监听 `8888`，报文格式：**4 字节大端长度 + UTF-8 JSON**。
- 支持设备类型：塔吊作业/实时、升降机作业/实时、高支模、深基坑、环境监测、喷淋。
- 自动入库：`device_data`、`tower_data`、`tower_work`、`elevator_data`、`elevator_work`、`environment_value`、`monitor_value`、`spray_system` 等。
- 阈值判断：超出预警/报警阈值自动写入 `monitor_point_alert`，同监测点 300 秒内自动合并。
- 喷淋联动：PM2.5 > 75μg/m³ 自动开启，< 35μg/m³ 自动关闭。
- 在线状态：上报即置在线并记录上线；3 分钟未上报自动置离线并记录。

### 8. AI 与视频接入（可选）

- **现场监控**：`/camera/list` 返回 `streamUrl`（优先 `device_camera.wvp_open_url`，支持完整 URL 或推流码如 `live01`；为空时按设备编号拼接 HLS 地址），前端用 `hls.js` 播放；未推流或设备离线时可播放 `public/videos/` 下的本地兜底视频（例如 `monitor-demo.mp4`，需自行准备）。
- **视频模拟**：`施工场地 → 视频模拟` 页面为每台摄像头配置视频源、推流码、启用/自动启动；后端用 FFmpeg 把本地文件或 RTSP/RTMP/HTTP 流推送到 nginx-rtmp，支持单台/批量启动停止、异常自动重试和运行日志。配置存 `video_simulation` 表。
- **视频 AI 自动巡检**：后端每 5 秒从在线摄像头 HLS 流抽帧调用 `ai-service` 的 `/detect`；没有在线流时尝试采样本地兜底视频。检测框由前端轮询显示，风险告警自动写入 `ai_alert`，同设备同类型 60 秒内合并为一条，全程无需手动点击。
- **塔机/升降机额定值报警**：塔机力矩超过额定 90%/110%、风速超过 10.8/17.2m/s；升降机载重/速度超过额定 90%/110%、倾角超过 5°/8°，自动生成预警/报警并合并。
- **塔机 AI 自动预测**：每 30 秒取最近 20 条塔吊实时数据调用 `/crane_safety`，危险预测≥1 条生成报警，预警预测≥3 条生成预警。
- **环境周期数据**：`environment_value.date_type` 统一为 `real_time/hour_time/day_time`，每小时/每天自动聚合平均值、最大值、最小值，环境数据保留 30 天。
- **喷淋定时任务**：每分钟检查到期的 `spray_task`，自动开启喷淋，按 `duration` 分钟自动关闭，并推进 `next_time`。
- **报警中心**：顶部铃铛每 20 秒汇总未处理报警，数量增加时提示音 + 弹窗通知，可按监测报警/预警/AI 风险查看并跳转。
- **值班处理**：监测与 AI 报警默认只看未处理，超过 30 分钟标记“超时”；支持勾选批量处理，快捷填写“现场整改 / 通知班组 / 误报”。
- **现场监控操作**：支持单画面、四画面、九画面切换，单路抓拍下载、静音、在线路数统计。
- **推流码配置**：`风险识别设置` 页可直接编辑推流码/播放地址并保存到 `wvp_open_url`，无需再改数据库。
- **塔机监测分析**：新增“AI 安全预测”卡片，取最近 20 条实时数据调用 `ai-service` 的 `/crane_safety`，显示安全/预警/危险结论与置信度。
- 演示用模拟 AI 告警默认关闭（`app.demo.ai-alerts=false`），避免污染真实识别结果；上传照片识别入口已移除，统一走视频实时识别。

## 四、快速开始

### 1. 环境要求

- JDK 21、Maven 3.9+
- Node.js 20+（前端与设备模拟器）
- MySQL 8.0（表结构使用 `utf8mb4_0900_ai_ci` 排序规则）
- 可选：Python 3.10（AI 服务）、FFmpeg、nginx-rtmp、Redis

### 2. 创建数据库并导入表结构

```bash
mysql -h127.0.0.1 -P3380 -uroot -p \
  -e "CREATE DATABASE IF NOT EXISTS db_build_safe DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"

mysql -h127.0.0.1 -P3380 -uroot -p db_build_safe < schema.sql
```

如果 MySQL 使用默认 `3306` 端口，把命令中的 `-P3380` 改成 `-P3306`。`schema.sql` 只含表结构，不含演示数据。

### 3. 创建管理员账号

登录前需要在 `admin_user` 表中插入一个管理员。下面示例用户名为 `admin`，密码为 `123456`（BCrypt 哈希），请登录后尽快修改密码：

```sql
USE db_build_safe;

INSERT INTO admin_user
  (username, password, realname, mobile, status, tenant_id, create_time)
VALUES
  ('admin',
   '$2a$10$93atLZkiNESvn./kxEIbheb.hGsMS0N.t6/yM.hodSXa7bxB.lIrO',
   '管理员', '13800000000', 1, 1, NOW());
```

> `status=0` 表示禁用，`tenant_id` 为必填。生产环境请替换密码哈希、手机号，并通过平台或数据库修改默认密码。

### 4. 配置数据库连接

后端通过环境变量读取数据库配置，默认值如下：

| 变量 | 默认值 |
| --- | --- |
| `DB_HOST` | `127.0.0.1` |
| `DB_PORT` | `3380` |
| `DB_NAME` | `db_build_safe` |
| `DB_USERNAME` | `legacyapp` |
| `DB_PASSWORD` | 无默认值，必须设置 |

启动前至少设置 `DB_PASSWORD`，否则 `application.yml` 会尝试读取本机 `local.mysql.password`，在标准环境不存在时会导致启动失败。

```bat
:: Windows
set DB_HOST=127.0.0.1
set DB_PORT=3380
set DB_NAME=db_build_safe
set DB_USERNAME=legacyapp
set DB_PASSWORD=your_password
```

```bash
# Linux / macOS
export DB_HOST=127.0.0.1
export DB_PORT=3380
export DB_NAME=db_build_safe
export DB_USERNAME=legacyapp
export DB_PASSWORD=your_password
```

如果数据库用户不是 `legacyapp`，一并修改 `DB_USERNAME`；也可以直接编辑 `backend/src/main/resources/application.yml`。

### 5. 启动服务端

```bash
cd backend
mvn -DskipTests spring-boot:run
```

或：

```bash
mvn -DskipTests package
java -jar target/smartbuildings-1.0.0.jar
```

- REST API：http://127.0.0.1:8080
- Swagger：http://127.0.0.1:8080/swagger-ui.html
- TCP 接入：`0.0.0.0:8888`

### 6. 启动前端

`frontend/ConsSafetySystem/.env*` 被 `.gitignore` 排除，需要自行创建 `.env.development`：

```ini
VITE_APP_Address=127.0.0.1:8080
```

```bash
cd frontend/ConsSafetySystem
npm install        # 首次
npm run dev
```

访问 http://127.0.0.1:5173 ，使用创建好的管理员账号登录。

生产构建：

```bash
npm run build
```

### 7. 启动设备模拟器

```bash
cd tcpClient/tcpClient
npm install        # 首次
npm start
```

访问 http://127.0.0.1:3000 ，点击设备按钮即可向后端 `8888` 端口发送数据：

| 按钮 | 设备 | 说明 |
| --- | --- | --- |
| 1 | 塔吊作业 | 单次发送作业记录 |
| 2 | 塔吊实时 | 每 3 秒周期发送 |
| 3 | 升降机作业 | 单次发送 |
| 4 | 升降机实时 | 每 3 秒周期发送 |
| 5 | 高支模 | 单次发送 |
| 6 | 深基坑 | 单次发送 |
| 7 | 环境监测 | 单次发送 |
| 8 | 喷淋设备 | 连接 / 断开，上报启停 |

### 8. 关于 `scripts/` 目录

- `start-all.bat`、`start-mysql80.ps1`、`start-media.bat`、`start-demo-stream.bat`、`start-ai.bat`、`setup-ai-env.bat` 等脚本按原 Windows 演示机编写，默认包含 `D:\Dev\...` 路径，不一定适用于你的机器。
- 可通过环境变量覆盖常用路径：`FFMPEG_PATH`、`MEDIA_HOME`、`AI_PYTHON`、`MODELSCOPE_CACHE`，或直接使用上面的手动命令。
- `init-db.bat`、`refresh-demo-data.bat` 依赖 `db_build_safe.sql` / `db_recent.sql` 和本机密码文件，公开仓库未提供这些文件，不能直接运行。

### 9. 演示数据说明

公开仓库不含演示数据。可启动 TCP 模拟器产生实时设备数据；`scripts/generate_recent_data.py` 是原演示库配套脚本，依赖既有设备与监测点记录，空库导入 `schema.sql` 后不能直接生成可用数据。

## 五、端口与账号

| 服务 | 默认端口 |
| --- | --- |
| 前端 Vite | 5173 |
| 后端 REST | 8080 |
| 设备 TCP | 8888 |
| 模拟器 Web | 3000 |
| MySQL | 3380（可通过 `DB_PORT` 修改） |

登录账号：按「四、快速开始」创建，示例为 `admin / 123456`。

## 六、配置说明

`backend/src/main/resources/application.yml`：

```yaml
spring:
  servlet:
    multipart:
      max-file-size: 20MB      # AI 图片上传限制
      max-request-size: 25MB
  datasource:
    url: jdbc:mysql://${DB_HOST:127.0.0.1}:${DB_PORT:3380}/${DB_NAME:db_build_safe}?...
    username: ${DB_USERNAME:legacyapp}
    password: ${DB_PASSWORD}   # 启动前必须设置

app:
  cache:
    type: memory      # memory：内存缓存（默认，无需 Redis）；redis：使用 Redis
  tcp:
    enabled: true
    port: 8888
  demo:
    ai-alerts: false       # 已接入真实 AI，默认关闭模拟告警
    login-backdoor: false  # 演示可临时开启；生产必须关闭
  cors:
    allowed-origins: ${CORS_ALLOWED_ORIGINS:http://127.0.0.1:5173,http://localhost:5173}
  ai:
    base-url: ${AI_BASE_URL:http://127.0.0.1:5000}
    timeout-ms: 120000
    tower-enabled: true
    tower-check-interval-ms: 30000
    tower-lookback-minutes: 5
  media:
    hls-base-url: ${MEDIA_HLS_BASE_URL:http://127.0.0.1:8068/hls}
  video:
    ai-enabled: true          # 后端自动视频巡检
    ai-interval-ms: 5000      # 每 5 秒采样一次
    max-cameras: 2
    demo-file: ../frontend/ConsSafetySystem/public/videos/monitor-demo.mp4
    demo-asset-code: CM-001
    ffmpeg-path: ${FFMPEG_PATH:ffmpeg}   # 建议显式设置 FFMPEG_PATH 指向本机 ffmpeg
  alarm:
    tower:
      moment-unit-factor: 1.0   # 额定力矩与实时力矩单位不一致时用于校准
      wind-warn: 10.8
      wind-alarm: 17.2
    elevator:
      weight-unit-factor: 1.0
      speed-unit-factor: 1.0
      angle-warn: 5
      angle-alarm: 8
      fallback-rated-weight: 1000
      fallback-rated-speed: 30
    max-plausible-ratio: 3.0    # 实际值超过额定值该倍数时判定量纲异常，跳过并记录日志
  environment:
    aggregation-enabled: true
    hourly-cron: 0 5 * * * ?
    daily-cron: 0 10 0 * * ?
  spray:
    scheduler-enabled: true
    check-interval-ms: 60000
    max-delay-minutes: 120
  retention:
    enabled: true             # 每天凌晨清理过期数据
    cron: 0 30 2 * * ?
    device-data-days: 30      # 原始报文
    environment-days: 30      # 环境时序
    monitor-value-days: 180   # 监测点时序
    tower-days: 180
    elevator-days: 180
    ai-alert-days: 365

management:
  endpoints:
    web:
      exposure:
        include: health,info
  health:
    redis:
      enabled: false          # Redis 可选，不作为健康依赖

logging:
  file:
    name: logs/smartbuildings.log
  logback:
    rollingpolicy:
      max-file-size: 20MB
      max-history: 7
```

`demo-file` 指向本地兜底视频，仓库未提供该文件；使用视频巡检前请放入自己的视频，或把 `app.video.ai-enabled` 设为 `false`。

切换 Redis：

```yaml
app:
  cache:
    type: redis
spring:
  data:
    redis:
      host: 127.0.0.1
      port: 6379
```

前端后端地址：`frontend/ConsSafetySystem/.env.development` 的 `VITE_APP_Address`。

## 七、主要接口

| 模块 | 接口 |
| --- | --- |
| 登录 | `POST /login`、`POST /logout` |
| 设备类型 | `/equipmentType/queryTreeList`、`/save`、`/delete` |
| 设备位置 | `/equipmentLocation/queryTreeList`、`/save`、`/delete` |
| 设备台账 | `/equipmentAssets/list`、`/get/{id}`、`/save`、`/delete` |
| 设备监测点 | `/equipmentMonitorPoint/list`、`/saveOrUpdate`、`/delete` |
| 环境监测点 | `/environmentMonitorPoint/list`、`/update` |
| 环境数据 | `/environmentValue/getEnvironmentInfo`、`/list`、`/dailySeries` |
| 喷淋 | `/spraySystem/list`、`/taskList`、`/update`、`/delete`、`/control` |
| 塔机 | `/tower/selectAllTower`、`/getData/{id}`、`/getTowerAlarmInfo/{id}`、`/getTowerWorkInfo/{id}` |
| 升降机 | `/elevator/selectAllElevator`、`/getData/{id}`、`/getElevatorAlarmInfo/{id}` |
| 高支模/深基坑 | `/hfAndDfp/hfList`、`/dfpList`、`/monitor/{id}`、`/alarm/{id}` |
| 报警 | `/monitorPointAlert/selectPage`、`/update` |
| 上下线 | `/equipmentOffline/selectPage` |
| 摄像头 | `/camera/list`（含 `streamUrl`）、`/camera/update` |
| AI 告警 | `/aiAlert/selectPage`、`/aiAlert/update` |
| AI 推理 | `/ai/health`、`/ai/detect`、`/ai/craneSafety` |
| 报警中心 | `/monitorPointAlert/summary`、`/monitorPointAlert/batchUpdate`、`/aiAlert/batchUpdate` |
| 视频巡检 | `/camera/aiResults`、`/camera/refreshStatus` |
| 塔机 AI 巡检 | `/tower/aiCheck`（手动触发，自动任务每 30 秒执行） |
| 环境聚合 | `/environmentValue/aggregate`（手动补算最近小时/天） |
| 喷淋任务执行 | `/spraySystem/runDue`（手动触发到期任务） |
| 大屏 | `/dashboard/getDashboardData`、`/buildView/overview` |

## 八、常见问题

1. **后端启动报数据库连接失败**：确认 MySQL 已启动、端口正确、`db_build_safe` 已创建，并且设置了 `DB_PASSWORD`。
2. **登录提示用户不存在**：`schema.sql` 不含数据，请先按「四、快速开始」创建管理员账号。
3. **没有 Redis 能不能跑**：可以，默认 `app.cache.type=memory`，无需安装 Redis。
4. **中文日志乱码**：已配置 `logging.charset.console=UTF-8`，如仍乱码请在终端执行 `chcp 65001`。
5. **页面图表为空**：公开仓库不含演示数据；请启动设备模拟器产生实时数据，或自行导入业务数据。
6. **设备显示离线**：设备超过 3 分钟未上报会自动离线；在模拟器重新点击对应设备即可恢复在线。
7. **视频巡检不可用**：仓库未包含示例视频；请把自己的视频放入 `frontend/ConsSafetySystem/public/videos/`，或配置真实的 RTSP/RTMP/HLS 流。
8. **端口冲突**：后端端口可用 `SERVER_PORT` 修改；前端、模拟器、TCP 端口分别在启动命令或 `application.yml` 中调整。

## 九、AI 服务与媒体工具（可选）

> 以下组件不影响平台主流程，仅在需要 AI 识别、塔吊安全预测或实时视频演示时使用。

### 1. AI 推理服务（ai-service）

- 代码：`ai-service/`（Flask，端口 `5000`）
- 建议使用 Python **3.10**（TensorFlow 2.10 不支持 3.13，scikit-learn 1.6 不支持 3.8）

```bash
cd ai-service
python -m venv .venv
.venv\Scripts\activate          # Windows
# source .venv/bin/activate     # Linux / macOS
pip install -r requirements.txt
python main.py
```

也可以用 `scripts/start-ai.bat` 启动，但需通过 `AI_PYTHON` 指定解释器路径（脚本默认使用原演示机路径）。

环境说明：

- `mmcv-full` 建议使用 **1.7.2** 的 Windows CPU 轮子（`requirements.txt` 中的 1.7.1 没有 Windows 轮子）。
- `setuptools` 建议固定 **80.10.2**（torch 2.0.1 仍依赖 `pkg_resources`）。
- ModelScope 模型缓存可通过 `MODELSCOPE_CACHE` 指定；不设置时使用默认缓存目录。
- 生产运行使用 **waitress**，默认仅监听 `127.0.0.1:5000`；需要局域网访问时设置 `AI_HOST=0.0.0.0`。

Flask 原生接口：

- `GET /health`：服务与模型状态
- `POST /detect`：图片危险源识别（`type=1` 安全帽、`2` 安全衣、`3` 吸烟、`6` 明火）
- `POST /crane_safety`：20 条塔吊实时数据 → 预测后 10 条安全状态

平台代理接口（前端统一使用）：

- `POST /ai/health`、`POST /ai/detect`、`POST /ai/craneSafety`
- `/ai/detect` 可额外传 `equipmentId`：检测到违规时保存抓拍图到 `backend/ai_image`，并写入 `ai_alert`
- 现场监控页的视频 AI 识别会把视频帧作为 `file`、摄像头 `assetId` 作为 `equipmentId` 调用该接口

页面入口：

- 现场监控页：有推流时播放 HLS；无推流时播放本地兜底视频；后端自动巡检，前端轮询 `/camera/aiResults` 自动叠加检测框，无需任何点击
- 塔机监测分析页：右侧“AI 安全预测”卡片
- AI 风险识别与处理页：查看视频识别产生的告警（不提供上传照片入口）

识别类别映射：风险识别设置中 `1` 安全帽、`2` 安全衣、`3` 抽烟、`5` 明火（映射为 AI 的 `6`）；`4` 夜间施工暂无对应模型。

> 仓库不包含演示视频（如 `risk-no-helmet.mp4`、`risk-no-vest.mp4`、`risk-fire.mp4`、`risk-smoking.mp4` 和 `monitor-demo.mp4`）。需要视频演示时，请自备素材放入 `frontend/ConsSafetySystem/public/videos/`，在「视频模拟」页配置视频源，并把 `app.video.ai-demo-fallback` 保持为 `false`，避免用模拟结果替代真实识别。

### 2. 视频推流与 HLS

需要自行安装 FFmpeg、OBS Studio（可选）和 nginx-rtmp，并把可执行文件加入 `PATH`，或通过 `FFMPEG_PATH`、`MEDIA_HOME` 指定路径。

| 组件 | 用途 | 默认端口 |
| --- | --- | --- |
| FFmpeg | 推流 / 抽帧 | - |
| OBS Studio | 手工推流（可选） | - |
| nginx-rtmp | RTMP 接收与 HLS 输出 | RTMP `1935` / HTTP `8068` |

- 启动辅助脚本：`scripts/start-media.bat`；停止：`scripts/stop-media.bat`（需先配置 `MEDIA_HOME`）。
- 摄像头在线状态由后端每 30 秒探测 HLS 播放列表自动维护（`app.media.status-probe-*`），页面也可点“探测流状态”立即刷新；手工改状态会在下次探测时被覆盖。
- 前端只在可视区域建立 HLS 连接，滚出视野或切换全屏时自动暂停/恢复。
- **视频模拟（推荐）**：`施工场地 → 视频模拟` 页面为每台摄像头配置视频源（本地/RTSP/RTMP/HTTP）、推流码、启用和自动启动；后端启动后自动拉起已启用且勾选自动启动的摄像头，页面支持单台/批量启动停止、重启、异常自动重试。
- **配置与日志**：模拟配置存 `video_simulation` 表，推流码同步到 `device_camera.wvp_open_url`；每路运行日志在 `backend/logs/video-sim/camera-{id}.log`。
- **接口**：`/cameraSimulation/list`、`save`、`start`、`stop`、`restart`、`startAll`、`stopAll`、`sources`、`system`（全部 POST）。
- **后端自动巡检**：`VideoAiMonitorService` 按 `app.video.ai-interval-ms` 从在线流抽帧识别，默认最多 4 路（`VIDEO_AI_MAX_CAMERAS`）；没有在线流时尝试采样本地兜底视频。
- OBS 推流：服务器 `rtmp://127.0.0.1:1935/live`，推流码任意（如 `cam01`）。
- HLS 播放：`http://127.0.0.1:8068/hls/cam01/index.m3u8`
- 状态页面：`http://127.0.0.1:8068/stat`
- 无 OBS 时可直接用 FFmpeg 循环推流：

```bash
ffmpeg -re -stream_loop -1 -i your-video.mp4 \
  -c copy -f flv rtmp://127.0.0.1:1935/live/cam01
```

- HLS 切片输出在 nginx 配置的 `temp/hls` 目录。
- 配置模板：`deploy/nginx-rtmp.conf`。

## 十、真实工地落地建议

已按《建筑安全3》补齐：塔机/升降机额定值报警、塔机 AI 自动预测、环境小时/天聚合、喷淋定时任务。

当前系统已具备可直接用于值班演示的闭环：自动视频巡检、报警中心、超时标识、批量处理、抓拍留证、健康检查、数据保留。要部署到真实工地，建议按以下顺序补齐：

1. **账号与权限**：增加角色（管理员 / 安全员 / 值班员 / 只读）、菜单与接口权限、操作审计日志；当前仅单管理员登录。
2. **视频接入**：真实摄像头多为 RTSP / GB28181，建议引入 ZLMediaKit / WVP 网关转 HLS/WebRTC；当前 RTMP/HLS 链路可继续作为接入层。
3. **AI 生产化**：GPU/边缘盒子推理、模型版本管理、置信度阈值配置、误报复核；当前为 CPU 推理。
4. **告警通知**：接入企业微信/钉钉/短信/电话，按等级升级与值班表轮询；当前为页面铃铛 + 提示音。
5. **多项目隔离**：增加项目/工地维度（tenant/project_id），设备、用户、报警按项目隔离；当前为单项目。
6. **安全与运维**：HTTPS、强密码策略、Redis 替换内存 token、数据库备份、容器化/高可用、日志审计；当前为单机部署。
7. **移动端**：现场巡检、扫码报修、移动端告警确认；当前为桌面端页面。

### 数据库说明

- `schema.sql` 已包含主键、时序/报警表复合索引，以及 `utf8mb4_0900_ai_ci` 排序规则。
- TCP 入库使用事务提交；报警合并按监测点/设备加锁，避免并发上报重复插入。

### 测试与 CI

- 后端：`cd backend && mvn test`（覆盖 AI 落库、报警统计聚合、参数工具）
- 前端：`cd frontend/ConsSafetySystem && npm run build`
- CI：`.github/workflows/ci.yml`，推送/PR 时运行后端测试和前端构建。

### 运维与健康检查

- 健康检查：`GET http://127.0.0.1:8080/actuator/health`（无需登录；Redis 可选，不参与健康判定）
- 日志：`backend/logs/smartbuildings.log`，单文件 20MB、保留 7 份
- 数据保留：每天 02:30 清理过期原始报文/时序数据，保留天数见 `app.retention.*`
