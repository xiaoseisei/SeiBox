# Mini Game Box —— MVP 设计文档

> **定位**：一个 4399 风格游戏发现首页 + 小黑盒风格综合社区 + H5 游戏启动器 + 游戏内购服务的单机可部署游戏盒子
> **架构**：Spring Boot Maven 多模块单体 + Flutter Android 客户端 + PostgreSQL + Redis + 本地文件存储（预留 MinIO） + Docker Compose 部署
> **编写时间**：2026-05-17

> **补充**：H5 浏览器模式已统一直连后端 API，`manifestUrl` 会解析为后端绝对地址，避免 `file://` 相对路径导致的资源失效。

---

## 一、产品定义

### 1.1 一句话描述

Mini Game Box 是一个支持 H5 游戏启动、存档、内购和综合社区的单机部署游戏启动器。

### 1.2 核心卖点

| 卖点 | 说明 |
|------|------|
| **Java 后端深度** | 继承 trading-system 的支付、幂等、对账、单体分模块工程化能力，全链路可演示 |
| **完整产品体验** | Flutter App + 管理后台 + 游戏启动器 + 社区，闭环可演示 |
| **H5 启动器 + JS Bridge** | WebView 容器 + JS Bridge + H5 Demo 游戏，能真实跑通启动、存档、内购 |

### 1.3 用户故事

> 用户打开盒子 → 浏览游戏 → 点开 H5 游戏 → 游戏内购买道具 → 保存进度 → 在游戏库继续 → 社区发帖 → 管理后台查看数据

### 1.4 四个主界面

| Tab | 功能 | 参考风格 |
|-----|------|---------|
| **首页** | 游戏陈列、分类、搜索、标签分区 | 4399 游戏盒 |
| **社区** | 综合信息流、帖子带游戏标签/普通标签 | 小黑盒 |
| **游戏库** | 最近玩过、收藏、继续游戏、缓存信息 | Steam 库 |
| **我的** | 账号、余额、内购记录、存档、设置 | — |

---

## 二、关键取舍

### 2.1 当前阶段已确认

1. 架构采用 Maven 多模块单体后端，不拆微服务
2. 客户端直接采用 Flutter Android App，不先做 Web 版
3. 游戏启动第一阶段采用远程 H5 启动，第二阶段再补本地 H5 包缓存启动
4. 首页采用 4399 游戏盒风格，强调高密度游戏陈列与快速浏览
5. 社区采用小黑盒式综合信息流，不按单个游戏拆独立社区
6. 社区帖子支持单图和多图，帖子可挂游戏标签或普通标签
7. 交易系统调整为游戏内购服务，不做独立交易行
8. 文件存储第一版采用本地目录，保留 MinIO 存储接口抽象
9. 第一版 Android 优先，不要求 iOS 真机验证

### 2.2 MVP 范围外

1. 分布式微服务拆分
2. VirtualApp APK 沙箱
3. WebRTC 云流化
4. 完整 CRDT 冲突同步
5. 实时多人协作
6. 语音房、直播、私信
7. 复杂推荐系统
8. 多支付渠道对接

---

## 三、技术架构

### 3.1 整体架构图

```text
┌──────────────────────────────────────────────────────────────┐
│                    Flutter App (Android)                     │
│                                                              │
│  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────────┐    │
│  │   首页    │ │   社区    │ │  游戏库   │ │    我的       │    │
│  │(4399风格) │ │(小黑盒风格)│ │(Steam风格)│ │              │    │
│  └──────────┘ └──────────┘ └──────────┘ └──────────────┘    │
│                         │                                    │
│  ┌──────────────────────────────────────────────────────┐   │
│  │           WebView 容器 (H5 游戏运行环境)              │   │
│  │           JS Bridge ←→ Flutter ←→ 后端               │   │
│  └──────────────────────────────────────────────────────┘   │
└───────────────────────────┬──────────────────────────────────┘
                            │ REST + WebSocket
┌───────────────────────────▼──────────────────────────────────┐
│            Spring Boot Maven 多模块单体 (Java 21)           │          
│                                                              │
│  auth │ game │ launcher │ save │ iap │ community │ file │ admin
└───────────────────────────┬──────────────────────────────────┘
                            │
┌───────────────────────────▼──────────────────────────────────┐
│              Docker Compose 基础设施                         │
│              PostgreSQL + Redis + Local Storage              │
│              第二阶段预留 MinIO 替换入口                     │
└──────────────────────────────────────────────────────────────┘
```

### 3.2 技术栈

