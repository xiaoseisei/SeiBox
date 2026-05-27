# Flutter 客户端最小闭环 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在 Flutter 客户端实现"浏览已发布游戏→下载 H5 zip→解压→本地 WebView 启动游玩"完整闭环，达到可给他人试用的完成度。

**Architecture:** 在现有状态机架构上增量补全。新增 ZipExtractor 处理解压、LocalGameServer 提供本地 HTTP 静态文件服务、GameWebViewScreen 支持本地模式。后端新增一个公开的游戏列表接口。

**Tech Stack:** Flutter 3.x + Dart 3.11.5, Riverpod 2.6, Dio 5.7, webview_flutter 4.10, sqflite 2.3, `archive` package, Spring Boot 3 + JdbcTemplate (后端)

---

## 文件结构

```
app/lib/
├── core/
│   ├── cache/
│   │   ├── cache_index.dart          # [修改] 新增 getAllCachedGames, deleteGameCache
│   │   ├── download_manager.dart     # [不改]
│   │   └── zip_extractor.dart        # [新建] zip 解压 + 进度
│   ├── server/
│   │   └── local_game_server.dart    # [新建] 本地 HTTP 文件服务器
│   ├── di/providers.dart             # [修改] 新增 HomeScreenController provider
│   ├── network/api_client.dart       # [不改]
│   └── config/app_config.dart        # [不改]
├── domain/model/
│   ├── game_load_state.dart          # [修改] 新增错误码常量
│   └── game_models.dart              # [不改]
└── presentation/
    ├── home/
    │   ├── home_screen.dart          # [修改] 接入真实 API
    │   └── home_screen_controller.dart # [新建] Riverpod 状态管理
    ├── launcher/
    │   └── game_launcher.dart        # [修改] 解压 + 本地 WebView
    ├── webview/
    │   └── game_webview_screen.dart  # [修改] 本地模式支持
    └── cache/
        └── cache_management_screen.dart # [新建] 缓存管理页

box-backend/src/main/java/com/seibox/seibox/store/client/
├── ClientStoreController.java        # [修改] 新增 GET /games
├── GameDistributionService.java      # [修改] 新增 listPublishedGames
└── dto/
    └── GameSummaryResponse.java      # [新建] 游戏列表响应 DTO
```

---

### Task 1: 后端 — 新增 GET /api/client/games 接口

**Files:**
- Create: `box-backend/src/main/java/com/seibox/seibox/store/client/dto/GameSummaryResponse.java`
- Modify: `box-backend/src/main/java/com/seibox/seibox/store/client/GameDistributionService.java`
- Modify: `box-backend/src/main/java/com/seibox/seibox/store/client/ClientStoreController.java`

- [ ] **Step 1: 创建 GameSummaryResponse DTO**

```java
package com.seibox.seibox.store.client.dto;

/**
 * 客户端游戏列表响应项。
 *
 * 由 GET /api/client/games 返回，仅包含已发布游戏。
 */
public record GameSummaryResponse(
        Long id,
        String name,
        String description,
        String category,
        String iconUrl,
        String latestVersion,
        long installCount
) {
}
```

- [ ] **Step 2: 在 GameDistributionService 中新增 listPublishedGames 方法**

在 `GameDistributionService.java` 文件末尾（最后一个 `}` 之前）添加：

```java
    /**
     * 查询所有已发布游戏列表，供客户端首页展示。
     *
     * GET /api/client/games
     */
    public java.util.List<com.seibox.seibox.store.client.dto.GameSummaryResponse> listPublishedGames() {
        var rows = jdbc.queryForList(
                """
                SELECT id, name, description, category, icon_url, latest_version, install_count
                FROM mini_game
                WHERE status = 'published'
                ORDER BY updated_at DESC
                """
        );

        java.util.List<com.seibox.seibox.store.client.dto.GameSummaryResponse> result = new java.util.ArrayList<>();
        for (var row : rows) {
            result.add(new com.seibox.seibox.store.client.dto.GameSummaryResponse(
                    ((Number) row.get("id")).longValue(),
                    (String) row.get("name"),
                    (String) row.get("description"),
                    (String) row.get("category"),
                    (String) row.get("icon_url"),
                    (String) row.get("latest_version"),
                    ((Number) row.get("install_count")).longValue()
            ));
        }
        return result;
    }
```

- [ ] **Step 3: 在 ClientStoreController 中新增 listGames 端点**

在 `ClientStoreController.java` 的 `resolveVersion` 方法之后、`downloadPackage` 方法之前添加：

```java
    /**
     * 客户端游戏列表接口。
     *
     * GET /api/client/games
     *
     * 返回所有已发布（status='published'）的游戏，无需认证。
     */
    @GetMapping(
            value = "/games",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<java.util.List<GameSummaryResponse>> listGames() {
        java.util.List<GameSummaryResponse> games = distributionService.listPublishedGames();
        return ApiResponse.ok(games);
    }
```

需要在文件顶部添加 import：

```java
import com.seibox.seibox.store.client.dto.GameSummaryResponse;
```

- [ ] **Step 4: 编译验证**

```bash
cd box-backend && mvn compile -q
```

预期：BUILD SUCCESS

- [ ] **Step 5: 提交**

```bash
git add box-backend/src/main/java/com/seibox/seibox/store/client/dto/GameSummaryResponse.java \
        box-backend/src/main/java/com/seibox/seibox/store/client/GameDistributionService.java \
        box-backend/src/main/java/com/seibox/seibox/store/client/ClientStoreController.java
git commit -m "feat: add GET /api/client/games endpoint for client game list"
```

---

### Task 2: Flutter — 添加依赖与错误码常量

