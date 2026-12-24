# GameLive 游戏直播网站

> 一个基于 Vue3 + SpringBoot 前后端分离的游戏直播平台，支持 RTMP 推流、FLV 拉流播放、WebSocket 实时弹幕与后台管理。

## 🔗 仓库地址（Git 仓库信息）

- **仓库地址 / Repository URL**：https://github.com/ikun-ai-liguan/GameLive
- **克隆地址 / Clone URL (HTTPS)**：https://github.com/ikun-ai-liguan/GameLive.git
- **克隆地址 / Clone URL (SSH)**：git@github.com:ikun-ai-liguan/GameLive.git
- **默认分支 / Default Branch**：main
- **开源协议 / License**：MIT

> 若飞书文档 / 统计工具读取「git 仓库」列，请填写：`https://github.com/ikun-ai-liguan/GameLive.git`

## 📖 项目简介

GameLive 是一个软件工程课程设计项目，模拟主流游戏直播平台的核心业务：主播通过 RTMP 推流开播，观众在直播间观看直播、发送弹幕、点赞与打赏，平台管理员对用户、直播间和游戏分类进行审核与管理。

**v1.1 升级版** 在原有骨架基础上补齐了真实 JWT 鉴权、BCrypt 加密、运行时可配置服务端地址、移动端适配、常见直播 App 功能（点赞 / 观看历史 / 关注 / 礼物榜 / 举报 / 通知 / 排行榜）、Docker 一键部署（含 SRS 流媒体），并支持通过 Capacitor 打包为原生安卓 APK。

**v1.2 演示增强版**：新增 H2 免安装演示模式（Windows 双击 `启动演示.bat` 即可运行，无需 MySQL / Redis / Docker）、手机零配置局域网访问（按访问主机自动推导接口地址，首页一键生成扫码二维码）、直播间内置动态演示画面（无 OBS / SRS 推流也能展示画面）、安卓 App 设置页「一键自动发现电脑」。

**v1.3 真实直播 + AI 兴趣雷达**：演示直播间直接接入 B 站官方实时直播流（英雄联盟 / 原神 / 王者荣耀，由后端代理转发，flv.js 播放，不转存、不二次分发）；新增「AI收藏」页面——输入一句话描述兴趣，自动识别兴趣标签（支持配置 `AI_API_KEY` 调用大模型，未配置时内置语义标签引擎），按标签关键词检索 B 站相关视频并自动存入收藏夹，支持手动搜索、收藏与取消收藏。

## ✨ 功能预览

### 游客
- 浏览直播列表与游戏分类
- 按游戏分类筛选直播间
- 搜索直播间
- 进入直播间观看直播回放

### 普通观众
- 注册、登录（JWT 鉴权、密码 BCrypt 加密），修改个人信息
- 关注主播，查看关注列表与粉丝列表
- 直播间实时观看（HTTP-FLV / 回放，断线自动重连弹幕）
- 发送弹幕、点赞（状态同步）、赠送礼物打赏
- 观看历史、礼物排行榜、热门直播榜
- 站内通知、举报违规直播间
- 在 App「设置」页随时切换后端服务器地址，无需重新打包

### 主播
- 申请开播，系统自动生成 RTMP 推流地址
- 管理自己的直播间
- 直播间内禁言违规观众
- 直播回放查看

### 平台管理员
- 用户管理（查询、封禁、解封）
- 直播间审核与违规封禁
- 游戏分类管理（增删改查）
- 基础数据统计（用户数、直播间数、礼物/弹幕等）

## 🛠 技术栈

| 层级 | 技术 | 说明 |
| --- | --- | --- |
| 前端 | Vue 3 | 前端框架（组合式 API） |
| 前端 | Element Plus | UI 组件库 |
| 前端 | Axios | HTTP 请求封装 |
| 前端 | FLV.js | 直播流拉流播放 |
| 后端 | SpringBoot | 后端框架 |
| 后端 | MyBatis-Plus | ORM 持久层框架 |
| 实时通信 | WebSocket | 弹幕实时推送 |
| 数据库 | MySQL 8.0 | 业务数据存储 |
| 缓存 | Redis（可选） | 会话、热门数据缓存 |
| 直播方案 | RTMP 推流 + FLV 拉流 | OBS 等推流端推流，浏览器 FLV.js 播放 |
| 安全 | JWT (jjwt) + BCrypt | 登录令牌鉴权、密码加密存储 |
| API 文档 | Springdoc OpenAPI | `/api/swagger-ui.html` 在线接口文档 |
| 容器化 | Docker Compose + SRS | 一键启动 MySQL / Redis / 流媒体 / 后端 |
| 安卓打包 | Capacitor 6 | Vue 前端封装为原生 APK |