| 层面 | 技术 | 选型理由 |
|------|------|---------|
| **后端** | Spring Boot 3.x + Java 21 | 岗位核心技能，继承 trading-system 经验 |
| **ORM** | MyBatis-Plus 3.5.x | 沿用现有经验 |
| **数据库** | PostgreSQL | JSON 字段灵活存储游戏配置、标签、截图、存档 |
| **缓存** | Redis | 会话、热榜、幂等键、临时状态 |
| **文件存储** | 本地文件目录 | 单机部署简单，便于演示 |
| **存储扩展** | MinIO | 通过接口抽象预留，后续替换 |
| **实时通信** | WebSocket | 存档通知、社区通知，第一版不强依赖 STOMP |
| **客户端** | Flutter 3.x (Dart) | Android/iOS 代码通用，当前优先 Android |
| **游戏容器** | webview_flutter | H5 游戏 WebView 加载 |
| **部署** | Docker Compose | 单机一键部署 |

### 3.3 为什么不拆微服务

1. 当前阶段只有你自己演示，无需弹性伸缩
2. 单体项目分模块开发，边界清晰，后续再拆服务也顺
3. Docker Compose 单机部署成本最低，最适合作品展示
4. 先跑通全链路，再谈分布式

---

## 四、模块设计

### 4.1 后端模块

第一阶段采用 **Maven 多模块单体**：

1. 代码按业务模块拆分，边界清晰
2. 运行时仍然只打成一个 Spring Boot 应用统一部署
3. 后续如果要拆成微服务，模块边界已经提前准备好

```text
box-backend/
├── pom.xml                      # 父 POM
├── box-bootstrap/               # 启动模块，聚合全部业务模块
├── box-common/                  # 统一响应、JWT、异常处理、幂等工具
├── box-auth/                    # 注册、登录、当前用户
├── box-game/                    # 游戏目录、标签、首页分区、详情
├── box-launcher/                # 启动会话、资源元数据、游戏库
├── box-save/                    # 存档读写、版本控制、通知推送
├── box-iap/                     # SKU、订单、钱包、消费记录、发货
├── box-community/               # 帖子、评论、点赞、标签、热度排序
├── box-file/                    # 文件上传、下载、存储抽象
└── box-admin/                   # 游戏管理、帖子管理、用户管理、看板
```

### 4.2 模块对比：trading-system → mini-game-box

| trading-system 模块 | mini-game-box 对应 | 变化 |
|---------------------|-------------------|------|
| user | auth | 直接复用思路，加头像和昵称字段 |
| item | 不再需要 | 游戏盒子不做道具交易市场 |
| order | iap | 业务从"用户间交易"改为"游戏内购" |
| payment | iap.wallet | 保留钱包与扣减逻辑，第一版不做多渠道模拟 |
| tcc | 暂不引入 | MVP 先不做复杂库存扣减 |
| mq | 移除 | 单体架构不需要 MQ |
| idempotent | common | 直接复用 @Idempotent 思路 |
| reconciliation | iap | 内购订单与钱包流水对账 |
| distribution | launcher | 简化成启动会话、资源元数据、后续缓存升级 |
| monitor | admin | 用数据看板替代复杂监控 |
| — | game | 新增：游戏目录与首页分区 |
| — | save | 新增：存档服务 |
| — | community | 新增：综合社区信息流 |
| — | file | 新增：本地文件服务 + MinIO 抽象 |

### 4.3 数据迁移原则

`trading-system` 的内容不会被一比一搬运到 `mini-game-box`，而是按游戏盒子的业务域重新命名和分表。

1. 数据库先采用 PostgreSQL，迁移脚本统一交给 Flyway 管理。
2. 核心业务表使用 `mini_` 前缀，避免和其他学习项目或临时脚本冲突。
3. 主数据优先使用规范化关系表，列表型展示字段先用 `text` 保存序列化内容，等查询场景稳定后再拆成独立子表。
4. `auth`、`game`、`launcher`、`save`、`iap`、`community`、`file` 是第一批要迁移的业务域。
5. `order`、`payment`、`distribution`、`reconciliation`、`idempotent` 这些 trading-system 能力只保留对盒子有价值的思路，不保留原始模块边界。

### 4.4 第一阶段数据库表类型