**Files:**
- Modify: `app/pubspec.yaml`
- Modify: `app/lib/domain/model/game_load_state.dart`

- [ ] **Step 1: 添加 archive 依赖**

在 `pubspec.yaml` 的 `dependencies` 块中，`crypto: ^3.0.3` 之后添加：

```yaml
  archive: ^4.0.2
```

- [ ] **Step 2: 安装依赖**

```bash
cd app && flutter pub get
```

预期：退出码 0，无错误输出。

- [ ] **Step 3: 在 game_load_state.dart 中新增错误码常量**

在文件顶部 `sealed class GameLoadState` 之前添加：

```dart
/// 加载错误码常量。
///
/// 页面层根据 code 决定展示什么提示和操作入口，
/// 避免在 UI 层硬编码字符串比对。
class LoadErrorCode {
  LoadErrorCode._();

  static const String networkError = 'NETWORK_ERROR';
  static const String serverError = 'SERVER_ERROR';
  static const String integrityCheckFailed = 'INTEGRITY_CHECK_FAILED';
  static const String diskFull = 'DISK_FULL';
  static const String packageStructureError = 'PACKAGE_STRUCTURE_ERROR';
  static const String gameNotFound = 'GAME_NOT_FOUND';
  static const String unzipFailed = 'UNZIP_FAILED';
  static const String serverStartFailed = 'SERVER_START_FAILED';
}
```

- [ ] **Step 4: 编译验证**

```bash
cd app && flutter analyze lib/domain/model/game_load_state.dart
```

预期：No issues found.

- [ ] **Step 5: 提交**

```bash
git add app/pubspec.yaml app/pubspec.lock app/lib/domain/model/game_load_state.dart
git commit -m "chore: add archive dependency and LoadErrorCode constants"
```

---

### Task 3: Flutter — 创建 ZipExtractor

**Files:**
- Create: `app/lib/core/cache/zip_extractor.dart`

- [ ] **Step 1: 编写 ZipExtractor**

```dart
import 'dart:io';

import 'package:archive/archive.dart';
import 'package:archive/archive_io.dart';
import 'package:path/path.dart' as p;

/// 解压进度事件。
class ExtractProgress {
  final int extractedFiles;
  final int totalFiles;
  final String currentFile;

  const ExtractProgress({
    required this.extractedFiles,
    required this.totalFiles,
    required this.currentFile,
  });

  double get progress => totalFiles > 0 ? extractedFiles / totalFiles : 0;
}

/// Zip 包解压器。
///
/// 职责：
/// 1. 将 zip 解压到目标目录
/// 2. 产出进度事件流
/// 3. 解压完成后定位入口文件（index.html）
class ZipExtractor {
  /// 解压 zip 文件到目标目录。
  ///
  /// [zipPath]：源 zip 文件路径
  /// [targetDir]：解压目标目录（会先清空再写入）
  ///
  /// 产出 [ExtractProgress] 进度事件流。
  Stream<ExtractProgress> extract({
    required String zipPath,
    required String targetDir,
  }) async* {
    final zipFile = File(zipPath);
    if (!await zipFile.exists()) {
      throw FileSystemException('zip 文件不存在', zipPath);
    }

    final bytes = await zipFile.readAsBytes();
    final archive = ZipDecoder().decodeBytes(bytes);

    final totalFiles = archive.files.where((f) => !f.isFile).length;
    // 重新统计：只计算实际文件数
    final actualFiles = archive.files.where((f) => f.isFile).length;
    if (actualFiles == 0) {
      throw ArchiveException('zip 包内没有文件');
    }

    int extracted = 0;

    for (final file in archive.files) {
      if (!file.isFile) {
        continue;
      }

      final outputPath = p.join(targetDir, file.name);
      final outputFile = File(outputPath);

      // 确保父目录存在
      final parentDir = Directory(p.dirname(outputPath));
      if (!await parentDir.exists()) {
        await parentDir.create(recursive: true);
      }

      await outputFile.writeAsBytes(file.content as List<int>);
      extracted++;

      yield ExtractProgress(
        extractedFiles: extracted,
        totalFiles: actualFiles,
        currentFile: file.name,
      );
    }
  }

  /// 在解压目录中定位入口文件。
  ///
  /// 查找策略：
  /// 1. 根目录下的 index.html
  /// 2. 第一层子目录下的 index.html（如 dist/index.html）
  ///
  /// 返回入口文件相对于 [rootDir] 的路径。
  /// 找不到时返回 null。
  Future<String?> findEntryFile(String rootDir) async {
    // 策略 1：根目录
    final rootEntry = File(p.join(rootDir, 'index.html'));
    if (await rootEntry.exists()) {
      return 'index.html';
    }

    // 策略 2：第一层子目录
    final dir = Directory(rootDir);
    await for (final entity in dir.list()) {
      if (entity is Directory) {
        final subEntry = File(p.join(entity.path, 'index.html'));
        if (await subEntry.exists()) {
          return p.join(p.basename(entity.path), 'index.html');
        }
      }
    }

    return null;
  }
}
```

- [ ] **Step 2: 编译验证**

```bash
cd app && flutter analyze lib/core/cache/zip_extractor.dart
```

预期：No issues found.

- [ ] **Step 3: 提交**

```bash
git add app/lib/core/cache/zip_extractor.dart
git commit -m "feat: add ZipExtractor for zip decompression with progress"
```

---

### Task 4: Flutter — 创建 LocalGameServer

**Files:**
- Create: `app/lib/core/server/local_game_server.dart`

- [ ] **Step 1: 编写 LocalGameServer**