## 🧩 项目架构说明

```
┌──────────────────────────────────────────────┐
│                   浏览器端                     │
│  Vue3 + Element Plus + Axios + FLV.js        │
│  WebSocket 客户端（弹幕）                     │
└───────────────┬──────────────┬──────────────┘
                │ HTTP / REST   │ WebSocket
┌───────────────▼──────────────▼──────────────┐
│                  后端服务                     │
│        SpringBoot + MyBatis-Plus             │
│  用户模块 / 直播模块 / 互动模块 / 管理模块     │
└───────────────┬──────────────┬──────────────┘
                │              │
        ┌───────▼──────┐  ┌───▼────────┐
        │   MySQL 8.0   │  │  Redis(可选)│
        └───────────────┘  └────────────┘

推流链路：OBS / 推流端 ──RTMP──> 流媒体服务 ──FLV(HLS/HTTP-FLV)──> FLV.js 播放
```

- **前端**：单页应用，通过 Axios 调用后端 RESTful 接口，WebSocket 连接弹幕服务，FLV.js 解析直播流。
- **后端**：按业务划分为用户、直播、互动、管理四大模块，统一返回 JSON 结构。
- **数据层**：MyBatis-Plus 操作 MySQL；Redis 可选，用于登录态、热门直播间等缓存。
- **直播链路**：主播使用 OBS 等工具按系统生成的 RTMP 地址推流，前端通过 FLV.js 拉取可播放的 FLV 流。

## 📱 安卓 App（Capacitor）

前端已接入 Capacitor，可打包为原生 APK。详细说明见 [APK_BUILD.md](./APK_BUILD.md)。

```bash
cd frontend
npm install
npm run build
npx cap add android      # 首次执行
npx cap sync android
```

- **云端打包（推荐）**：在 GitHub 仓库手动运行 `Build Android APK` 工作流，或推送 `v*` 标签自动触发，完成后从 Actions 下载 `GameLive-debug.apk`。
- **本地打包**：用 Android Studio 打开 `frontend/android`，Gradle 同步后 Build APK。
- **手机连电脑后端**：App 内「设置 → 服务器地址」填写电脑的局域网 IP（例如 `http://192.168.1.100:8080/api`）；`localhost` 在手机里指向手机自身，不能用。详见 APK_BUILD.md。

## 🐳 Docker 一键部署

```bash
cp .env.example .env      # 按需修改数据库密码与 JWT_SECRET
docker compose up -d
```

启动后：后端 `http://<服务器IP>:8080/api`，Swagger 文档 `http://<服务器IP>:8080/api/swagger-ui.html`，HTTP-FLV `http://<服务器IP>:8081/live/`，RTMP `rtmp://<服务器IP>:1935/live/`。首次启动请导入 `backend/src/main/resources/sql/gamelive.sql`。

## 📌 环境依赖

开发前请确保本机已安装以下软件：

| 软件 | 版本要求 | 说明 |
| --- | --- | --- |
| JDK | 17（或 SpringBoot 对应版本） | 后端运行环境 |
| Maven | 3.6+ | 后端依赖管理与构建 |
| Node.js | 16+（推荐 18 LTS） | 前端构建环境 |
| npm / pnpm | 随 Node 安装 | 前端包管理 |
| MySQL | 8.0 | 业务数据库 |
| Redis | 6.0+（可选） | 缓存，不启用可在配置中关闭 |
| OBS Studio | 任意稳定版本 | 本地推流测试工具 |

## 🚀 快速启动

### 0. 作业演示：Windows 一键启动（推荐，免安装 MySQL）

双击项目根目录的 `启动演示.bat`，等待后端与前端启动完成后会自动打开浏览器：

