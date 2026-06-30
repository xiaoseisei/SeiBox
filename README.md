# 🎮 SeiBox — 小游戏盒子平台

> 一个包含小游戏分发平台和交易系统的综合项目，**Flutter 客户端 + Spring Boot 后端**。

---

## 📖 这是什么东西？

SeiBox 是一个**小游戏盒子平台**，类似 996 传奇盒子这样的游戏分发平台。包含：

| 模块 | 说明 |
|------|------|
| 🎮 **Mini Game Box** | Flutter 小游戏 App，首页、游戏详情、启动页、社区、个人中心 |
| 🖥️ **开发者门户** | 游戏开发者后台，上传游戏、审核发布 |
| ⚡ **交易系统** | 高并发交易系统参考实现（支付、幂等、账本） |

---

## 🖥️ 系统要求

| 要求 | 说明 |
|------|------|
| JDK | **JDK 21** 或更高版本 |
| Flutter | **Flutter 3.x**（需要配置好 Flutter 开发环境） |
| Node.js | **Node.js 18+**（开发者门户前端需要） |
| 数据库 | **PostgreSQL** + **Redis** |

---

## 🚀 快速上手

### 第一步：下载项目

```bash
git clone https://github.com/xiaoseisei/SeiBox.git
cd SeiBox
```

### 第二步：启动后端

```bash
cd projects/seibox/box-backend

# 启动依赖（PostgreSQL + Redis）
docker-compose up -d

# 启动 Spring Boot
mvn spring-boot:run
```

### 第三步：启动 Flutter 客户端

```bash
cd projects/mini-game-box/app

# 安装依赖
flutter pub get

# 运行
flutter run
```

### 第四步：启动开发者门户（可选）

```bash
cd projects/seibox/dev-portal
npm install
npm start
```

---

## 📂 项目结构

```
SeiBox/
├── projects/
│   ├── seibox/                          # 🎯 主项目
│   │   ├── box-backend/                 # Spring Boot 后端（多模块）
│   │   │   ├── box-bootstrap/           # 启动入口
│   │   │   ├── box-common/              # 公共工具（ApiResponse、上下文）
│   │   │   ├── box-auth/                # 登录、JWT
│   │   │   ├── box-game/                # 游戏目录
│   │   │   ├── box-launcher/            # 启动会话
│   │   │   ├── box-save/                # 云存档
│   │   │   ├── box-iap/                 # 支付、余额
│   │   │   ├── box-community/           # 帖子、评论
│   │   │   ├── box-file/                # 文件接口
│   │   │   └── box-admin/               # 后台管理
│   │   ├── app/                         # Flutter 客户端
│   │   └── dev-portal/                  # 开发者门户（React）
│   ├── mini-game-box/                   # 📦 小游戏盒子
│   │   ├── app/                         # Flutter 主 App
│   │   ├── box-backend/                 # 后端
│   │   └── h5-demos/                    # H5 游戏 Demo
│   └── trading-system/                  # 💱 交易系统参考项目
├── docs/                                # 📚 文档
└── README.md
```

---

## 🔧 技术栈

| 技术 | 用途 |
|------|------|
| Flutter | 移动端客户端 |
| Spring Boot 3.3.5 | 后端框架 |
| Java 21 | 后端语言 |
| PostgreSQL | 数据库 |
| Redis | 缓存 |
| React + UmiJS | 开发者门户前端 |
| Docker | 环境部署 |

---

## 🤔 常见问题

### Q: 启动后端报数据库连接失败？
➡️ 先启动 Docker：`docker-compose up -d`，确保 PostgreSQL 和 Redis 在运行。

### Q: Flutter 运行报错？
➡️ 确保 Flutter 环境已配置好，执行 `flutter doctor` 检查。

### Q: 开发者门户连不上后端？
➡️ 检查 `.umirc.ts` 中的 API 地址配置是否正确。

---

> **学习项目说明**：SeiBox 最初是作者学习全栈开发过程中的练习项目，包含了从零搭建小游戏分发平台的完整过程。仅供学习参考。