```dart
import 'dart:io';

import 'package:path/path.dart' as p;

/// 本地静态文件 HTTP 服务器。
///
/// 用于在客户端本地启动一个轻量 HTTP 服务，
/// 让 WebView 通过 http://127.0.0.1:{port} 加载解压后的 H5 游戏。
///
/// 不用 file:// 协议的原因：
/// - file:// 受 WebView 同源策略严格限制
/// - 跨目录的 JS/CSS 请求会被拦截
/// - Android 各厂商 WebView 对 file:// 的兼容性不一致
class LocalGameServer {
  HttpServer? _server;
  int? _port;

  /// 服务器是否正在运行。
  bool get isRunning => _server != null;

  /// 当前监听端口（仅在启动后有效）。
  int? get port => _port;

  /// MIME 类型映射。
  ///
  /// 仅列出 H5 游戏常见资源类型，其他按二进制流处理。
  static const Map<String, String> _mimeTypes = {
    '.html': 'text/html; charset=utf-8',
    '.htm': 'text/html; charset=utf-8',
    '.js': 'application/javascript; charset=utf-8',
    '.mjs': 'application/javascript; charset=utf-8',
    '.css': 'text/css; charset=utf-8',
    '.json': 'application/json; charset=utf-8',
    '.wasm': 'application/wasm',
    '.png': 'image/png',
    '.jpg': 'image/jpeg',
    '.jpeg': 'image/jpeg',
    '.gif': 'image/gif',
    '.svg': 'image/svg+xml',
    '.ico': 'image/x-icon',
    '.webp': 'image/webp',
    '.mp3': 'audio/mpeg',
    '.wav': 'audio/wav',
    '.ogg': 'audio/ogg',
    '.mp4': 'video/mp4',
    '.webm': 'video/webm',
    '.woff': 'font/woff',
    '.woff2': 'font/woff2',
    '.ttf': 'font/ttf',
    '.txt': 'text/plain; charset=utf-8',
    '.xml': 'application/xml; charset=utf-8',
    '.data': 'application/octet-stream',
    '.mem': 'application/octet-stream',
  };

  /// 启动服务器。
  ///
  /// [rootDir]：静态文件根目录（通常为解压后的 full/ 目录）。
  ///
  /// 返回入口 URL，例如 http://127.0.0.1:54321/index.html
  Future<String> start({required String rootDir}) async {
    if (_server != null) {
      await stop();
    }

    _server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    _port = _server!.port;

    _server!.listen((HttpRequest request) {
      _handleRequest(request, rootDir);
    });

    return 'http://127.0.0.1:$_port/index.html';
  }

  /// 处理单个 HTTP 请求。
  Future<void> _handleRequest(HttpRequest request, String rootDir) async {
    // 防御路径穿越攻击
    final requestedPath = request.uri.path;
    final safePath = requestedPath.replaceAll('..', '').replaceAll('\\', '/');

    final filePath = p.join(rootDir, safePath);
    final file = File(filePath);

    try {
      if (await file.exists()) {
        final ext = p.extension(filePath).toLowerCase();
        request.response.headers.contentType =
            ContentType.parse(_mimeTypes[ext] ?? 'application/octet-stream');
        await file.openRead().pipe(request.response);
      } else {
        // SPA 回退：找不到文件时返回 index.html
        final indexFile = File(p.join(rootDir, 'index.html'));
        if (await indexFile.exists()) {
          request.response.headers.contentType =
              ContentType.parse('text/html; charset=utf-8');
          await indexFile.openRead().pipe(request.response);
        } else {
          request.response.statusCode = 404;
          request.response.write('404 Not Found');
          await request.response.close();
        }
      }
    } catch (e) {
      if (!request.response.isClosed) {
        request.response.statusCode = 500;
        request.response.write('Internal Server Error');
        await request.response.close();
      }
    }
  }

  /// 停止服务器。
  Future<void> stop() async {
    if (_server != null) {
      await _server!.close(force: true);
      _server = null;
      _port = null;
    }
  }
}
```

- [ ] **Step 2: 编译验证**

```bash
cd app && flutter analyze lib/core/server/local_game_server.dart
```

预期：No issues found.

- [ ] **Step 3: 提交**

```bash
git add app/lib/core/server/local_game_server.dart
git commit -m "feat: add LocalGameServer for serving H5 games from local storage"
```

---

### Task 5: Flutter — 扩展 CacheIndex 查询与删除方法

**Files:**
- Modify: `app/lib/core/cache/cache_index.dart`

- [ ] **Step 1: 新增 getAllCachedGames 方法**

在 `CacheIndex` 类的 `close()` 方法之前添加：

```dart
  /// 查询所有已缓存的游戏及其版本信息。
  ///
  /// 返回 List<Map>，每项包含 game_cache 和 game_cache_version 的合并字段。
  Future<List<Map<String, dynamic>>> getAllCachedGames() async {
    final db = await database;

    return db.rawQuery('''
      SELECT
        gc.game_id,
        gc.active_version,
        gc.state,
        gc.local_path,
        gc.total_size_bytes,
        gc.last_accessed,
        gc.display_name,
        gcv.file_size_bytes AS version_file_size
      FROM game_cache gc
      LEFT JOIN game_cache_version gcv
        ON gc.game_id = gcv.game_id AND gc.active_version = gcv.version
      ORDER BY gc.last_accessed DESC
    ''');
  }

  /// 计算所有缓存占用的总磁盘空间（字节）。
  Future<int> getTotalCacheSize() async {
    final games = await getAllCachedGames();
    int total = 0;
    for (final g in games) {
      total += (g['total_size_bytes'] as int?) ?? 0;
    }
    return total;
  }
```

- [ ] **Step 2: 新增 deleteGameCache 方法**

