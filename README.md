# SeiBox 总体维护文档

## 项目架构

SeiBox 当前以 `Mini Game Box` 作为主项目，代码与文档统一放在工作区内：

- `docs/`：全局调研、学习路线与方法论文档
- `projects/mini-game-box/`：当前主项目，目标是做出可演示的小游戏盒子闭环
- `projects/trading-system/`：已完成的参考项目，主要复用支付、幂等、工程化经验
- `skills/`：本地可复用技能与工作流说明

`Mini Game Box` 的核心目录结构如下：

- `projects/mini-game-box/app/`：Flutter 客户端，负责首页、详情、启动页、社区页、个人页与 WebView 容器
- `projects/mini-game-box/box-backend/`：Spring Boot Maven 多模块单体后端
- `projects/mini-game-box/h5-demos/`：H5 测试游戏与桥接脚本，浏览器模式默认直连后端 API
- `projects/mini-game-box/docs/`：设计、计划、迁移与联调文档

后端模块保持按业务域拆分：

- `box-bootstrap`：统一启动与配置装配
- `box-common`：`ApiResponse`、`CurrentUserContext` 等公共能力
- `box-auth`：登录、JWT 签发验签、资料页聚合
- `box-game`：首页与详情页游戏目录
- `box-launcher`：启动会话与壳页启动信息
- `box-save`：云存档读写
- `box-iap`：订单、余额支付、钱包账本
- `box-community`：帖子与评论
- `box-file`：manifest / version / assets 文件接口
- `box-admin`：预留后台能力

当前几个关键类之间的关系已经比较稳定：

- `AuthWebMvcConfig` 负责拦截受保护接口，调用 `JwtService` 验签，并把 `userId` 写入 `CurrentUserContext`
- `ProfileService` 组合 `UserProfileRepository` 与 `ProfileQueryRepository`，聚合用户资料、余额、最近启动和最近订单
- `LaunchService` 将游戏详情、启动模式与资源元数据写入 `mini_launch_session`
- `IapService` 组合 `PurchaseOrderRepository` 与 `WalletLedgerRepository`，完成“创建订单 → 支付扣款 → 写入 `mini_wallet_ledger`”闭环
- `GameManifestService` 负责为 H5 壳页输出 manifest / version / assets 信息，当前仍处于本地目录 + 硬编码元数据阶段

当前主数据流如下：

1. Flutter 或 Web 先调用 `POST /api/auth/login` 获取 Bearer JWT。
2. 受保护接口由 `AuthWebMvcConfig` 验证 JWT，并通过 `CurrentUserContext` 传递当前用户身份。
3. 游戏启动通过 `POST /api/launcher/prepare` 创建启动会话，返回 `launchUrl / shellUrl / manifestUrl`。
4. H5 游戏运行时通过 Bridge 调用存档、内购等接口；浏览器模式会自动解析后端绝对地址并直连真实 API，内购支付由 `IapService` 完成订单状态变更、余额扣减与账本落库。
5. 个人页 `GET /api/profile/me` 从 PostgreSQL 聚合余额、统计值、最近启动和最近订单，直接驱动 Flutter 展示。

## 使用说明

### 环境配置

- Java：`21`
- Maven：建议 `3.9+`
- 数据库：开发运行依赖本地 PostgreSQL
- 测试数据库：后端测试使用 embedded Postgres，无需手工准备测试库
- Flutter：用于运行 `projects/mini-game-box/app/`

### 启动步骤

后端启动：

```powershell
mvn -f E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml -pl box-bootstrap -am spring-boot:run
```

后端测试：

```powershell
mvn -f E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml -pl box-bootstrap -am test
```

当前后端全链路测试已通过 `23` 个用例，覆盖认证、资料页、社区、启动、Flyway、IAP 钱包账本闭环与浏览器预检放行。

Flutter 客户端运行：

```powershell
cd E:\claude\project\SeiBox\projects\mini-game-box\app
flutter run
```

H5 Demo 本地调试：

```powershell
cd E:\claude\project\SeiBox\projects\mini-game-box\h5-demos
# 通过后端壳页入口或直接打开对应 demo 页面进行浏览器调试
# 浏览器模式会自动切换到后端绝对地址，不再依赖 file:// 相对路径
```

### API 示例

登录获取 JWT：

```http
POST /api/auth/login
Content-Type: application/json

{
  "username": "demo",
  "password": "123456"
}
```

读取个人页聚合信息：

```http
GET /api/profile/me
Authorization: Bearer <token>
```

创建启动会话：

```http
POST /api/launcher/prepare
Authorization: Bearer <token>
Content-Type: application/json

{
  "gameId": 1
}
```

创建并支付内购订单：

```http
POST /api/iap/order
Authorization: Bearer <token>
Content-Type: application/json

{
  "gameId": 1,
  "skuId": "coin_pack_6"
}
```

```http
POST /api/iap/order/{orderNo}/pay
Authorization: Bearer <token>
```

数据库约定：

- 所有核心表统一使用 `mini_` 前缀
- 历史 Flyway 迁移一旦落库，不直接修改旧版本脚本
- 新增结构或种子修复一律通过新 migration 追加

## 后续优化项

### 待重构模块

- `box-file`：把 manifest / version / assets 背后的元数据迁移到 `mini_file_object`，去掉当前硬编码 profile
- `box-auth`：补齐 JWT 刷新、失效、密钥治理与更稳定的错误返回
- `box-launcher`：第二阶段补本地 H5 缓存、版本比对与增量更新能力
- `box-admin`：补管理后台、审计与统计看板

### 性能瓶颈

- 当前首页、资料页和社区页主要依赖直接数据库查询，尚未引入 Redis 热点缓存策略
- H5 资源仍以远程壳页加载为主，未完成本地缓存启动，启动延迟仍受网络影响
- IAP 账本已具备闭环，但仍未扩展为更完整的充值、发货、对账与审计链路

### 已知限制

- 运行环境仍依赖本地 PostgreSQL 可用实例
- `box-file` 仍未落到 `mini_file_object` 元数据层
- JWT 仍是单密钥 demo 配置，未引入 refresh token 与密钥轮换
- 当前 H5 资源与种子数据偏演示用途，不代表正式生产内容

## Mini Game Box 当前进度

### 已完成

- PostgreSQL + Flyway 已推进到 `V6`
- `auth/profile`、`launcher`、`save`、`iap`、`community` 已完成数据库化第一阶段
- Bearer JWT 已接入，受保护接口统一按当前用户身份读写
- `iap` 已补齐订单支付时的余额扣减与 `mini_wallet_ledger` 账本落库
- `mvn test` 已验证 22 个后端测试通过

### 当前进行中

- `mini_file_object` 文件对象持久化
- JWT 刷新、失效与密钥治理
- H5 启动链路继续向本地缓存启动演进

### 维护原则

- 每次项目代码提交前必须同步更新本文件
- 文档默认使用中文，接口名、代码标识与必要英文术语保留原文
- 若涉及接口、流程或目录结构变化，需同步更新项目文档与执行总计划