| 业务域 | 表类型 | 说明 |
|--------|--------|------|
| `auth` | 账号表、用户资料表、登录会话表 | 直接支撑登录态、个人页和 token 生命周期 |
| `game` | 游戏主表、首页分区表、分区关联表 | 支撑首页陈列、详情页和推荐流 |
| `launcher` | 启动版本表、启动会话表 | 支撑 `POST /api/launcher/prepare` 和壳页展示 |
| `save` | 存档快照表、冲突记录表 | 支撑 `saveVersion`、冲突确认和历史回看 |
| `iap` | SKU 表、订单表、支付记录表、钱包表、钱包流水表 | 支撑内购、支付结果和余额展示 |
| `community` | 帖子表、评论表 | 支撑信息流、详情和评论发送 |
| `file` | 文件对象表 | 支撑本地存储和后续 MinIO 抽象 |

### 4.5 迁移顺序

1. 先把数据库基础设施和核心 schema 定住。
2. 再把账号、个人页和登录态接到数据库。
3. 再把游戏目录、首页分区和启动会话接到数据库。
4. 再把存档、内购、支付结果和社区信息流接到数据库。
5. 最后再考虑管理、审计、统计和更细的历史记录表。

### 4.3 Flutter 客户端模块

```text
app/lib/
├── app/                       # 入口、路由、壳层
├── core/
│   ├── network/               # Dio 客户端、接口定义
│   ├── auth/                  # 登录态管理、Token 存储
│   └── theme/                 # 主题
├── features/
│   ├── home/                  # 首页：搜索、Banner、分类、游戏分区、详情页
│   ├── community/             # 社区：信息流、发帖、详情、评论
│   ├── library/               # 游戏库：最近玩过、收藏、继续游戏
│   ├── profile/               # 我的：余额、订单、设置、我的帖子
│   ├── webview/               # 游戏容器：WebView、JS Bridge
│   └── launcher/              # 启动加载页、资源准备页
└── widgets/                   # 公共组件
```

第一版不把 WebSocket 客户端、复杂缓存管理写死为必须项，按闭环逐步加。

---

## 五、游戏启动方案

### 5.1 第一阶段：远程 H5 启动

第一阶段优先跑通完整闭环，不把时间耗在本地资源管理细节上。

流程：

1. 用户在详情页点击「启动游戏」
2. App 请求后端创建启动会话
3. App 显示加载页
4. WebView 打开后端提供的 H5 游戏地址
5. WebView 注入 JS Bridge
6. H5 游戏通过 Bridge 调用登录、存档、内购接口

优点：

1. 实现最快
2. 最容易跑通登录、存档、内购
3. 适合 MVP 演示

限制：

1. 更像远程打开游戏
2. 还不像真正的本地启动器

### 5.2 第二阶段：本地 H5 包缓存启动

第二阶段再补成更像启动器的体验。

流程：

1. 首次启动时下载 H5 资源包
2. 校验 MD5
3. 解压到本地目录
4. WebView 加载本地入口页
5. 再次启动优先走本地缓存
6. 检测版本后决定全量或增量更新

### 5.3 第一阶段启动流程

```text
用户点击游戏
    ↓
游戏详情页点击「启动游戏」
    ↓
POST /api/launcher/prepare
    ↓
返回 launchUrl / sessionId / 资源元数据
    ↓
Flutter 显示加载页
    ↓
打开 WebView 远程 H5 页面
    ↓
注入 JS Bridge
    ↓
游戏运行，期间可调用存档和内购接口
```

### 5.4 `launcher.prepare` 响应契约

第一阶段需要把启动会话接口的返回结构明确下来，避免 Flutter、WebView 和后端各自猜字段。

建议响应：

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "gameId": 1,
    "sessionId": "launch-uuid",
    "launchUrl": "http://10.0.2.2:8080/h5/pixel-adventure/index.html",
    "version": "1.0.0",
    "startupMode": "remote",
    "resource": {
      "resourceId": 101,
      "packageUrl": null,
      "md5": null,
      "sizeBytes": null
    }
  }
}
```

字段约定：

1. `startupMode` 第一阶段固定为 `remote`
2. `sessionId` 用于记录本次启动会话与日志
3. `version` 用于后续对接本地缓存升级
4. `resource` 第一阶段允许为空字段占位，第二阶段启用 `packageUrl/md5/sizeBytes`

### 5.5 第二阶段本地缓存流程

```text
用户点击游戏
    ↓
检查本地缓存
    ├─ 无缓存：下载资源包 → 校验 → 解压 → 本地启动
    └─ 有缓存：校验版本 → 必要时更新 → 本地启动