在上一步新增的代码之后、`close()` 之前继续添加：

```dart
  /// 删除某个游戏的全部缓存。
  ///
  /// 包括：
  /// - game_cache 记录
  /// - game_cache_version 所有版本记录
  /// - 磁盘上的版本目录
  Future<void> deleteGameCache(int gameId) async {
    final db = await database;

    // 先查本地路径，用于删除磁盘文件
    final cache = await db.query(
      'game_cache',
      where: 'game_id = ?',
      whereArgs: [gameId],
    );

    String? localPath;
    if (cache.isNotEmpty) {
      localPath = cache.first['local_path'] as String?;
    }

    // 删除数据库记录
    await db.delete('game_cache_version', where: 'game_id = ?', whereArgs: [gameId]);
    await db.delete('game_cache', where: 'game_id = ?', whereArgs: [gameId]);

    // 删除磁盘文件（游戏版本目录的父目录）
    if (localPath != null && localPath.isNotEmpty) {
      final gameDir = Directory(p.dirname(localPath));
      if (await gameDir.exists()) {
        await gameDir.delete(recursive: true);
      }
    }
  }

  /// 清除所有缓存（数据库记录 + 磁盘文件）。
  Future<void> deleteAllCache() async {
    final db = await database;

    // 先收集所有路径
    final all = await db.query('game_cache');
    final dirs = <String>{};
    for (final row in all) {
      final localPath = row['local_path'] as String?;
      if (localPath != null && localPath.isNotEmpty) {
        dirs.add(p.dirname(localPath));
      }
    }

    // 删除所有记录
    await db.delete('game_cache_version');
    await db.delete('game_cache');

    // 删除所有磁盘目录
    for (final dir in dirs) {
      final d = Directory(dir);
      if (await d.exists()) {
        await d.delete(recursive: true);
      }
    }
  }
```

注意：需要在文件顶部确认 `import 'dart:io';` 已存在（`CacheIndex` 的 `_initDb` 已有使用）。如果没有，添加：

```dart
import 'dart:io';
```

- [ ] **Step 3: 编译验证**

```bash
cd app && flutter analyze lib/core/cache/cache_index.dart
```

预期：No issues found.

- [ ] **Step 4: 提交**

```bash
git add app/lib/core/cache/cache_index.dart
git commit -m "feat: add cache query and delete methods to CacheIndex"
```

---

### Task 6: Flutter — 创建 HomeScreenController

**Files:**
- Create: `app/lib/presentation/home/home_screen_controller.dart`
- Modify: `app/lib/core/di/providers.dart`

- [ ] **Step 1: 编写 HomeScreenController**

```dart
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/network/api_client.dart';
import '../../domain/model/game_models.dart';

/// 首页状态。
class HomeScreenState {
  final List<GameSummary> games;
  final bool isLoading;
  final String? errorMessage;
  final bool isRefreshing;

  const HomeScreenState({
    this.games = const [],
    this.isLoading = false,
    this.errorMessage,
    this.isRefreshing = false,
  });

  bool get isEmpty => !isLoading && games.isEmpty && errorMessage == null;

  HomeScreenState copyWith({
    List<GameSummary>? games,
    bool? isLoading,
    String? errorMessage,
    bool? isRefreshing,
  }) {
    return HomeScreenState(
      games: games ?? this.games,
      isLoading: isLoading ?? this.isLoading,
      errorMessage: errorMessage,
      isRefreshing: isRefreshing ?? this.isRefreshing,
    );
  }
}

/// 首页游戏列表控制器。
///
/// 职责：
/// 1. 从后端拉取已发布游戏列表
/// 2. 管理加载/错误/空态
/// 3. 支持下拉刷新
class HomeScreenController extends StateNotifier<HomeScreenState> {
  final ApiClient _apiClient;

  HomeScreenController(this._apiClient) : super(const HomeScreenState(isLoading: true)) {
    loadGames();
  }

  /// 首次加载游戏列表。
  Future<void> loadGames() async {
    state = state.copyWith(isLoading: true, errorMessage: null);

    try {
      final json = await _apiClient.getJson('/api/client/games');
      final data = json['data'];

      if (data is! List) {
        throw StateError('服务端返回的游戏列表格式异常');
      }

      final games = data
          .map((item) => GameSummary.fromJson(item as Map<String, dynamic>))
          .toList();

      state = HomeScreenState(games: games);
    } catch (e) {
      state = state.copyWith(
        isLoading: false,
        errorMessage: e.toString(),
      );
    }
  }

  /// 下拉刷新。
  Future<void> refresh() async {
    state = state.copyWith(isRefreshing: true);

    try {
      final json = await _apiClient.getJson('/api/client/games');
      final data = json['data'];

      if (data is List) {
        final games = data
            .map((item) => GameSummary.fromJson(item as Map<String, dynamic>))
            .toList();

        state = HomeScreenState(games: games);
      } else {
        state = state.copyWith(
          isRefreshing: false,
          errorMessage: '服务端返回的游戏列表格式异常',
        );
      }
    } catch (e) {
      state = state.copyWith(
        isRefreshing: false,
        errorMessage: e.toString(),
      );
    }
  }
}
```

- [ ] **Step 2: 在 providers.dart 中注册 HomeScreenController**

在 `providers.dart` 文件末尾添加：

```dart
final homeScreenControllerProvider =
    StateNotifierProvider<HomeScreenController, HomeScreenState>((ref) {
  final apiClient = ref.watch(apiClientProvider);
  return HomeScreenController(apiClient);
});
```

同时添加 import（文件顶部）：

```dart
import '../../presentation/home/home_screen_controller.dart';
```

- [ ] **Step 3: 编译验证**