- 电脑端：`http://localhost:5173/`
- 手机端：手机与电脑连**同一个 WiFi**，点击首页「手机扫码观看」生成二维码，用手机相机扫码即可，无需手动填写服务器地址
- 演示账号见 `backend/src/main/resources/schema-demo.sql`
- 直播间无 OBS 推流时会自动展示内置动态演示画面，弹幕、点赞、礼物、关注、排行榜等交互均可正常演示

### 1. 克隆仓库

```bash
git clone https://github.com/ikun-ai-liguan/GameLive.git
cd GameLive
```

### 2. 初始化数据库

详见 [数据库初始化说明](#-数据库初始化说明)。

### 3. 启动后端

进入后端目录，修改配置文件中的数据库、Redis 连接信息后启动：

```bash
# 进入后端模块目录（按实际目录名调整）
cd backend

# 编译并启动
mvn clean install
mvn spring-boot:run
```

后端默认端口：`8080`，接口基础路径示例：`http://localhost:8080/api`。

### 4. 启动前端

新开终端，进入前端目录安装依赖并启动：

```bash
# 进入前端模块目录（按实际目录名调整）
cd frontend

# 安装依赖
npm install

# 开发模式启动
npm run dev
```

前端默认端口：`5173`，浏览器访问终端输出的本地地址即可。

### 5. 推流测试

1. 在网站中以主播身份开播，获取系统生成的 RTMP 推流地址与流密钥。
2. 打开 OBS Studio，在「设置 → 推流」中填写该 RTMP 地址和密钥。
3. 开始推流后，回到对应直播间即可观看直播。

## 🗄 数据库初始化说明

1. 启动 MySQL 8.0，创建数据库（字符集建议 `utf8mb4`）：

```sql
CREATE DATABASE gamelive DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
```

2. 执行仓库中的 SQL 初始化脚本：

```
backend/
└── src/
    └── main/
        └── resources/
            └── sql/
                └── gamelive.sql
```

```bash
# 方式一：命令行导入
mysql -u root -p gamelive < backend/src/main/resources/sql/gamelive.sql
```

3. 在后端配置文件（`application.yml` / `application.properties`）中修改数据库连接：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/gamelive?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai
    username: root
    password: 你的数据库密码
```

> 若不使用 Redis，请在配置文件中关闭 Redis 相关自动配置，或注释掉对应依赖。

## 🖼 项目截图

> 截图待补充，可按以下位置放入：

```
frontend/
└── public/
    └── screenshots/
        ├── home.png          # 首页 / 直播列表
        ├── live-room.png     # 直播间页面
        ├── danmaku.png       # 弹幕互动
        ├── anchor.png        # 主播开播页
        └── admin.png         # 管理后台
```

在本小节按示例插入图片：

```markdown
![首页](frontend/public/screenshots/home.png)
```

## 🧠 项目难点 & 待优化点

### 已实现难点

- **实时弹幕**：基于 WebSocket 实现直播间消息的广播与接收，按直播间维度隔离消息。
- **直播推流与播放链路**：打通 RTMP 推流地址生成与 FLV.js 拉流播放的完整流程。
- **角色权限控制**：区分游客、观众、主播、管理员四类角色，按角色控制接口与页面访问。
- **关注 / 粉丝关系**：维护主播与观众之间的关注关系及粉丝列表。

### v1.1 已补充

- 真实 JWT 鉴权与 BCrypt 密码加密（原骨架为明文密码 + 占位 token）。
- 点赞、观看历史、关注列表、礼物榜、举报、站内通知等常见功能。
- 运行时可配置服务端地址：手机 App 无需重新打包即可切换服务器。
- Docker Compose 一键部署（MySQL / Redis / SRS 流媒体 / 后端）。
- Springdoc OpenAPI 接口文档与 Actuator 健康检查。
- Capacitor 安卓打包与 GitHub Actions 云端 APK 构建。

### 待优化点

- 礼物打赏目前为模拟数据，可接入真实支付与流水对账。
- 弹幕高并发场景下可引入消息队列（如 Redis Pub/Sub 或 RabbitMQ）做异步削峰。
- 可补充 HLS 低延迟方案与单元测试。
- 增加直播回放转存、弹幕录像回放联动等功能。

## 📄 许可证

本项目基于 [MIT License](./LICENSE) 开源。

## ⚠️ 声明

本项目仅用于课程学习与技术交流，不用于任何商业用途。项目中出现的平台名称、界面、礼物及数据均为教学演示用途，如有侵权请联系删除。
