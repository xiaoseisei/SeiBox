# Mini Game Box 执行总计划

## 当前阶段

当前阶段的主任务是完成后端从 demo 内存实现到 PostgreSQL + Flyway 持久化的第一阶段收尾，同时保证 Flutter、Web 和 H5 启动链路不被破坏。`auth/profile`、`launcher`、`save`、`iap`、`community` 已完成数据库化第一阶段，当前重心已经从“订单能落库”切换到“文件对象元数据化 + JWT 治理”，并且 H5 浏览器模式已经改为直连后端 API，不再依赖 `file://` 相对路径。

### 当前优先级

1. 文件对象持久化
2. JWT 刷新 / 失效 / 密钥治理
3. H5 启动链路继续向本地缓存升级
4. 管理与统计能力补齐

## 已完成

### 1. 数据库基础设施与核心业务落库

- PostgreSQL + Flyway 已推进到 `V6`
- 核心 schema、演示数据、资料页历史数据与社区演示数据已落地
- `auth/profile`、`launcher`、`save`、`iap`、`community` 已从内存实现迁移到数据库

### 2. 统一 JWT 鉴权第一阶段

- `JwtService` 已完成真实 Bearer JWT 签发与验签
- `AuthWebMvcConfig` 已统一保护需登录接口
- `CurrentUserContext` 已为 `auth / launcher / save / iap / community` 提供当前用户注入

### 3. 钱包与支付账本闭环

- `mini_purchase_order` 已负责订单持久化
- `IapService` 已在支付事务内锁定订单与钱包余额
- 支付成功后会扣减 `mini_user.wallet_balance_fen`
- `mini_wallet_ledger` 已写入 `IAP_PAY` 流水，并通过 `order_no` 关联订单
- 重复支付会返回 `ORDER_ALREADY_PAID`
- 余额不足会返回 `INSUFFICIENT_WALLET_BALANCE`

### 4. 测试验证

- embedded Postgres + Flyway 全链路测试已通过
- 当前后端测试总数已扩展到 `23` 个
- 新增验证覆盖了订单支付、余额扣减、账本落库、重复支付幂等与余额不足保护
- H5 浏览器模式已完成后端直连改造，`manifestUrl` 会自动解析为后端绝对地址，浏览器预检也已放行

## 进行中

### 5. 文件对象持久化

目标是让 `box-file` 当前的 manifest / version / assets 不再依赖硬编码描述，而是由 `mini_file_object` 元数据支撑。

#### 需要完成的事情

- 设计 `mini_file_object` 的查询与装配层
- 建立 manifest、version、asset 与文件对象的映射关系
- 保持当前 H5 启动 URL、壳页与资源加载协议兼容

#### 验收标准

- 文件接口能稳定从数据库或统一元数据层返回
- H5 启动链路无回归

### 6. 认证体系增强

目标是在当前 Bearer JWT 已接通的基础上，补齐刷新机制、失效策略与密钥治理。

#### 需要完成的事情

- 明确 token 过期、失效与登出场景
- 评估并补齐 refresh token 方案
- 收敛受保护接口的错误码与客户端失效处理方式

#### 验收标准

- 所有需登录接口行为一致
- 客户端对登录失效有稳定、可预期的处理

## 未完成

### 7. H5 本地缓存启动

目标是从“远程 H5 壳页启动”继续演进到“本地 H5 包缓存启动”。

#### 需要完成的事情

- H5 资源包下载与本地缓存
- 版本校验、资源更新与回退策略
- Flutter 容器与后端资源接口联调

### 8. 管理和统计能力

这部分放在前两项稳定后再推进，当前不作为第一批阻塞任务。

#### 可能内容

- 管理后台
- 统计报表
- 审计记录
- 运营配置

## 最近验证记录

- 2026-05-19：已确认 `box-bootstrap` 接入 Flyway 和 PostgreSQL，并开始写入初始化迁移
- 2026-05-20：已完成 `auth/profile`、`launch/save/iap` 第一阶段数据库化
- 2026-05-20：已完成真实 Bearer JWT 第一阶段接入，受保护接口开始按当前用户读写
- 2026-05-20：已通过新增 `V6__seed_community_demo_data.sql` 修复历史迁移误改问题，避免 Flyway checksum mismatch
- 2026-05-20：已补齐 `mini_wallet_ledger` 支付账本闭环，并验证订单、余额与账本链路一致
- 2026-05-20：已验证 `22` 个后端测试通过，Flyway 成功校验并执行到版本 `6`

## 下一个动作

1. 先补 `mini_file_object`
2. 再增强 JWT 刷新 / 失效 / 密钥治理
3. 最后做一次文件、认证、启动链路的全链路联调