```bash
cd app && flutter analyze lib/presentation/home/home_screen_controller.dart lib/core/di/providers.dart
```

预期：No issues found.

- [ ] **Step 4: 提交**

```bash
git add app/lib/presentation/home/home_screen_controller.dart app/lib/core/di/providers.dart
git commit -m "feat: add HomeScreenController with API-backed game list"
```

---

### Task 7: Flutter — 改造 GameWebViewScreen 支持本地模式

**Files:**
- Modify: `app/lib/presentation/webview/game_webview_screen.dart`

- [ ] **Step 1: 重写 GameWebViewScreen**

用以下内容替换整个文件：

```dart
import 'dart:io' show Platform;

import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter/material.dart';
import 'package:webview_flutter/webview_flutter.dart';

import '../../core/server/local_game_server.dart';

/// webview_flutter 各平台支持：
/// - Android / iOS ✅
/// - macOS ✅
/// - Windows / Linux / Web ❌
bool get _canUseEmbeddedWebView {
  if (kIsWeb) return false;
  if (Platform.isWindows || Platform.isLinux) return false;
  return true;
}

/// 游戏 WebView 容器页。
///
/// 支持两种模式：
/// - 本地模式（prod）：localRootDir 非空时，启动 LocalGameServer，WebView 加载本地文件
/// - 远程模式（debug）：localRootDir 为空时，加载远程 URL
class GameWebViewScreen extends StatefulWidget {
  /// 本地游戏资源根目录（解压后的 full/ 目录路径）。
  ///
  /// 非空时启动本地模式。
  final String? localRootDir;

  /// 远程加载时的完整 URL。
  final String? remoteUrl;

  final String gameName;

  const GameWebViewScreen({
    super.key,
    this.localRootDir,
    this.remoteUrl,
    required this.gameName,
  });

  @override
  State<GameWebViewScreen> createState() => _GameWebViewScreenState();
}

class _GameWebViewScreenState extends State<GameWebViewScreen> {
  final LocalGameServer _server = LocalGameServer();
  WebViewController? _controller;
  bool _isLoading = true;
  String? _errorMessage;
  bool _serverReady = false;

  @override
  void initState() {
    super.initState();

    if (!_canUseEmbeddedWebView) {
      _isLoading = false;
      return;
    }

    if (widget.localRootDir != null) {
      _initLocalMode();
    } else if (widget.remoteUrl != null) {
      _initRemoteMode();
    }
  }

  @override
  void dispose() {
    _server.stop();
    super.dispose();
  }

  /// 启动本地 HTTP 服务器，然后加载 WebView。
  Future<void> _initLocalMode() async {
    try {
      final entryUrl = await _server.start(rootDir: widget.localRootDir!);

      if (!mounted) return;

      _controller = WebViewController()
        ..setJavaScriptMode(JavaScriptMode.unrestricted)
        ..setNavigationDelegate(NavigationDelegate(
          onPageStarted: (_) {
            if (mounted) setState(() => _isLoading = true);
          },
          onPageFinished: (_) {
            if (mounted) setState(() => _isLoading = false);
          },
          onWebResourceError: (error) {
            if (mounted) {
              setState(() {
                _isLoading = false;
                _errorMessage = '加载失败: ${error.description}';
              });
            }
          },
        ))
        ..loadRequest(Uri.parse(entryUrl));

      setState(() => _serverReady = true);
    } catch (e) {
      if (mounted) {
        setState(() {
          _isLoading = false;
          _errorMessage = '本地服务启动失败: $e';
        });
      }
    }
  }

  /// 远程模式：直接加载 URL。
  void _initRemoteMode() {
    _controller = WebViewController()
      ..setJavaScriptMode(JavaScriptMode.unrestricted)
      ..setNavigationDelegate(NavigationDelegate(
        onPageStarted: (_) {
          if (mounted) setState(() => _isLoading = true);
        },
        onPageFinished: (_) {
          if (mounted) setState(() => _isLoading = false);
        },
        onWebResourceError: (error) {
          if (mounted) {
            setState(() {
              _isLoading = false;
              _errorMessage = '加载失败: ${error.description}';
            });
          }
        },
      ))
      ..loadRequest(Uri.parse(widget.remoteUrl!));

    setState(() => _serverReady = true);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(widget.gameName)),
      body: _buildBody(),
    );
  }

  Widget _buildBody() {
    // 不支持嵌入式 WebView 的平台
    if (!_canUseEmbeddedWebView) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(Icons.desktop_windows, size: 64, color: Colors.grey),
              const SizedBox(height: 16),
              const Text('当前平台暂不支持游戏内运行，请在 Android/iOS 设备上体验'),
            ],
          ),
        ),
      );
    }

    // 服务尚未就绪
    if (!_serverReady && _errorMessage == null) {
      return const Center(child: CircularProgressIndicator());
    }

    // 错误
    if (_errorMessage != null) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(Icons.error_outline, size: 48, color: Colors.red),
              const SizedBox(height: 12),
              Text(
                _errorMessage!,
                style: const TextStyle(color: Colors.red),
                textAlign: TextAlign.center,
              ),
              const SizedBox(height: 16),
              FilledButton(
                onPressed: () {
                  setState(() {
                    _errorMessage = null;
                    _isLoading = true;
                  });
                  if (widget.localRootDir != null) {
                    _initLocalMode();
                  } else {
                    _initRemoteMode();
                  }
                },
                child: const Text('重试'),
              ),
            ],
          ),
        ),
      );
    }

    return Stack(
      children: [
        if (_controller != null) WebViewWidget(controller: _controller!),
        if (_isLoading)
          const Center(child: CircularProgressIndicator()),
      ],
    );
  }
}
```

