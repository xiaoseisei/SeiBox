# Mini Game Box 项目说明

## 最近更新

- 启动器已经切到“壳页先行”模式，`/api/launcher/prepare` 现在返回 `shellUrl` 和 `manifestUrl`
- Flutter 启动页会先展示壳页会话、主包版本和预热资源，再进入 WebView
- H5 示例页会先拉 manifest，再开放点击、支付和背包闭环
- `box-file` 新增了 manifest、版本和资源出口，后续本地缓存可直接挂在这个模块上

Mini Game Box 是一个以 `Flutter + Spring Boot` 为核心的单机优先游戏盒子项目。当前目标不是先做大而全的平台，而是先把「看见游戏 - 进入详情 - 准备启动 - 打开 H5 - 继续存档/内购」这条链路跑顺，再逐步补齐账号、云存档、支付和社区闭环。

## 当前状态

- Flutter 客户端已经具备四个主 Tab：`首页`、`社区`、`游戏库`、`我的`
- 首页、游戏详情页、启动页、`WebView` 承载页和 `MiniBoxBridge` 已经接通
- 两个自制 H5 测试游戏已接入：`像素冒险` 负责存档/分享，`星际守望` 负责支付/背包/发货
- 后端会把项目内 `h5-demos/` 目录映射成 `/h5/**`，方便直接启动这两个测试游戏
- 这两个 H5 测试游戏目前已经补成“可直接启动”的稳定版，浏览器下会自动走 mock bridge，Flutter WebView 下会走 `MiniBoxBridge`
- 详情页已经补成「封面 + 评分 + 标签 + 启动入口 + 启动链路 + 最近游玩 + 同类推荐」的组合页
- 启动页已经能展示会话信息、资源信息和 WebView 入口
- 个人页已经支持登录态可见、退出登录、重新登录、401 失效恢复提示，并补充了头像、用户 ID 和账号基础信息展示
- 存档冲突提示页、支付结果页、Bridge 回调链路和社区评论发送入口已经存在
- 当前执行总计划在 [`docs/mini-game-box-执行总计划.md`](./docs/mini-game-box-执行总计划.md)

## 架构说明

### 1. 客户端结构

`app/` 目录是 Flutter 客户端，核心分层如下：

- `lib/app.dart`：应用入口，负责挂载主题和 `AppShell`
- `lib/features/shell/`：底部导航壳，管理四个主 Tab
- `lib/features/home/`：首页与游戏详情页
- `lib/features/launcher/`：启动准备页与支付结果页
- `lib/features/webview/`：H5 承载页和 `MiniBoxBridge` 适配层
- `lib/features/library/`：游戏库、最近游玩入口
- `lib/features/profile/`：个人页、登录态和账号信息
- `lib/features/community/`：社区信息流与帖子详情
- `lib/core/repository/`：数据仓库抽象、远程实现、Demo 回退和混合模式
- `lib/core/network/`：`ApiClient` 封装，负责 token 注入和 401 失效处理
- `lib/core/models/`：客户端数据模型，包括游戏、启动、存档、支付、账号等结构

### 2. 后端结构

`box-backend/` 采用 Maven 多模块单体结构，按业务边界拆分：

- `box-bootstrap`：启动模块，聚合所有业务
- `box-common`：通用返回体、异常、幂等等基础能力
- `box-auth`：登录、当前用户、个人资料
- `box-game`：首页分区、游戏详情
- `box-launcher`：启动会话、资源元数据
- `box-save`：存档读写、版本控制、冲突处理
- `box-iap`：SKU、订单、支付、钱包、消费记录
- `box-community`：帖子、评论、点赞、热度
- `box-file`：文件上传和存储抽象
- `box-admin`：管理后台能力预留

### 3. 核心数据流

1. 首页请求 `/api/games/home`，拿到分区与推荐卡片
2. 用户从首页进入游戏详情页，请求 `/api/games/{id}`
3. 详情页读取最近游玩和首页同类推荐，构成更完整的游戏信息面板
4. 点击启动后，启动页请求 `/api/launcher/prepare`
5. 启动页拿到 `launchUrl`、`sessionId` 和资源元数据后，打开 `WebView`
6. `WebView` 注入 `MiniBoxBridge`
7. H5 游戏通过 Bridge 继续调用登录态、存档、内购、发货和社区相关接口
8. 存档和支付的最终结果再回流到 Flutter 的独立结果页和记录页

## 用法说明

### 1. 环境配置

- 后端默认地址：`http://10.0.2.2:8080`
- Flutter 客户端会从 `MINIBOX_API_BASE_URL` 读取后端地址
- `MINIBOX_PREFER_REMOTE=true` 时优先使用远程数据，失败后回退到 Demo 仓库

示例：