```

---

## 六、存档与内购

### 6.1 存档方案

第一阶段采用：

1. `save_version` — 版本号，每次保存递增
2. `updated_at` — 最后更新时间
3. `device_id` — 保存设备
4. `payload JSON` — 游戏存档数据

冲突策略采用 LWW + 版本号控制，不上完整 CRDT。

第一阶段边界说明：

1. 只支持“顺序切换设备继续玩”，不支持两台设备同时在线并同时写同一份存档
2. 如果服务端检测到客户端的 `save_version` 落后，则拒绝覆盖并返回最新服务端存档
3. Flutter 收到“版本落后”后，只提示用户“检测到较新的云存档，是否加载”，不自动合并
4. 双端同时写入属于第二阶段以后再处理的问题，第一阶段明确不承诺解决

第二阶段可补：

1. 存档变更通知
2. 用户确认是否拉取较新的存档
3. 冲突日志记录

### 6.2 游戏内购方案

"交易系统"在本项目里定义为游戏内购服务。

支持能力：

1. SKU 列表查询
2. 创建内购订单
3. 钱包余额支付
4. 模拟充值
5. 发货记录
6. 消费记录查询

建议 Bridge 接口：

```typescript
interface GameBoxBridge {
  getToken(): Promise<string>;
  loadSave(gameId: string): Promise<string | null>;
  saveProgress(gameId: string, payload: string): Promise<void>;
  listSkus(gameId: string): Promise<SkuItem[]>;
  createPurchaseOrder(gameId: string, skuId: string): Promise<PurchaseOrder>;
  payOrder(orderId: string): Promise<PayResult>;
  getWalletBalance(): Promise<number>;
}
```

当前实现里，H5 统一通过 `GameBoxBridgeAPI` 调用桥接层：

1. 浏览器环境使用 localStorage mock，方便脱离 Flutter 独立调试
2. Flutter WebView 环境使用 `MiniBoxBridge` JavaScriptChannel
3. Flutter 侧通过 `requestId` 和 `GameBoxBridgeNativeComplete` 回传 Promise 结果
4. 已接通的动作包括 `getToken`、`loadProgress`、`saveProgress`、`createPurchaseOrder`、`pay`、`deliver`、`getInventory`、`addToInventory`、`shareToCommunity`
5. Flutter 会在应用启动时注入登录态 token，并把它同时用于 HTTP 请求头和 H5 桥接
6. 存档冲突时会弹出确认框，支付完成后会打开独立结果页

当前后端已经落地的第一版支付闭环如下：

1. `POST /api/iap/order` 创建 `mini_purchase_order`
2. `POST /api/iap/order/{orderNo}/pay` 在事务内锁定订单与用户钱包余额
3. 支付成功后扣减 `mini_user.wallet_balance_fen`
4. 同步写入 `mini_wallet_ledger`，通过 `order_no` 关联订单与账本
5. 重复支付返回 `ORDER_ALREADY_PAID`，余额不足返回 `INSUFFICIENT_WALLET_BALANCE`

Bridge 返回协议建议统一为：

```typescript
type BridgeSuccess<T> = {
  success: true;
  data: T;
};

type BridgeFailure = {
  success: false;
  error: {
    code: string;
    message: string;
    retryable: boolean;
  };
};