- [ ] **Step 2: 编译验证**

```bash
cd app && flutter analyze lib/presentation/webview/game_webview_screen.dart
```

预期：No issues found.

- [ ] **Step 3: 提交**

```bash
git add app/lib/presentation/webview/game_webview_screen.dart
git commit -m "feat: add local HTTP server mode to GameWebViewScreen"
```

---

### Task 8: Flutter — 改造 GameLauncher（解压 + 本地 WebView 串联）

**Files:**
- Modify: `app/lib/presentation/launcher/game_launcher.dart`

改动集中在 `_downloadAndInstall` 方法的解压阶段和 `_loadGame` 方法。

- [ ] **Step 1: 添加 import**

在文件顶部已有的 import 之后添加：

```dart
import '../../core/cache/zip_extractor.dart';
import '../../core/server/local_game_server.dart';
```

- [ ] **Step 2: 修改 Decompressing 阶段（约第 255-262 行）**

找到以下代码块：

```dart
setState(() {
  _state = const Decompressing();
});

final fullDir = Directory(p.join(versionDir, 'full'));
if (!await fullDir.exists()) {
  await fullDir.create(recursive: true);
}
```

替换为：

```dart
setState(() {
  _state = const Decompressing();
});

final fullDirPath = p.join(versionDir, 'full');
final fullDir = Directory(fullDirPath);

// 清空并重建 full 目录，避免残留旧文件
if (await fullDir.exists()) {
  await fullDir.delete(recursive: true);
}
await fullDir.create(recursive: true);

// 真实 zip 解压
final extractor = ZipExtractor();
try {
  await for (final progress in extractor.extract(
    zipPath: destFile,
    targetDir: fullDirPath,
  )) {
    if (!mounted) return;
    // 解压进度通过 Decompressing 状态传递给 UI
    // （状态机当前只展示文本，后续可扩展）
  }
} on FileSystemException catch (e) {
  if (!mounted) return;
  setState(() {
    _state = LoadError(
      code: LoadErrorCode.diskFull,
      message: '设备存储空间不足，请清理后重试',
      retryable: false,
    );
  });
  return;
} on ArchiveException catch (e) {
  if (!mounted) return;
  setState(() {
    _state = LoadError(
      code: LoadErrorCode.unzipFailed,
      message: '游戏包解压失败，文件可能已损坏，请重试',
      retryable: true,
    );
  });
  return;
}

// 定位入口文件
final entryFile = await extractor.findEntryFile(fullDirPath);
if (entryFile == null) {
  if (!mounted) return;
  setState(() {
    _state = LoadError(
      code: LoadErrorCode.packageStructureError,
      message: '游戏包格式异常，未找到入口文件，请联系开发者',
      retryable: false,
    );
  });
  return;
}
```

- [ ] **Step 3: 修改 Ready 状态和缓存登记（约第 264-296 行）**

找到 `upsertGameCache` 和 `addVersion` 调用。将 `localPath` 从 `versionDir` 改为 `fullDirPath`（因为 WebView 的根目录就是 full/）：

将 `upsertGameCache` 调用中的 `localPath: versionDir` 改为 `localPath: fullDirPath`。

将 `addVersion` 调用中的 `localPath: versionDir` 改为 `localPath: fullDirPath`。

Ready 状态中的 `localPath` 也改为 `fullDirPath`。

- [ ] **Step 4: 重写 _loadGame 方法（约第 305-329 行）**

替换整个 `_loadGame` 方法：

```dart
  /// 进入游戏：启动本地服务器 + WebView。
  Future<void> _loadGame(String localPath) async {
    if (!mounted) return;

    setState(() {
      _state = const Loading();
    });

    if (!mounted) return;

    Navigator.of(context).pushReplacement(
      MaterialPageRoute(
        builder: (_) => GameWebViewScreen(
          localRootDir: localPath,
          gameName: widget.gameName,
        ),
      ),
    );
  }
```

- [ ] **Step 5: 编译验证**

```bash
cd app && flutter analyze lib/presentation/launcher/game_launcher.dart
```

预期：No issues found.

- [ ] **Step 6: 提交**

```bash
git add app/lib/presentation/launcher/game_launcher.dart
git commit -m "feat: integrate zip extraction and local WebView into GameLauncher"
```

---

### Task 9: Flutter — 改造 HomeScreen（真实 API + 下拉刷新 + 缓存入口）

**Files:**
- Modify: `app/lib/presentation/home/home_screen.dart`

- [ ] **Step 1: 重写 HomeScreen**

用以下内容替换整个文件：

