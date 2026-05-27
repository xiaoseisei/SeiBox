# Flutter 客户端最小闭环设计

## 目标

在 Flutter 客户端实现"浏览→下载→解压→启动游玩"完整闭环，达到**可给他人试用**的完成度。

游戏类型：H5 zip 包，解压后通过本地 HTTP 服务器 + WebView 加载运行。

## 现状

| 模块 | 状态 |
|------|------|
| `DownloadManager` | ✅ 断点续传、SHA-256 校验、`.part` 文件管理 |
| `CacheIndex` | ✅ SQLite 缓存索引（game_cache + game_cache_version 表） |
| `GameLauncher` | ✅ 状态机编排（Idle→Checking→Downloading→Verifying→Decompressing→Ready→Loading→Playing） |
| `GameWebViewScreen` | ⚠️ 仅支持远程 URL，不支持本地文件 |
| `HomeScreen` | ❌ 硬编码测试数据 |
| 缓存管理 | ❌ 不存在 |
| Zip 解压 | ❌ Decompressing 阶段是空壳 |

## 改动范围

### 修改文件

| 文件 | 改动 |
|------|------|
| `app/lib/presentation/launcher/game_launcher.dart` | Decompressing 阶段加入真实 zip 解压；Ready 后传递本地路径给 WebView |
| `app/lib/presentation/webview/game_webview_screen.dart` | 支持本地模式（启动 LocalGameServer → 加载本地入口） |
| `app/lib/presentation/home/home_screen.dart` | 从硬编码改为 API 获取游戏列表，增加下拉刷新、缓存入口 |
| `app/lib/domain/model/game_load_state.dart` | 新增错误码常量 |
| `app/lib/core/cache/cache_index.dart` | 新增 `getAllCachedGames`、`deleteGameCache` 查询方法 |

### 新增文件

| 文件 | 职责 |
|------|------|
| `app/lib/core/cache/zip_extractor.dart` | zip 解压 + 进度回调 + 错误处理 |
| `app/lib/core/server/local_game_server.dart` | 轻量本地 HTTP 文件服务器 |
| `app/lib/presentation/cache/cache_management_screen.dart` | 缓存空间查看、单个/全部清除 |
| `app/lib/presentation/home/home_screen_controller.dart` | 首页状态管理 |

### 后端新增

| 接口 | 说明 |
|------|------|
| `GET /api/client/games` | 返回已发布游戏列表，无需认证 |

### 不改动

- `download_manager.dart` — 功能完整
- `cache_index.dart` 表结构 — 已满足需求
- `game_load_state.dart` 状态机结构 — 已覆盖所有阶段
- `api_client.dart` / `game_models.dart` — 已有 resolve 接口和模型
- `ClientStoreController` — 仅新增一个 list 方法，不改现有逻辑

## Zip 解压

### 技术选型

使用 `archive` 包（Dart 原生实现，支持进度回调、跨平台）。

### 流程

```
Verifying 通过 → Decompressing 开始
  → 创建 full/ 子目录
  → 逐文件解压 package.zip → full/
  → 进度回调（已解压文件数/总文件数）
  → 识别入口文件（index.html）
  → Ready（携带 entryPath）
```

### 进度事件

```dart
class ExtractProgress {
  final int extractedFiles;
  final int totalFiles;
  final String currentFile;
  double get progress => totalFiles > 0 ? extractedFiles / totalFiles : 0;
}
```

### 入口文件识别

1. 优先找根目录的 `index.html`
2. 其次找第一层子目录的 `index.html`
3. 都没有 → `PACKAGE_STRUCTURE_ERROR`

### 错误处理

| 场景 | 错误码 | 操作 |
|------|--------|------|
| zip 文件损坏 | `UNZIP_FAILED` | 提示重试 |
| 磁盘空间不足 | `DISK_FULL` | 提示清理 |
| 入口文件缺失 | `PACKAGE_STRUCTURE_ERROR` | 提示联系开发者 |

## 本地 WebView 加载

### 方案

使用 `dart:io` 的 `HttpServer`，在本地随机端口启动静态文件服务，WebView 加载 `http://127.0.0.1:{port}/index.html`。不用 `file://` 协议（规避 CORS/同源限制）。

```
WebView → http://127.0.0.1:9xxx/index.html
    ↓
LocalGameServer（dart:io HttpServer，根目录 = full/）
    ↓
解压后的 H5 文件（index.html, js/, css/, assets/）
```

### 生命周期

- 进入游戏 → 启动服务器 → WebView 加载入口
- 退出游戏 → `dispose()` → 服务器停止

### MIME 映射

确保 `.js`、`.css`、`.html`、`.wasm`、`.json`、图片/音频格式的 Content-Type 正确返回。

## 首页改造

### 数据流

```
HomeScreen → HomeScreenController（Riverpod）
  → ApiClient.getJson('/api/client/games')
  → List<GameSummary>
  → GridView 渲染
```

### 状态覆盖

- 加载中 → 居中 loading
- 错误 → 错误提示 + 重试按钮
- 空列表 → "还没有游戏上线，敬请期待"
- 正常 → 游戏卡片网格

### 交互

- `RefreshIndicator` 下拉刷新
- 点击卡片 → `GameLauncher`
- AppBar 缓存管理入口

## 缓存管理

### 页面布局

- 顶部统计：总占用空间、游戏数
- 游戏列表卡片：名称、版本、占用空间、清除按钮
- 底部：清除全部按钮

### 交互

- 单个清除 → 确认弹窗 → 删除记录 + 磁盘文件
- 全部清除 → 确认弹窗（强调重新下载） → 全部删除
- 删除后即时刷新列表

### 入口

HomeScreen AppBar 缓存图标 → 占用超过 50MB 显示角标。

## 错误处理

### 错误分级

| 级别 | 场景 | 用户提示 | 操作 |
|------|------|---------|------|
| 可重试 | 网络超时、5xx | "网络连接失败，请检查网络后重试" | 重试 |
| 可重试 | SHA-256 校验失败 | "文件校验失败，建议重试" | 重试 |
| 不可重试 | 磁盘空间不足 | "设备存储空间不足，请清理后重试" | 跳转缓存管理 |
| 不可重试 | 包结构异常 | "游戏包格式异常，请联系开发者" | 返回首页 |
| 无需重试 | 游戏已下架 | "该游戏已下架" | 返回首页 |

### 重试策略

- 下载阶段：指数退避重试（2s→4s→8s），最多 3 次（已有）
- 解压/WebView 失败：不自动重试

### 用户体验

- 下载中途切后台 → 不中断
- 下载中途断网 → 保留 `.part`，恢复后继续
- 退出启动器 → 取消下载，清理 `.part`

## 验收标准

1. 首页从服务端加载游戏列表，下拉刷新可用
2. 点击游戏 → 下载进度条 → 解压进度 → 进入 WebView 游戏
3. 下载中断后断点续传恢复
4. SHA-256 校验失败给出明确提示
5. 缓存管理页显示占用空间，可清除
6. 网络异常、磁盘满等场景有中文提示和合理操作入口
