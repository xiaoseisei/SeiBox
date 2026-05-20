# SeiBox 总体维护文档

## 项目结构

- `docs/`：全局调研、路线和学习计划文档
- `projects/trading-system/`：已完成的交易系统参考项目
- `projects/mini-game-box/`：当前主项目，围绕小游戏盒子展开
- `skills/`：本地可复用技能与工作流说明

## 当前核心项目

### Mini Game Box

Mini Game Box 是一个以 `Flutter + Spring Boot + H5` 为核心的小游戏盒子演示项目，当前目标是先打通“看见游戏 - 进入详情 - 点击启动 - 打开 H5 - 继续存档/内购”的闭环，再逐步把账号、启动会话、存档、内购、社区和文件能力从 demo 态迁移到可持久化状态。

### 架构概览

- 客户端：`projects/mini-game-box/app/`
- 后端：`projects/mini-game-box/box-backend/`
- H5 示例：`projects/mini-game-box/h5-demos/`
- 项目文档：`projects/mini-game-box/docs/`

后端仍采用 Maven 多模块单体结构，由 `box-bootstrap` 统一启动，其他模块按业务域拆分。

## 当前状态

### 已完成

- Flutter Web / Android 启动链路已接通
- 两个 H5 测试游戏已接入
- 游戏详情页、启动页、个人页、社区页已补齐展示链路
- `h5-demos` 已可直接作为浏览器调试入口
- 后端已接入 PostgreSQL + Flyway，核心迁移已推进到 `V6`
- `auth/profile`、`launcher`、`save`、`iap`、`community` 已完成数据库化第一阶段
- 登录态已从 demo token 切换为真实 Bearer JWT，受保护接口开始按用户身份读写数据

### 进行中

- `mini-game-box` 正在从内存 demo 向 PostgreSQL + Flyway 持久化迁移
- 当前正在收尾第一阶段，并准备进入钱包账本、文件对象和更完整认证体系迁移

### 待完善

- `mini_wallet_ledger` 钱包账本落库
- `mini_file_object` 文件对象落库
- 真实 JWT 生产化能力补齐
- 管理后台与统计审计类能力

## 使用说明

### 后端启动

```powershell
mvn -f E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml -pl box-bootstrap -am spring-boot:run
```

### 后端验证

```powershell
mvn -f E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml -pl box-bootstrap -am test
```

### 数据库约定

- 数据库：PostgreSQL
- 迁移工具：Flyway
- 核心表前缀：`mini_`
- 历史迁移一旦落库，不直接改 `V1/V2/V3...`，只通过新增版本脚本修正

## 后续优化

### 待重构模块

- `box-iap`：补齐 `mini_wallet_ledger` 与支付完成后的账本流水
- `box-file`：将 manifest / version / assets 背后的对象信息迁移到 `mini_file_object`
- `box-auth`：补齐刷新、失效、密钥管理等更完整 JWT 能力

### 已知限制

- 当前 PostgreSQL 仍需本地可用实例支持
- 当前 seed 数据仍以演示链路为主
- 当前 H5 资源仍偏向测试用例，不是正式游戏包
- 当前 JWT 仍是单密钥 demo 配置，尚未引入刷新令牌和密钥轮换

## 维护原则

- 每次项目代码提交前必须同步更新本文件
- 项目文档默认使用中文
- 若涉及接口、流程或目录结构变化，必须同步更新项目 README 和执行总计划

## Mini Game Box 阶段说明

### 当前已完成

- `auth/profile` 已完成数据库化，`/api/profile/me` 由 PostgreSQL 聚合数据驱动。
- `ProfileQueryRepository` 已负责统计值、最近启动记录和最近订单查询。
- `V5__seed_profile_demo_history.sql` 已补齐资料页演示数据。
- `ProfileControllerTest` 已通过，确认 embedded Postgres + Flyway + 资料页链路可正常启动。
- `JwtService` 已切换为 JJWT 真实签发与验签，`CurrentUserContext` 已沉到 `box-common` 供各模块共享。
- `AuthWebMvcConfig` 已统一拦截受保护接口，`launch/save/iap/community comment` 全部按 Bearer JWT 识别当前用户。
- `V6__seed_community_demo_data.sql` 已承接社区表增强和演示数据，避免改动已执行的历史迁移。

### 当前数据流

1. Flutter 或 Web 调用 `POST /api/auth/login` 获取 Bearer JWT。
2. 客户端携带 `Authorization: Bearer <token>` 访问受保护接口。
3. `AuthWebMvcConfig` 完成 JWT 验签，并将 `userId` 放入 `CurrentUserContext`。
4. `AuthService`、`ProfileService`、`LaunchService`、`SaveService`、`IapService`、`CommunityService` 按当前用户读取或写入数据库。
5. `/api/profile/me` 继续由 `ProfileQueryRepository` 汇总 `mini_launch_session`、`mini_save_snapshot`、`mini_purchase_order`，返回兼容 Flutter 的 DTO。

### 启动方式

```powershell
mvn -f E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml -pl box-bootstrap -am spring-boot:run
```

### 后续优化

- `iap` 继续补齐钱包账本 `mini_wallet_ledger`。
- `file` 继续补齐 `mini_file_object` 持久化。
- `auth` 继续从 demo JWT 走向更完整的生产级认证能力。
- 继续打通 Flutter 端 Web 启动与资料页联调。