type BridgeResult<T> = BridgeSuccess<T> | BridgeFailure;
```

错误码约定建议：

1. `UNAUTHORIZED`：登录态失效
2. `SAVE_VERSION_CONFLICT`：存档版本落后
3. `INSUFFICIENT_BALANCE`：余额不足
4. `ORDER_ALREADY_PAID`：订单已支付
5. `BRIDGE_NOT_READY`：WebView Bridge 尚未注入完成
6. `NETWORK_ERROR`：网络或后端调用失败

---

## 七、数据与存储

### 7.1 数据库

第一阶段统一使用 PostgreSQL。

原因：

1. JSON 字段灵活
2. 后续做标签、截图、存档方便
3. 与项目整体方向一致

### 7.2 Redis

Redis 用于：

1. 登录态与会话
2. 热门游戏缓存
3. 社区热榜缓存
4. 启动会话临时状态
5. 内购幂等控制

### 7.3 文件存储

第一阶段使用本地目录：

```text
storage/
├── games/
├── community/
├── avatars/
└── temp/
```

抽象接口：

```java
public interface StorageService {
    StoredFile upload(MultipartFile file, StorageScene scene);
    Resource load(String objectKey);
    void delete(String objectKey);
}
```

实现顺序：

1. `LocalStorageService`
2. `MinioStorageService`

MinIO 是后续替换方案，不是第一阶段必选依赖。

### 7.4 故障与降级策略

第一阶段不是所有组件都必须“高可用”，但必须明确挂了以后系统怎么表现。

| 组件 | 故障模式 | 系统表现 | 第一阶段兜底策略 |
|------|---------|---------|------------------|
| PostgreSQL | 不可用/连接失败 | 登录、游戏目录、帖子、订单均不可用 | 直接失败并提示“服务暂时不可用”，不做本地伪成功 |
| Redis | 不可用 | 热榜、会话缓存、幂等键失效 | 回退数据库直查；热榜退化为普通列表；支付接口保留数据库唯一约束兜底 |
| 本地文件目录 | 写入失败/无权限 | 图片上传失败，第二阶段缓存启动失败 | 返回明确错误；社区发帖允许无图继续；缓存启动回退远程模式 |
| WebView / JS Bridge | 注入失败 | 游戏能打开，但无法登录、存档、内购 | 游戏容器页显示“桥接未就绪”，禁止展示内购入口并允许退出重试 |
| H5 资源页 | 404/加载失败 | 启动器主流程中断 | 启动页展示失败状态与重试按钮，记录 `sessionId` 便于排查 |

第一阶段约束：

1. 不允许在依赖失败时默默吞错后继续扣款或继续保存
2. 任何涉及订单和存档的失败都必须返回可见错误
3. 远程 H5 启动失败时，优先保证“可重试”和“可定位”，而不是自动做复杂补偿

---

## 八、API 设计

### 8.1 认证

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/auth/register` | 注册 |
| POST | `/api/auth/login` | 登录，返回 JWT |
| GET | `/api/auth/me` | 当前登录态对应的轻量用户信息 |

### 8.2 游戏目录

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/games/home` | 首页分区与推荐数据 |
| GET | `/api/games/{id}` | 游戏详情 |
| GET | `/api/games/search` | 搜索 |

### 8.3 启动器

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/launcher/prepare` | 准备启动，返回 launchUrl 与资源元数据 |
| GET | `/api/launcher/library` | 游戏库 |
| GET | `/api/launcher/package/{gameId}` | 第二阶段：资源包信息 |

`POST /api/launcher/prepare` 第一阶段最小返回字段：

1. `gameId`
2. `sessionId`
3. `launchUrl`
4. `version`
5. `startupMode`

### 8.4 存档

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/saves/{gameId}` | 读取存档 |
| POST | `/api/saves/{gameId}` | 保存存档 |
| GET | `/api/saves/{gameId}/history` | 第二阶段：存档历史 |
| WS | `/ws/saves` | 第二阶段：存档通知 |

### 8.5 游戏内购

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/iap/skus/{gameId}` | 查询 SKU |
| POST | `/api/iap/order` | 创建内购订单 |
| POST | `/api/iap/order/{orderNo}/pay` | 支付订单 |
| GET | `/api/iap/orders` | 我的内购记录 |
| GET | `/api/iap/wallet` | 钱包余额 |
| POST | `/api/iap/wallet/charge` | 模拟充值 |

`POST /api/iap/order/{orderNo}/pay` 的第一阶段约束：

1. 只能由已登录用户调用
2. 订单只能成功支付一次
3. 余额不足时不允许把订单改成 `PAID`
4. 订单状态、余额扣减和 `mini_wallet_ledger` 写入必须在同一事务里完成

### 8.6 个人页

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/profile/me` | 个人页聚合信息：昵称、余额、最近订单、统计数据 |

说明：

1. `auth/me` 负责轻量登录态查询
2. `profile/me` 负责“我的”页面展示所需的聚合数据

### 8.7 社区

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/posts` | 信息流 |
| GET | `/api/posts/{id}` | 帖子详情 |
| POST | `/api/posts` | 发帖 |
| POST | `/api/posts/{id}/like` | 点赞 |
| GET | `/api/posts/{id}/comments` | 评论列表 |
| POST | `/api/posts/{id}/comments` | 评论 |

### 8.8 文件

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/file/upload` | 上传文件 |
| GET | `/api/file/{key}` | 获取文件 |

### 8.9 管理后台

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/admin/dashboard` | 数据看板 |
| GET | `/api/admin/games` | 游戏管理 |
| POST | `/api/admin/games` | 上架游戏 |
| PUT | `/api/admin/games/{id}` | 编辑游戏 |
| DELETE | `/api/admin/games/{id}` | 下架游戏 |
| GET | `/api/admin/posts` | 帖子管理 |
| DELETE | `/api/admin/posts/{id}` | 删除帖子 |
| GET | `/api/admin/users` | 用户管理 |

