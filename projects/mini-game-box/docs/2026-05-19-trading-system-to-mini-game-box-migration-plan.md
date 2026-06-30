# Trading System to Mini Game Box Migration Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 将 `trading-system` 中真正适合游戏盒子的能力迁移到 `mini-game-box`，先建立统一数据库基础设施和核心业务表，再逐步把账号、启动、存档、内购与记录能力接入持久化。

**Architecture:** 迁移不按“文件搬家”执行，而是按业务域重构成 Mini Game Box 自己的表与模块边界。第一阶段先落 PostgreSQL + Flyway + 统一数据模型骨架，随后依次迁移账号与登录、启动会话、存档与版本、内购与钱包、历史记录与审计，最后再评估是否需要补管理和分析类表。

**Tech Stack:** PostgreSQL、Flyway、Spring Boot 3.x、Java 21、现有 Maven 多模块单体后端。

---

### Task 1: 建立数据库迁移基础设施

**Files:**
- Modify: `projects/mini-game-box/box-backend/pom.xml`
- Modify: `projects/mini-game-box/box-backend/box-bootstrap/pom.xml`
- Modify: `projects/mini-game-box/box-backend/box-bootstrap/src/main/resources/application.yml`
- Create: `projects/mini-game-box/box-backend/box-bootstrap/src/main/resources/db/migration/V1__init_schema.sql`
- Create: `projects/mini-game-box/box-backend/box-bootstrap/src/main/resources/db/migration/V2__seed_core_demo_data.sql`

- [ ] **Step 1: 写出数据库初始化脚本**

把最小可运行 schema 先定下来，至少包含 `mini_user`、`mini_game`、`mini_launch_session`、`mini_save_snapshot`、`mini_purchase_order`、`mini_payment_record`、`mini_wallet`、`mini_community_post`、`mini_community_comment` 和 `mini_file_object` 这几组表。

- [ ] **Step 2: 把 Flyway 接到 Spring Boot 启动模块**

在 `box-bootstrap` 中启用 Flyway，并把 PostgreSQL 连接配置写进 `application.yml` 的数据库段。

- [ ] **Step 3: 让启动时自动跑迁移**

运行 `mvn -f E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml -pl box-bootstrap -am test`，预期 Spring Boot 能加载 Flyway 配置，至少在本地数据库可用时完成迁移。

### Task 2: 建立核心领域表映射

**Files:**
- Create: `projects/mini-game-box/docs/2026-05-19-mini-game-box-database-domain-map.md`
- Modify: `projects/mini-game-box/docs/mini-game-box-mvp-design.md`
- Modify: `projects/mini-game-box/docs/mini-game-box-执行总计划.md`

- [ ] **Step 1: 把 trading-system 能力映射到游戏盒子领域**

明确哪些模块保留为 `auth/game/launcher/save/iap/community/file/admin`，哪些交易系统能力不搬，哪些只保留理念不保留实现。

- [ ] **Step 2: 给每个领域写出核心表职责**

例如 `auth` 对应账号和会话，`launcher` 对应启动会话，`save` 对应存档版本与冲突，`iap` 对应订单、支付和钱包，`community` 对应帖子与评论。

- [ ] **Step 3: 将迁移顺序写进总计划**

把“先数据库骨架、再账号、再启动、再存档和支付”的顺序写回执行总计划，让后续实现有明确先后。

### Task 3: 迁移账号与基础登录数据

**Files:**
- Create: `projects/mini-game-box/box-backend/box-auth/src/main/java/com/seibox/minibox/auth/UserProfileEntity.java`
- Create: `projects/mini-game-box/box-backend/box-auth/src/main/java/com/seibox/minibox/auth/UserProfileRepository.java`
- Modify: `projects/mini-game-box/box-backend/box-auth/src/main/java/com/seibox/minibox/auth/AuthService.java`
- Modify: `projects/mini-game-box/box-backend/box-auth/src/main/java/com/seibox/minibox/auth/ProfileService.java`

- [ ] **Step 1: 先把 demo 用户从内存常量改成可持久化读取**

把 `demo` 用户、昵称、头像和简介从硬编码常量迁到数据库读取。

- [ ] **Step 2: 让 profile 接口返回持久化字段**

确保 `ProfileResponse` 仍然是现有 Flutter 能吃的结构，但底层数据源改成数据库。

- [ ] **Step 3: 跑一次后端测试**

执行 `mvn -f E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml -pl box-bootstrap -am test`，确认账号链路没被迁移破坏。

### Task 4: 迁移启动、存档和内购核心记录

**Files:**
- Create: `projects/mini-game-box/box-backend/box-launcher/src/main/java/com/seibox/minibox/launcher/LaunchSessionEntity.java`
- Create: `projects/mini-game-box/box-backend/box-save/src/main/java/com/seibox/minibox/save/SaveSnapshotEntity.java`
- Create: `projects/mini-game-box/box-backend/box-iap/src/main/java/com/seibox/minibox/iap/PurchaseOrderEntity.java`
- Create: `projects/mini-game-box/box-backend/box-iap/src/main/java/com/seibox/minibox/iap/PaymentRecordEntity.java`
- Modify: `projects/mini-game-box/box-backend/box-launcher/src/main/java/com/seibox/minibox/launcher/LaunchService.java`
- Modify: `projects/mini-game-box/box-backend/box-save/src/main/java/com/seibox/minibox/save/SaveService.java`
- Modify: `projects/mini-game-box/box-backend/box-iap/src/main/java/com/seibox/minibox/iap/IapService.java`

- [ ] **Step 1: 把启动会话落表**

让 `sessionId`、`launchUrl`、`entryMode`、`startupMode`、`cachePolicy`、`resource` 等信息可查询、可追踪。

- [ ] **Step 2: 把存档快照落表**

把 `saveVersion`、`payload`、`updatedAt`、`deviceId`、冲突结果写进表里，保留当前 Flutter 的冲突提示逻辑。

- [ ] **Step 3: 把订单和支付记录落表**

把 `orderNo`、状态、金额、支付结果和钱包变更记录下来，后续支付结果页和订单回看直接读表。

- [ ] **Step 4: 再跑一次后端测试**

执行 `mvn -f E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml -pl box-bootstrap -am test`，确保核心业务链路可继续启动。

### Task 5: 清理迁移后的文档和验证记录

**Files:**
- Modify: `projects/mini-game-box/README.md`
- Modify: `projects/mini-game-box/docs/mini-game-box-执行总计划.md`
- Modify: `README.md`

- [ ] **Step 1: 在根 README 里补上迁移后的架构说明**

把数据库基础设施、核心表和迁移阶段写入根维护文档，确保后续接手的人知道现在已经从 demo 进入可持久化阶段。

- [ ] **Step 2: 在项目 README 里补当前状态**

说明 `trading-system` 的哪些能力已经迁入、哪些还在待迁移列表里。

- [ ] **Step 3: 更新总计划的当前阶段**

把“数据库迁移基础设施”作为下一阶段的明确任务写进执行总计划。

