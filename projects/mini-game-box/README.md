# Mini Game Box 项目说明

## 当前目标

Mini Game Box 的主线任务是把“发现游戏 -> 查看详情 -> 启动游戏 -> 打开 H5 -> 继续存档 / 内购 / 社区互动”这条链路跑通，并把后端从 demo 内存实现逐步迁移到 PostgreSQL + Flyway 持久化。

## 项目结构

- `app/`：Flutter 客户端
- `box-backend/`：Spring Boot Maven 多模块后端
- `h5-demos/`：H5 测试游戏和桥接脚手架
- `docs/`：设计、执行计划和阶段记录

### 后端模块

- `box-bootstrap`：统一启动入口
- `box-common`：通用返回体、异常和基础能力
- `box-auth`：登录、当前用户、个人资料
- `box-game`：首页推荐、游戏详情
- `box-launcher`：启动准备、资源信息
- `box-save`：存档读写和冲突处理
- `box-iap`：内购订单、支付结果、钱包流水
- `box-community`：帖子、评论、点赞、标签
- `box-file`：H5 资源、manifest 和静态文件出口
- `box-admin`：管理能力预留

## 当前状态

### 已完成

- Flutter 客户端主链路可运行
- H5 测试游戏已接入
- 启动页、详情页、个人页和社区页已可展示
- Web 启动链路已支持浏览器调试
- PostgreSQL + Flyway 已接入，数据库迁移当前为 `V1` 到 `V6`
- `auth/profile`、`launcher`、`save`、`iap`、`community` 已从内存/硬编码迁到数据库第一阶段
- 统一 Bearer JWT 鉴权链路已接通

### 进行中

- 后端从内存 demo 迁移到数据库
- 当前第一阶段正在收尾，下一段聚焦钱包账本、文件对象与认证增强

### 待迁移

- `mini_wallet_ledger` 钱包账本
- `mini_file_object` 文件对象
- JWT 刷新、失效与密钥治理

## 数据迁移原则

1. 不做 `trading-system` 的一比一搬运，按小游戏盒子的业务域重构
2. 统一使用 PostgreSQL
3. 统一使用 Flyway 管理迁移
4. 核心业务表统一使用 `mini_` 前缀
5. 先保留现有 API 形状，再替换内部存储实现

## 使用说明

### 启动后端

```powershell
mvn -f E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml -pl box-bootstrap -am spring-boot:run
```

### 运行测试

```powershell
mvn -f E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml -pl box-bootstrap -am test
```

### 数据库约定

- PostgreSQL 地址：`jdbc:postgresql://localhost:5432/minibox`
- Flyway 目录：`box-bootstrap/src/main/resources/db/migration`
- 已执行过的 Flyway 历史版本不能直接修改，新增修复一律通过新 migration 完成

### H5 调试

- 浏览器调试时直接打开 `h5-demos/detail-preview/index.html`
- Flutter Web 会走 iframe 方式承载 H5

## 后续优化

- `box-iap` 补齐钱包账本落库
- `box-file` 补齐文件对象落库
- `box-auth` 补齐刷新令牌、过期策略和密钥管理

## 执行计划

- 当前总计划见 `docs/mini-game-box-执行总计划.md`
- 迁移计划见 `docs/2026-05-19-trading-system-to-mini-game-box-migration-plan.md`

## Mini Game Box 阶段说明

### 当前已完成

- `auth/profile` 已完成数据库化，`/api/profile/me` 由 PostgreSQL 聚合数据驱动。
- `ProfileQueryRepository` 已负责统计值、最近启动记录和最近订单查询。
- `V5__seed_profile_demo_history.sql` 已补齐资料页演示数据。
- `ProfileControllerTest` 已通过，确认 embedded Postgres + Flyway + 资料页链路可正常启动。
- `JwtService` 已改为 JJWT 真实签发与验签。
- `AuthWebMvcConfig` 已统一保护需要登录的接口。
- `CommunityService` 已从数据库读取帖子、标签、图片和评论，评论新增也已按当前用户落库。
- `V6__seed_community_demo_data.sql` 已承接社区演示数据与结构增强，修复了历史迁移误改带来的 Flyway 风险。

### 当前数据流

1. 客户端调用 `POST /api/auth/login`，使用数据库中的 demo 用户换取 Bearer JWT。
2. 受保护请求统一由 `AuthWebMvcConfig` 验签，并写入 `CurrentUserContext`。
3. `AuthService` / `ProfileService` / `LaunchService` / `SaveService` / `IapService` / `CommunityService` 按用户维度访问数据库。
4. `ProfileQueryRepository` 汇总 `mini_launch_session`、`mini_save_snapshot`、`mini_purchase_order`。
5. 返回兼容 Flutter 的 DTO，保持现有前端接口形状不变。

### 启动方式

```powershell
mvn -f E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml -pl box-bootstrap -am spring-boot:run
```

### 后续优化

- `iap` 补齐 `mini_wallet_ledger`。
- `file` 补齐 `mini_file_object`。
- `auth` 从当前 demo JWT 继续走向更完整认证体系。
- 继续打通 Flutter 端 Web 启动与资料页联调。