```dart
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/di/providers.dart';
import '../../domain/model/game_models.dart';
import '../cache/cache_management_screen.dart';
import '../launcher/game_launcher.dart';
import 'home_screen_controller.dart';

class HomeScreen extends ConsumerStatefulWidget {
  const HomeScreen({super.key});

  @override
  ConsumerState<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends ConsumerState<HomeScreen> {
  @override
  Widget build(BuildContext context) {
    final state = ref.watch(homeScreenControllerProvider);

    return Scaffold(
      appBar: AppBar(
        title: const Text('SeiBox 游戏盒'),
        actions: [
          IconButton(
            icon: const Icon(Icons.storage),
            tooltip: '缓存管理',
            onPressed: () {
              Navigator.of(context).push(
                MaterialPageRoute(
                  builder: (_) => const CacheManagementScreen(),
                ),
              );
            },
          ),
        ],
      ),
      body: _buildBody(state),
    );
  }

  Widget _buildBody(HomeScreenState state) {
    // 加载中
    if (state.isLoading) {
      return const Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            CircularProgressIndicator(),
            SizedBox(height: 16),
            Text('正在加载游戏列表...'),
          ],
        ),
      );
    }

    // 加载失败
    if (state.errorMessage != null && state.games.isEmpty) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(Icons.cloud_off, size: 64, color: Colors.grey),
              const SizedBox(height: 16),
              const Text('加载失败', style: TextStyle(fontSize: 18)),
              const SizedBox(height: 8),
              Text(
                state.errorMessage!,
                style: const TextStyle(color: Colors.grey),
                textAlign: TextAlign.center,
              ),
              const SizedBox(height: 24),
              FilledButton.icon(
                icon: const Icon(Icons.refresh),
                label: const Text('点击重试'),
                onPressed: () {
                  ref.read(homeScreenControllerProvider.notifier).loadGames();
                },
              ),
            ],
          ),
        ),
      );
    }

    // 空列表
    if (state.isEmpty) {
      return Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.sports_esports, size: 64, color: Colors.grey),
            const SizedBox(height: 16),
            const Text('还没有游戏上线，敬请期待', style: TextStyle(fontSize: 16)),
          ],
        ),
      );
    }

    // 正常列表
    return RefreshIndicator(
      onRefresh: () => ref.read(homeScreenControllerProvider.notifier).refresh(),
      child: GridView.builder(
        padding: const EdgeInsets.all(16),
        gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
          crossAxisCount: 2,
          mainAxisSpacing: 12,
          crossAxisSpacing: 12,
          childAspectRatio: 0.78,
        ),
        itemCount: state.games.length,
        itemBuilder: (context, index) {
          final game = state.games[index];
          return _GameCard(
            game: game,
            onTap: () => _launchGame(game),
          );
        },
      ),
    );
  }

  void _launchGame(GameSummary game) {
    Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => GameLauncher(
          gameId: game.id,
          gameName: game.name,
        ),
      ),
    );
  }
}

class _GameCard extends StatelessWidget {
  final GameSummary game;
  final VoidCallback onTap;

  const _GameCard({required this.game, required this.onTap});

  @override
  Widget build(BuildContext context) {
    return Card(
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Expanded(
              child: Container(
                color: Theme.of(context).colorScheme.primaryContainer,
                child: const Icon(Icons.games, size: 48),
              ),
            ),
            Padding(
              padding: const EdgeInsets.all(10),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    game.name,
                    style: Theme.of(context).textTheme.titleSmall,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                  const SizedBox(height: 4),
                  Text(
                    game.category,
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                  const SizedBox(height: 4),
                  Text(
                    '版本 ${game.latestVersion ?? '-'}',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
```

- [ ] **Step 2: 编译验证**

```bash
cd app && flutter analyze lib/presentation/home/home_screen.dart
```

预期：No issues found.

- [ ] **Step 3: 提交**

```bash
git add app/lib/presentation/home/home_screen.dart
git commit -m "feat: connect HomeScreen to real API with pull-to-refresh"
```

---

### Task 10: Flutter — 创建缓存管理页面

**Files:**
- Create: `app/lib/presentation/cache/cache_management_screen.dart`

- [ ] **Step 1: 编写 CacheManagementScreen**

```dart
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/cache/cache_index.dart';
import '../../core/di/providers.dart';

/// 缓存管理页面。
///
/// 功能：
/// - 显示总缓存大小和游戏数量
/// - 每个游戏的缓存详情（名称、版本、占用空间）
/// - 单个清除 / 全部清除
class CacheManagementScreen extends ConsumerStatefulWidget {
  const CacheManagementScreen({super.key});

  @override
  ConsumerState<CacheManagementScreen> createState() =>
      _CacheManagementScreenState();
}

class _CacheManagementScreenState
    extends ConsumerState<CacheManagementScreen> {
  List<Map<String, dynamic>> _cachedGames = [];
  int _totalSize = 0;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _loadCacheData();
  }

  Future<void> _loadCacheData() async {
    setState(() => _loading = true);

    try {
      final cacheIndex = await ref.read(cacheIndexProvider.future);
      final games = await cacheIndex.getAllCachedGames();
      final totalSize = await cacheIndex.getTotalCacheSize();

      if (!mounted) return;

      setState(() {
        _cachedGames = games;
        _totalSize = totalSize;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() => _loading = false);
    }
  }

  Future<void> _deleteGame(int gameId) async {
    final cacheIndex = await ref.read(cacheIndexProvider.future);
    await cacheIndex.deleteGameCache(gameId);
    await _loadCacheData();
  }

  Future<void> _deleteAll() async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('确认清除全部缓存'),
        content: const Text('所有已下载的游戏都将被清除，需要重新下载才能游玩。确定继续？'),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('取消'),
          ),
          FilledButton(
            onPressed: () => Navigator.of(ctx).pop(true),
            style: FilledButton.styleFrom(
              backgroundColor: Theme.of(ctx).colorScheme.error,
            ),
            child: const Text('全部清除'),
          ),
        ],
      ),
    );

    if (confirmed == true) {
      final cacheIndex = await ref.read(cacheIndexProvider.future);
      await cacheIndex.deleteAllCache();
      await _loadCacheData();
    }
  }

  String _formatBytes(int bytes) {
    if (bytes < 1024) return '$bytes B';
    if (bytes < 1024 * 1024) return '${(bytes / 1024).toStringAsFixed(1)} KB';
    if (bytes < 1024 * 1024 * 1024) {
      return '${(bytes / (1024 * 1024)).toStringAsFixed(1)} MB';
    }
    return '${(bytes / (1024 * 1024 * 1024)).toStringAsFixed(2)} GB';
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('缓存管理')),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _buildContent(),
      bottomNavigationBar: _cachedGames.isNotEmpty
          ? SafeArea(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: SizedBox(
                  width: double.infinity,
                  child: FilledButton.tonal(
                    onPressed: _deleteAll,
                    style: FilledButton.styleFrom(
                      backgroundColor: Theme.of(context).colorScheme.errorContainer,
                      foregroundColor: Theme.of(context).colorScheme.onErrorContainer,
                    ),
                    child: const Text('清除全部缓存'),
                  ),
                ),
              ),
            )
          : null,
    );
  }

  Widget _buildContent() {
    if (_cachedGames.isEmpty) {
      return const Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(Icons.folder_off, size: 64, color: Colors.grey),
            SizedBox(height: 16),
            Text('暂无缓存', style: TextStyle(fontSize: 16)),
            SizedBox(height: 8),
            Text('下载游戏后会在这里显示', style: TextStyle(color: Colors.grey)),
          ],
        ),
      );
    }

    return Column(
      children: [
        // 顶部统计
        Container(
          width: double.infinity,
          padding: const EdgeInsets.all(20),
          color: Theme.of(context).colorScheme.surfaceContainerHighest,
          child: Column(
            children: [
              Text(
                _formatBytes(_totalSize),
                style: Theme.of(context).textTheme.headlineMedium,
              ),
              const SizedBox(height: 4),
              Text(
                '${_cachedGames.length} 个游戏',
                style: Theme.of(context).textTheme.bodyMedium,
              ),
            ],
          ),
        ),

        // 游戏列表
        Expanded(
          child: ListView.separated(
            padding: const EdgeInsets.all(16),
            itemCount: _cachedGames.length,
            separatorBuilder: (_, __) => const Divider(height: 1),
            itemBuilder: (context, index) {
              final game = _cachedGames[index];
              final gameId = game['game_id'] as int;
              final name = game['display_name'] as String? ?? '游戏 #$gameId';
              final version = game['active_version'] as String? ?? '-';
              final fileSize = game['version_file_size'] as int? ?? 0;

              return ListTile(
                leading: const Icon(Icons.games),
                title: Text(name),
                subtitle: Text('版本 $version · ${_formatBytes(fileSize)}'),
                trailing: TextButton(
                  onPressed: () => _deleteGame(gameId),
                  child: const Text('清除'),
                ),
              );
            },
          ),
        ),
      ],
    );
  }
}
```

