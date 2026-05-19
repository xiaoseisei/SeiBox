# Mini Game Box Flutter 骨架

这是 `mini-game-box` 的 Flutter Android 客户端骨架。

## 当前内容

- 四个主 Tab：`首页`、`社区`、`游戏库`、`我的`
- 登录态 bootstrap 和 token 注入
- 游戏详情页
- 启动准备页
- H5 WebView 承载页和 `MiniBoxBridge` 桥接适配
- 存档冲突提示和支付结果页
- 社区信息流与评论详情页
- 个人页与最近使用记录
- `dio` 网络层
- `flutter_riverpod` 状态注入
- `webview_flutter` 游戏承载页

## 说明

- 当前先用骨架和后端契约对齐
- 等 Flutter 环境恢复后，再执行 `flutter create` / `flutter run` 做平台层验证
- 默认后端地址为 `http://10.0.2.2:8080`
## Web 启动补充
- Flutter Web 现在可直接启动 Mini Game Box，网页端采用 iframe 承载 H5 游戏。
- 如果你要在浏览器里验证启动链路，优先执行 `flutter run -d chrome`。
- 当前 H5 页面依旧沿用 `GameBoxBridgeAPI`，浏览器环境下会自动降级为 mock bridge，保存、分享、背包和支付流程都能继续跑通。
- 网页模式默认把资源地址指向 `http://127.0.0.1:8080`，并默认使用 demo 数据，避免浏览器环境直接命中 Android 模拟器地址或远程 API 跨域问题。
