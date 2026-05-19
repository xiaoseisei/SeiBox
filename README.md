# SeiBox / Mini Game Box

## 当前启动链路

- 用户从首页或详情页进入游戏后，先请求 `POST /api/launcher/prepare`
- 后端返回 `shellUrl`、`manifestUrl`、`entryMode`、`cachePolicy`、`mainPackageVersion` 和 `preloadAssets`
- Flutter 启动页先展示壳页会话和资源清单，再打开 WebView
- H5 壳页先拉 manifest，再决定后续资源和玩法加载
- `box-file` 负责 manifest、版本和静态资源的统一出口

Mini Game Box 是一个单机优先的游戏盒子演示项目，当前主线是：

- Spring Boot Maven 多模块后端
- Flutter Android 客户端
- H5 游戏启动器
- 游戏内存档与内购服务
- 统一社区信息流与个人页

## 项目架构

- `projects/mini-game-box/box-backend/`
  - `box-bootstrap`：Spring Boot 启动模块和集成测试入口
  - `box-common`：统一响应体和通用类型
  - `box-auth`：登录、当前用户、个人页数据
  - `box-game`：首页游戏陈列和游戏详情
  - `box-launcher`：启动准备接口
  - `box-save`：存档读写与版本冲突处理
  - `box-iap`：游戏内购订单和支付流程
  - `box-community`：统一社区信息流、详情、评论
  - `box-file`：文件存储抽象预留
  - `box-admin`：管理侧预留
- `projects/mini-game-box/app/`：Flutter Android 客户端壳子、WebView、JS Bridge、登录态和支付结果页
- `projects/mini-game-box/h5-demos/`：H5 演示游戏和共享桥接脚本
- `projects/mini-game-box/docs/`：设计文档、实施计划、阶段记录
- `projects/mini-game-box/docs/mini-game-box-执行总计划.md`：当前唯一执行总计划，已完成、未完成和后续新增计划都写在这里

数据流上，客户端先拉首页游戏列表，点进游戏详情后调用 `POST /api/launcher/prepare`，然后在 WebView 里打开 H5 游戏页面。应用启动后会先 bootstrap 一份登录态，把 token 注入到 `ApiClient` 和 H5 桥接中。H5 侧统一调用 `GameBoxBridgeAPI`，运行在浏览器时走 localStorage mock，运行在 Flutter WebView 时走 `MiniBoxBridge` JavaScriptChannel，再由 Flutter 调用后端或本地兜底仓库。保存冲突时 Flutter 会弹窗确认是否覆盖云存档，支付完成后会打开结果页。社区页和个人页则直接读取后端聚合数据。

## 当前进度

### 已完成

- Maven 多模块单机后端骨架
- `POST /api/auth/login`
- `GET /api/auth/me`
- `GET /api/profile/me`
- `GET /api/games/home`
- `GET /api/games/{gameId}`
- `POST /api/launcher/prepare`
- `POST /api/saves/{gameId}`
- `GET /api/saves/{gameId}`
- `POST /api/iap/order`
- `POST /api/iap/order/{orderNo}/pay`
- `GET /api/posts`
- `GET /api/posts/{postId}`
- `POST /api/posts/{postId}/comments`
- 社区统一信息流与个人页聚合数据结构
- Flutter 四个主 Tab、游戏详情页、启动页与 WebView 容器
- Flutter 烟测已覆盖 `首页`、`社区`、`游戏库`、`我的` 四个主 Tab
- H5 `GameBoxBridgeAPI` 兼容浏览器 mock 与 Flutter WebView 的桥接协议
- 登录态 token 注入、存档冲突提示和支付结果页
- 两个自制 H5 测试游戏已接入到盒子，分别用于验证存档/分享和支付/背包/发货闭环
- 根目录 README 中文化
- 项目文档中的 Java 版本统一到 `21`

### 进行中

- Flutter Android 壳子继续补测试和真机验证
- WebView + JS Bridge 已接通登录态 token、存档冲突提示和支付结果页，后续继续补真机验证
- 后端 demo 数据后续替换为数据库持久化

## 使用方式

### 环境

- Java 21
- Maven 3.9+
- PostgreSQL / Redis 预留
- Flutter Android SDK 待恢复后启用

### 启动后端