- [ ] **Step 2: 编译验证**

```bash
cd app && flutter analyze lib/presentation/cache/cache_management_screen.dart
```

预期：No issues found.

- [ ] **Step 3: 提交**

```bash
git add app/lib/presentation/cache/cache_management_screen.dart
git commit -m "feat: add cache management screen with delete and size display"
```

---

### Task 11: 端到端验证

- [ ] **Step 1: 启动后端服务**

```bash
cd box-backend && mvn spring-boot:run
```

预期：服务在 8081 端口启动成功。

- [ ] **Step 2: 验证新接口可用**

```bash
curl -s http://localhost:8081/api/client/games | python -m json.tool
```

预期：返回 `{"code":0,"message":"ok","data":[...]}` 格式的游戏列表。

- [ ] **Step 3: 验证 resolve + download 链路正常**

```bash
# 获取某个游戏的 resolve
curl -s "http://localhost:8081/api/client/games/1/resolve?current_version=" | python -m json.tool

# 如果有 ready 版本，验证下载
curl -s -o /dev/null -w "%{http_code}" http://localhost:8081/api/client/games/1/versions/1.0.0/package
```

预期：resolve 返回正常 JSON，download 返回 200。

- [ ] **Step 4: 启动 Flutter 客户端并验证完整流程**

```bash
cd app && flutter run -d windows --dart-define=SEIBOX_API_BASE_URL=http://localhost:8081
```

手动验证清单：
- [ ] 首页加载游戏列表，不再显示硬编码"测试游戏"
- [ ] 下拉刷新可用
- [ ] 点击游戏进入启动器，显示"检查版本中" → "需要下载" → "下载中"（带进度条）→ "校验中" → "安装准备中"（解压）→ "已就绪" → "加载中" → WebView 显示游戏画面
- [ ] 在首页 AppBar 点击缓存图标，进入缓存管理页，显示已下载游戏和占用空间
- [ ] 清除缓存后，重新进入同一游戏需要重新下载

- [ ] **Step 5: 错误场景验证**

- [ ] 断开网络后启动游戏 → 显示"网络连接失败" + 重试按钮
- [ ] 下载中途断网 → 恢复网络后重试，从断点继续
- [ ] 上传一个不含 index.html 的 zip 包 → 显示"游戏包格式异常"

---

## 自检清单

- [ ] **Spec 覆盖**：设计文档中的每项验收标准都有对应任务
  - 验收标准 1（首页加载 + 下拉刷新）→ Task 6, 9
  - 验收标准 2（下载→解压→WebView）→ Task 3, 4, 7, 8
  - 验收标准 3（断点续传）→ 已有，不改动
  - 验收标准 4（SHA-256 校验失败提示）→ Task 8 中的 LoadError
  - 验收标准 5（缓存管理页）→ Task 5, 10
  - 验收标准 6（中文提示 + 操作入口）→ 每个 UI Task 均已覆盖
- [ ] **无占位符**：所有步骤包含完整代码
- [ ] **无 TDD/TODO/占位**
- [ ] **类型一致性**：`ZipExtractor.extract()` 的 `Stream<ExtractProgress>` 与 UI 层消费端签名一致；`LocalGameServer.start()` 返回 `Future<String>`（完整入口 URL）；`CacheIndex` 新增方法与 `CacheManagementScreen` 调用签名一致