---

## 九、项目目录结构

```text
mini-game-box/
├── box-backend/                # Spring Boot Maven 多模块单体
├── app/                        # Flutter 客户端
├── admin-web/                  # 管理后台，后续可实现
├── h5-demos/                   # H5 演示游戏
├── storage/                    # 本地文件目录
├── docs/                       # 文档
└── docker-compose.yml          # PostgreSQL + Redis + box-backend
```

---

## 十、MVP 验收闭环

### 10.1 演示 Demo 游戏

建议 1~2 个 H5 Demo：

| 游戏 | 演示重点 | 技术点 |
|------|---------|--------|
| **像素冒险** | 存档演示 | 关卡、金币、保存、读取 |
| **星际守望** | 内购演示 | SKU、钱包扣减、发货、消费记录 |

### 10.2 完整验收流程

```text
1. 注册登录
2. 浏览首页
3. 进入游戏详情页
4. 点击启动远程 H5 游戏
5. 在游戏内购买道具
6. 自动或手动保存进度
7. 回到游戏库继续游戏
8. 在社区发一条带图片和标签的帖子
9. 在「我的」页面查看余额和消费记录
10. 管理员查看后台数据和内容管理
```

### 10.3 不做什么

- 不拆微服务
- 不做 VirtualApp APK 沙箱
- 不做用户间交易行
- 不做多渠道支付
- 不做 RocketMQ
- 不做 Elasticsearch
- 不做完整 CRDT
- 不做 iOS 验证
- 不做直播、语音房、私信

---

## 十一、实施路线

### Phase 1：远程 H5 启动闭环

完成内容：

1. 后端基础骨架（Maven 多模块 + Docker Compose）
2. Flutter Android 骨架（路由、主题、网络层、登录页）
3. 首页（游戏列表、分区、搜索、卡片）
4. 游戏详情页 + 远程 H5 启动
5. 登录认证
6. 存档读写
7. 内购最小闭环（SKU → 订单 → 钱包支付 → 发货）

### Phase 2：社区与盒子体验增强

完成内容：

1. 综合社区（信息流、发帖、评论、点赞、标签筛选）
2. 多图帖子
3. 游戏库（我的游戏、最近玩过、继续启动）
4. 个人页（余额、订单、消费记录）
5. 存档通知（WebSocket）
6. 管理后台基础功能

### Phase 3：本地缓存启动与部署打磨

完成内容：

1. H5 本地资源缓存
2. MD5 校验
3. 资源版本管理
4. Docker Compose 打包部署
5. README、架构图、演示脚本

---

## 十二、可复用 trading-system 模式清单

| 模式 | 来源 | 新位置 |
|------|------|--------|
| 统一响应 `Result<T>` | `common/Result.java` | `box-common/` |
| JWT 工具 | `common/JwtUtil.java` | `box-common/` |
| 全局异常处理 | `common/GlobalExceptionHandler.java` | `box-common/` |
| 幂等注解与切面 | `idempotent/` | `box-common/` |
| JWT 拦截器 | `config/WebMvcConfig.java` | `box-auth/` |
| 钱包原子扣减 SQL | `payment/wallet/` | `box-iap/` |
| 对账思路 | `reconciliation/` | `box-iap/` |
| 数据初始化器 | `config/DataInitializer.java` | `box-game/` |
| Docker Compose 配置思路 | `docker-compose.yml` | `mini-game-box/` |

---

## 十三、结论

Mini Game Box 的正确起点不是一上来做复杂平台，而是先做一个真的能在 Android 上启动游戏、能逛社区、能完成内购的作品级游戏盒子。

第一阶段的成功标准只有五个：

1. 首页像游戏盒子
2. 社区像内容社区
3. 游戏真的能启动
4. 内购和存档真的能跑通
5. 整体能打包部署并稳定演示

---

*编写时间：2026-05-17*

## 壳页改造补充（2026-05-19）
- 启动链路已从“直达完整 H5 页”切换为“先壳页、再 manifest、再玩法”。
- `POST /api/launcher/prepare` 已新增 `shellUrl`、`manifestUrl`、`entryMode`、`cachePolicy`、`mainPackageVersion`、`mainPackageHash` 和 `preloadAssets`。
- `GET /api/files/games/{gameId}/manifest` 作为资源清单入口，供壳页先行加载。
- Flutter 启动页与 H5 示例页已按壳页先行方式对齐。