```powershell
$env:MINIBOX_API_BASE_URL="http://10.0.2.2:8080"
$env:MINIBOX_PREFER_REMOTE="true"
```

### 2. 启动后端

在 `box-backend/` 下执行：

```powershell
mvn test
mvn -pl box-bootstrap -am spring-boot:run
```

如果你只想先看接口和页面链路，确保 `box-bootstrap` 在 `8080` 端口可用即可。

### 2.1 启动两个 H5 测试游戏

在后端服务可用后，直接打开下面两个地址即可：

- `像素冒险`：`http://127.0.0.1:8080/h5/clicker-game/index.html`
- `星际守望`：`http://127.0.0.1:8080/h5/shop-game/index.html`

这两个页面会自动加载 `projects/mini-game-box/h5-demos/shared/game-box-bridge.js`，浏览器环境下会使用 mock bridge，自测时可以直接完成存档、分享、支付、发货和背包刷新验证。

### 3. 启动 Flutter 客户端

在 `app/` 下执行：

```powershell
flutter pub get
flutter run -d windows
```

如果是 Android 调试，可以使用：

```powershell
flutter run -d android
```

### 4. 常用 API 示例

```http
GET /api/games/home
GET /api/games/1
POST /api/launcher/prepare
Content-Type: application/json

{"gameId":1}

GET /api/profile/me
GET /api/iap/orders
GET /api/saves/1
POST /api/saves/1
Content-Type: application/json

{"saveVersion":1,"deviceId":"android-emulator","payload":"{\"level\":3}"}
```

### 5. 当前页面入口

- 首页：看游戏分区、卡片和详情入口
- 游戏详情页：看介绍、最近游玩、同类推荐和启动链路
- 启动页：看会话、资源和 WebView 入口
- 游戏库：看最近游玩并继续进入详情
- 我的：看登录态、余额、订单和账号信息
- `h5-demos/clicker-game/index.html`：像素冒险测试页
- `h5-demos/shop-game/index.html`：星际守望测试页

## 后续优化项

### 1. 待重构模块

- `profile` 与 `auth` 的状态联动还可以继续收敛
- `game_detail_screen.dart` 未来可以再拆成更独立的组件
- `launcher_screen.dart` 的远程启动与本地缓存启动还可以继续抽象
- `save` 和 `iap` 的历史、回看和恢复动作还需要补成完整列表页

### 2. 性能瓶颈

- 首页和详情页都依赖远程推荐与个人数据时，首屏会受到接口响应影响
- `WebView` 启动仍然是远程 H5，网络波动会直接影响启动体验
- 当前第一阶段还没有本地 H5 包缓存，重复启动时的性能还有提升空间

### 3. 已知限制

- 第一期优先保证 Android 和桌面演示，暂时不把 iOS 真机验证作为目标
- 当前启动链路以远程 H5 为主，本地包缓存仍在后续阶段
- `save` 和 `iap` 已经有闭环基础，但历史记录、回看和恢复动作还没有完全产品化
- 本机终端环境当前没有直接暴露 Flutter SDK，因此我这次没法在这里完整跑 `flutter analyze` / `flutter test`

## 相关文档

- [`docs/mini-game-box-执行总计划.md`](./docs/mini-game-box-执行总计划.md)
- [`docs/mini-game-box-mvp-design.md`](./docs/mini-game-box-mvp-design.md)
- [`docs/游戏盒子-沙箱三端互通技术方案.md`](./docs/游戏盒子-沙箱三端互通技术方案.md)
## Web 启动补充
- `app/` 现在已经生成 `web/` 目录，Flutter Web 可以直接编译。
- 游戏启动页在 Web 端会自动切换为 iframe 承载模式，H5 页面继续沿用 mock bridge，不需要原生 WebView。
- Web 调试建议使用 `flutter run -d chrome`，移动端继续使用 `flutter run -d android`。
- 已验证：`flutter analyze`、`flutter test`、`flutter build web --debug`。
- Web 模式默认资源基址是 `http://127.0.0.1:8080`，这样启动会话拿到的 `launchUrl` 能直接指向本地后端的 H5 页面。
## 实机调试补充

这次 `127.0.0.1` 拒绝连接的根因，通常是把地址指到了手机自己，而不是电脑上的后端。

- 模拟器默认用 `http://10.0.2.2:8080`
- 真机如果已经执行 `adb reverse tcp:8080 tcp:8080`，可以用 `http://127.0.0.1:8080`
- 真机如果没有做 `adb reverse`，就必须改成电脑局域网 IP
- 启动器页面已经展示当前后端地址，便于在进 WebView 前确认实际连线目标

推荐的验证动作：

1. 打开启动器，先确认当前后端地址
2. 再确认后端 `8080` 是否真的启动
3. 如果是实机，优先判断你走的是 `adb reverse` 还是局域网直连