```powershell
mvn -f E:\claude\project\SeiBox\projects\mini-game-box\box-backend\pom.xml -pl box-bootstrap -am test
```

如果要直接启动应用，在 `box-bootstrap` 模块里运行 `MiniBoxApplication`。

### API 示例

- `POST /api/auth/login`
- `GET /api/auth/me`
- `GET /api/profile/me`
- `GET /api/games/home`
- `GET /api/games/{gameId}`
- `POST /api/launcher/prepare`
- `POST /api/saves/{gameId}`
- `GET /api/saves/{gameId}`
- `POST /api/iap/order`
- `POST /api/iap/order/{orderNo}/pay`
- `GET /api/posts`
- `GET /api/posts/{postId}`
- `POST /api/posts/{postId}/comments`

### H5 桥接

- 浏览器调试时，H5 资源直接使用 `projects/mini-game-box/h5-demos/shared/game-box-bridge.js`
- Flutter WebView 中，H5 先发消息到 `MiniBoxBridge`，再由 `GameBoxBridgeNativeComplete` 回传 Promise 结果
- 当前已支持 `getToken`、`loadProgress`、`saveProgress`、`createPurchaseOrder`、`pay`、`deliver`、`getInventory`、`addToInventory` 和 `shareToCommunity`
- 登录态会从 Flutter 侧注入到请求头和桥接层，保存冲突会弹出确认框，支付结果会进入独立结果页

### H5 测试游戏启动

- `像素冒险`：`/h5/clicker-game/index.html`
  - 主要覆盖 `getToken`、`loadProgress`、`saveProgress`、`shareToCommunity`
  - 适合验证启动后立刻进入点击、自动存档和分享闭环
- `星际守望`：`/h5/shop-game/index.html`
  - 主要覆盖 `getToken`、`loadProgress`、`saveProgress`、`getInventory`、`createPurchaseOrder`、`pay`、`deliver`、`addToInventory`、`shareToCommunity`
  - 适合验证支付、发货、背包刷新和装备状态回收
- 后端会把项目内 `h5-demos/` 映射成 `/h5/**`，因此这两个页面既可以从 Flutter WebView 启动，也可以直接用浏览器打开做独立调试
- 浏览器独立调试时，`GameBoxBridgeAPI` 会自动降级为 mock 实现，方便先验证页面和桥接调用顺序

## 后续优化

- 把当前内存态 demo 数据替换成 PostgreSQL 持久化
- 给 `auth/me` 和 `profile/me` 接入真实登录态
- 给社区补发帖、点赞、搜索、分页
- 给启动器补本地 H5 包缓存和增量更新
- 给文件模块补本地目录和 MinIO 双实现
- 给客户端补 Flutter 页面和 WebView/Bridge 集成
## Web 启动补充
- `projects/mini-game-box/app` 现在同时支持移动端和 Web 端启动游戏。
- Web 端不再依赖原生 WebView，而是通过 `iframe` 直接承载 H5 页面，避免 `webview_flutter` 在浏览器平台缺少原生实现的问题。
- 启动命令建议使用 `flutter run -d chrome`；如果只是验证构建链路，也可以使用 `flutter build web --debug`。
- 已验证命令：`flutter analyze`、`flutter test`、`flutter build web --debug`。
- Web 默认把启动地址指向 `http://127.0.0.1:8080`，并默认走 demo 数据，浏览器里就能直接跑通“点启动 -> 进入游戏”的链路。
## 实机连通说明

如果你在真机上看到 `127.0.0.1 拒绝了我们的连接请求`，通常不是后端没起，而是地址指向了手机自己。

- Android 模拟器默认使用 `http://10.0.2.2:8080`
- Android 真机如果执行了 `adb reverse tcp:8080 tcp:8080`，可以使用 `http://127.0.0.1:8080`
- Android 真机如果没有做端口反向映射，就要改成电脑局域网 IP，例如 `http://192.168.1.10:8080`
- 启动器页面现在会直接显示当前后端地址，方便你在进入 WebView 前确认连线对象

建议的排查顺序：

1. 先看启动器页面上的 `当前后端地址`
2. 再确认后端是否真的在 `8080` 端口监听
3. 最后确认手机和电脑是否在同一个网络，或是否已经成功执行 `adb reverse`
