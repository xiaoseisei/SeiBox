# SeiBox 游戏包规范 + 多类型容器 + 审核流 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 将 manifest.json 变成加载链路的唯一契约，实现上传自动检测 + 管理员审核流，并接入 Flash/Ruffle 容器。

**Architecture:** 三阶段递进 — A) manifest 契约化（schema + 加载链 + 自动检测 + CLI）→ B) 审核流（后端 + 开发者门户）→ C) Flash/Ruffle 容器（RuffleShellGenerator + 加载分支）。阶段 A 是 B 和 C 的前置依赖，B 和 C 可并行。

**Tech Stack:** Dart/Flutter (客户端), Java/Spring Boot (后端), React/TypeScript (开发者门户), Node.js (CLI 脚本)

---

### Task 1: 定义 Manifest 数据模型 + JSON 解析（Dart 侧）

**Files:**
- Create: `app/lib/domain/model/manifest.dart`
- Modify: `app/lib/core/cache/zip_extractor.dart:70-97`

- [ ] **Step 1: 创建 Manifest 数据类**

```dart
/// SeiBox 游戏包规范 (SGPS) manifest.json 的 Dart 模型。
class GameManifest {
  final String name;
  final String version;
  final String type; // 'h5' | 'flash' | 'unity-webgl'
  final String entry;
  final List<String> permissions;
  final String containerMinVersion;

  const GameManifest({
    required this.name,
    required this.version,
    required this.type,
    required this.entry,
    this.permissions = const [],
    this.containerMinVersion = '0.1.0',
  });

  factory GameManifest.fromJson(Map<String, dynamic> json) {
    return GameManifest(
      name: (json['name'] as String).trim(),
      version: (json['version'] as String).trim(),
      type: (json['type'] as String).trim().toLowerCase(),
      entry: (json['entry'] as String).trim(),
      permissions: (json['permissions'] as List<dynamic>?)
              ?.map((e) => e.toString().trim().toLowerCase())
              .toList() ??
          [],
      containerMinVersion: (json['containerMinVersion'] as String?)?.trim() ?? '0.1.0',
    );
  }

  bool get isH5 => type == 'h5';
  bool get isFlash => type == 'flash';
  bool get isUnityWebgl => type == 'unity-webgl';

  bool hasPermission(String permission) => permissions.contains(permission);

  static const supportedTypes = ['h5', 'flash', 'unity-webgl'];
  static const knownEntryNames = ['index.html', 'shell.html', 'game.html', 'main.html'];

  /// 校验 manifest 合法性，返回错误信息列表（空列表 = 合法）。
  List<String> validate() {
    final errors = <String>[];
    if (name.isEmpty) errors.add('name is required');
    if (!RegExp(r'^\d+\.\d+\.\d+').hasMatch(version)) {
      errors.add('version must be semver (e.g. 1.0.0)');
    }
    if (!supportedTypes.contains(type)) {
      errors.add('type must be one of: ${supportedTypes.join(', ')}');
    }
    if (entry.isEmpty) errors.add('entry is required');
    for (final p in permissions) {
      if (!const ['network', 'storage', 'websocket'].contains(p)) {
        errors.add('unknown permission: $p');
      }
    }
    return errors;
  }
}
```

- [ ] **Step 2: 在 ZipExtractor 增加 readManifest 方法**

```dart
// 在 ZipExtractor 类中新增方法，位于 findEntryFile 之前

/// 从解压目录读取并解析 manifest.json。
///
/// 返回 null 表示 manifest 不存在（旧包兼容），
/// 解析失败时抛出 [FormatException]。
Future<GameManifest?> readManifest(String rootDir) async {
  final manifestFile = File(p.join(rootDir, 'manifest.json'));
  if (!await manifestFile.exists()) {
    return null;
  }
  try {
    final content = await manifestFile.readAsString();
    final json = jsonDecode(content) as Map<String, dynamic>;
    final manifest = GameManifest.fromJson(json);
    final errors = manifest.validate();
    if (errors.isNotEmpty) {
      throw FormatException('Invalid manifest.json: ${errors.join('; ')}');
    }
    return manifest;
  } on FormatException {
    rethrow;
  } catch (e) {
    throw FormatException('Failed to parse manifest.json: $e');
  }
}
```

需要在 `zip_extractor.dart` 文件顶部增加 import：
```dart
import 'dart:convert';
import '../../domain/model/manifest.dart';
```

- [ ] **Step 3: Commit**

```bash
git add app/lib/domain/model/manifest.dart app/lib/core/cache/zip_extractor.dart
git commit -m "feat: add GameManifest model and readManifest parser in ZipExtractor"
```

---

### Task 2: 改造 GameLauncher 以使用 manifest 驱动加载

**Files:**
- Modify: `app/lib/presentation/launcher/game_launcher.dart:104-155 (resolve + load path)`
- Modify: `app/lib/presentation/launcher/game_launcher.dart:453-511 (_installDownloadedPackage)`

- [ ] **Step 1: 在 _installDownloadedPackage 结束后读取 manifest**

在 `_installDownloadedPackage` 方法的最后部分（删除 zip、写缓存之后，调 `_loadGame` 之前），修改为：

```dart
// 替换这一行:
// await _loadGame(fullDirPath, entryFile);
// 改为:
final manifest = await extractor.readManifest(fullDirPath);
if (!mounted) return;

await _loadGame(
  fullDirPath,
  manifest != null ? manifest.entry : entryFile,
  manifest: manifest,
);
```

- [ ] **Step 2: 修改 _loadGame 签名以接受 manifest**

```dart
Future<void> _loadGame(
  String localPath,
  String entryPath, {
  GameManifest? manifest,
}) async {
  if (!mounted) return;

  setState(() {
    _state = const Loading();
  });

  final cacheIndex = await ref.read(cacheIndexProvider.future);
  await cacheIndex.addLaunchEvent(
    gameId: widget.gameId,
    stage: 'loading',
    status: 'started',
    message: 'Opening ${manifest?.type ?? 'h5'} game: ${widget.gameName}',
  );
  await cacheIndex.clearLaunchSession(widget.gameId);

  if (!mounted) return;

  final containerConfig = manifest != null
      ? GameContainerConfig.forGameType(manifest.type)
          .copyWithPermissions(manifest.permissions)
      : const GameContainerConfig();

  Navigator.of(context).pushReplacement(
    MaterialPageRoute(
      builder: (_) => GameWebViewScreen(
        localRootDir: localPath,
        entryPath: entryPath,
        gameName: widget.gameName,
        containerConfig: containerConfig,
        manifest: manifest,
      ),
    ),
  );
}
```

- [ ] **Step 3: 缓存命中路径也读 manifest**

在 `_startFlow` 的缓存命中分支（约第 137-154 行），调用 `_loadGame` 前也读 manifest：

```dart
// 在 setState(() { _state = Ready(...) }); 之前
final manifest = await extractor.readManifest(localPath);
// ...
await _loadGame(
  localPath,
  manifest != null ? manifest.entry : localEntryPath!,
  manifest: manifest,
);
```

- [ ] **Step 4: Commit**

```bash
git add app/lib/presentation/launcher/game_launcher.dart
git commit -m "feat: make GameLauncher read manifest and drive container config from it"
```

---

### Task 3: 扩展 GameContainerConfig 支持 permissions 覆盖

**Files:**
- Modify: `app/lib/core/game_container/container_config.dart`

- [ ] **Step 1: 添加 copyWithPermissions 方法**

在 `GameContainerConfig` 类中新增：

```dart
/// 根据 manifest 声明的 permissions 覆盖容器权限。
GameContainerConfig copyWithPermissions(List<String> permissions) {
  return GameContainerConfig(
    type: type,
    useSandbox: useSandbox,
    jsMode: jsMode,
    allowFileAccess: allowFileAccess,
    allowedDomains: allowedDomains,
    allowWebSocket: permissions.contains('websocket') ? true : allowWebSocket,
    enableMessageBridge: enableMessageBridge,
    enableLifecycleBridge: enableLifecycleBridge,
  );
}
```

manque 中 `network` 权限在当前 WebView 模式下默认已允许（本地服务加载），所以 `network` 主要用于未来 CDN 场景。当前不需要额外映射。

- [ ] **Step 2: Commit**

```bash
git add app/lib/core/game_container/container_config.dart
git commit -m "feat: add copyWithPermissions to GameContainerConfig"
```

---

### Task 4: GameWebViewScreen 接受 manifest 参数

**Files:**
- Modify: `app/lib/presentation/webview/game_webview_screen.dart:18-39`

- [ ] **Step 1: 添加 manifest 可选参数**

```dart
class GameWebViewScreen extends StatefulWidget {
  final String localRootDir;
  final String entryPath;
  final String gameName;
  final GameContainerConfig containerConfig;
  final GameManifest? manifest; // 新增

  const GameWebViewScreen({
    super.key,
    required this.localRootDir,
    required this.entryPath,
    required this.gameName,
    this.containerConfig = const GameContainerConfig(),
    this.manifest,
  });
  // ...
}
```

需要增加 import：
```dart
import '../../domain/model/manifest.dart';
```

`_dispatchLifecycle('bootstrap')` 在 `_injectBridge` 末尾自动调用，无需改动。

- [ ] **Step 2: Commit**

```bash
git add app/lib/presentation/webview/game_webview_screen.dart
git commit -m "feat: accept manifest parameter in GameWebViewScreen"
```

---

### Task 5: 后端 ManifestDetector — 自动检测游戏包

**Files:**
- Create: `box-backend/src/main/java/com/seibox/seibox/store/ManifestDetector.java`
- Modify: `box-backend/src/main/java/com/seibox/seibox/store/GamePackageValidator.java`

- [ ] **Step 1: 创建 ManifestDetector**

```java
package com.seibox.seibox.store;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

@Component
public class ManifestDetector {

    private static final List<String> KNOWN_ENTRIES =
        List.of("index.html", "shell.html", "game.html", "main.html");

    private static final Pattern SEMVER_PATTERN =
        Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+)$");

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 扫描 zip 包，返回检测结果。
     * confidence 字段表示检测可信度：high / medium / low。
     */
    public DetectionResult detect(Path zipPath) throws IOException {
        List<String> allFiles = new ArrayList<>();
        boolean hasSwf = false;
        boolean hasWasm = false;
        boolean hasDataFile = false;

        try (ZipInputStream zis = new ZipInputStream(
                new BufferedInputStream(Files.newInputStream(zipPath)))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    String name = entry.getName().toLowerCase();
                    allFiles.add(entry.getName());
                    if (name.endsWith(".swf")) hasSwf = true;
                    if (name.endsWith(".wasm")) hasWasm = true;
                    if (name.endsWith(".data")) hasDataFile = true;
                }
                zis.closeEntry();
            }
        }

        DetectionResult result = new DetectionResult();

        // name: 从 zip 文件名提取
        String zipName = zipPath.getFileName().toString();
        result.name = zipName.replaceAll("\\.[^.]+$", "")
            .replaceAll("[-_]?v?\\d+[\\.\\d+]*", "").trim();
        if (result.name.isEmpty()) result.name = zipName;

        // entry: 扫描根目录已知入口文件名
        List<String> rootFiles = allFiles.stream()
            .filter(f -> !f.contains("/"))
            .toList();
        List<String> candidates = rootFiles.stream()
            .map(String::toLowerCase)
            .filter(KNOWN_ENTRIES::contains)
            .toList();
        if (candidates.size() == 1) {
            result.entry = candidates.get(0);
            result.entryConfidence = "high";
        } else if (candidates.size() > 1) {
            result.entry = candidates.get(0);
            result.entryAlternatives = candidates;
            result.entryConfidence = "medium";
        } else {
            result.entry = "";
            result.entryConfidence = "low";
        }

        // type: 按扩展名推断
        if (hasWasm || hasDataFile) result.type = "unity-webgl";
        else if (hasSwf) result.type = "flash";
        else result.type = "h5";

        // version: 尝试从文件名提取
        Matcher m = SEMVER_PATTERN.matcher(zipName);
        if (m.find()) {
            result.version = m.group();
            result.versionConfidence = "medium";
        } else {
            result.version = "0.1.0";
            result.versionConfidence = "low";
        }

        // permissions: 不在此层检测（需要扫描文件内容，ManifestConfirmController 做）
        result.permissions = List.of();

        return result;
    }

    public static class DetectionResult {
        public String name;
        public String version = "0.1.0";
        public String versionConfidence = "low";
        public String type = "h5";
        public String entry;
        public String entryConfidence = "low";
        public List<String> entryAlternatives = List.of();
        public List<String> permissions = List.of();
    }
}
```

- [ ] **Step 2: 在 GamePackageValidator 增加 manifest schema 校验**

在 `GamePackageValidator` 类中新增方法：

```java
/**
 * 校验 manifest.json 的 schema 合法性。
 * 返回错误信息列表，空列表表示通过。
 */
public List<String> validateManifestSchema(Map<String, Object> manifest) {
    List<String> errors = new ArrayList<>();

    String name = stringOrNull(manifest.get("name"));
    if (name == null || name.isBlank()) errors.add("name is required");

    String version = stringOrNull(manifest.get("version"));
    if (version == null || !version.matches("^\\d+\\.\\d+\\.\\d+")) {
        errors.add("version must be semver (e.g. 1.0.0)");
    }

    String type = stringOrNull(manifest.get("type"));
    if (type == null || !List.of("h5", "flash", "unity-webgl").contains(type)) {
        errors.add("type must be one of: h5, flash, unity-webgl");
    }

    String entry = stringOrNull(manifest.get("entry"));
    if (entry == null || entry.isBlank()) errors.add("entry is required");

    return errors;
}

private String stringOrNull(Object value) {
    return value instanceof String s ? s : null;
}
```

- [ ] **Step 3: Commit**

```bash
git add box-backend/src/main/java/com/seibox/seibox/store/ManifestDetector.java \
        box-backend/src/main/java/com/seibox/seibox/store/GamePackageValidator.java
git commit -m "feat: add ManifestDetector and manifest schema validation"
```

---

### Task 6: 后端 ManifestConfirmController + 上传流程改造

**Files:**
- Create: `box-backend/src/main/java/com/seibox/seibox/store/developer/ManifestConfirmController.java`
- Modify: `box-backend/src/main/java/com/seibox/seibox/store/developer/DeveloperGameService.java`
- Modify: `box-backend/src/main/java/com/seibox/seibox/store/developer/DeveloperStoreController.java`

- [ ] **Step 1: 创建 ManifestConfirmController**

```java
package com.seibox.seibox.store.developer;

import com.seibox.seibox.store.ManifestDetector;
import com.seibox.seibox.store.ManifestDetector.DetectionResult;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;

@RestController
@RequestMapping("/api/dev")
public class ManifestConfirmController {

    private final ManifestDetector manifestDetector;
    private final DeveloperGameService developerGameService;

    public ManifestConfirmController(
            ManifestDetector manifestDetector,
            DeveloperGameService developerGameService) {
        this.manifestDetector = manifestDetector;
        this.developerGameService = developerGameService;
    }

    /**
     * 上传后自动检测 — 返回预填的 manifest 供开发者确认。
     */
    @PostMapping("/games/{tempId}/detect")
    public ResponseEntity<Map<String, Object>> detect(
            @PathVariable String tempId) {
        try {
            Path zipPath = developerGameService.getTempZipPath(tempId);
            DetectionResult result = manifestDetector.detect(zipPath);

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("name", result.name);
            response.put("version", result.version);
            response.put("versionConfidence", result.versionConfidence);
            response.put("type", result.type);
            response.put("entry", result.entry);
            response.put("entryConfidence", result.entryConfidence);
            response.put("entryAlternatives", result.entryAlternatives);
            response.put("permissions", result.permissions);

            return ResponseEntity.ok(Map.of("success", true, "data", response));
        } catch (IOException e) {
            return ResponseEntity.badRequest()
                .body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    /**
     * 开发者确认/修改 manifest 后提交。
     */
    @PostMapping("/games/{tempId}/confirm-manifest")
    public ResponseEntity<Map<String, Object>> confirmManifest(
            @PathVariable String tempId,
            @RequestBody Map<String, Object> manifestInput) {
        try {
            List<String> errors = developerGameService
                .getValidator()
                .validateManifestSchema(manifestInput);
            if (!errors.isEmpty()) {
                return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "errors", errors));
            }

            Map<String, Object> manifest = new LinkedHashMap<>(manifestInput);
            manifest.putIfAbsent("containerMinVersion", "0.1.0");
            if (!manifest.containsKey("permissions")) {
                manifest.put("permissions", List.of());
            }

            // 将 manifest 写入 zip，完成入库
            developerGameService.finalizeWithManifest(tempId, manifest);

            return ResponseEntity.ok(Map.of("success", true,
                "message", "manifest confirmed, pending review"));
        } catch (IOException e) {
            return ResponseEntity.internalServerError()
                .body(Map.of("success", false, "message", e.getMessage()));
        }
    }
}
```

- [ ] **Step 2: 在 DeveloperGameService 增加对应方法**

```java
// 新增字段和方法

private final GamePackageValidator validator;

public GamePackageValidator getValidator() {
    return validator;
}

public Path getTempZipPath(String tempId) throws IOException {
    // tempId 对应上传阶段暂存的 zip 路径
    Path tempDir = storageProperties.getTempDir();
    return tempDir.resolve(tempId + ".zip");
}

public void finalizeWithManifest(String tempId, Map<String, Object> manifest)
        throws IOException {
    Path zipPath = getTempZipPath(tempId);
    // 将 manifest 注入 zip，然后走完整的入库流程
    // （具体实现依赖当前 GameUploadService 的结构）
}

// 构造函数注入 validator
```

- [ ] **Step 3: 修改 DeveloperStoreController 上传端点**

上传完成后，不直接入库，而是返回 `tempId` + 检测结果，让前端跳转到确认页：

```java
// 在上传处理方法中，将返回改为：
Map<String, Object> result = new LinkedHashMap<>();
result.put("tempId", tempId);
result.put("nextStep", "confirm_manifest");
// 同时调用 detect 预填
DetectionResult detection = manifestDetector.detect(tempZipPath);
result.put("detection", detection);
return ResponseEntity.ok(Map.of("success", true, "data", result));
```

- [ ] **Step 4: Commit**

```bash
git add box-backend/src/main/java/com/seibox/seibox/store/developer/
git commit -m "feat: add ManifestConfirmController and upload→detect→confirm flow"
```

---

### Task 7: CLI 预检测脚本

**Files:**
- Create: `scripts/seibox-validate.mjs`

- [ ] **Step 1: 创建零依赖 CLI 脚本**

```javascript
#!/usr/bin/env node
// seibox-validate.mjs — SeiBox 游戏包预检测工具（零依赖）

import { readFileSync, existsSync, readdirSync, statSync } from 'fs';
import { join, basename, extname } from 'path';

const KNOWN_ENTRIES = ['index.html', 'shell.html', 'game.html', 'main.html'];
const VALID_TYPES = ['h5', 'flash', 'unity-webgl'];
const SEMVER_RE = /^(\d+)\.(\d+)\.(\d+)$/;

function log(check, message) {
  const icon = check === 'pass' ? '✓' : check === 'warn' ? '⚠' : '✗';
  console.log(`${icon} ${message}`);
}

function detect(dirPath) {
  const results = { errors: [], warnings: [] };
  const dirName = basename(dirPath);

  // 1. 检查目录存在
  if (!existsSync(dirPath)) {
    console.log(`✗ 目录不存在: ${dirPath}`);
    process.exit(1);
  }

  // 2. manifest.json 检查
  const manifestPath = join(dirPath, 'manifest.json');
  let manifest = null;
  if (existsSync(manifestPath)) {
    try {
      manifest = JSON.parse(readFileSync(manifestPath, 'utf-8'));
      log('pass', `manifest.json 存在 (type=${manifest.type || '未设置'})`);
      // Schema 校验
      if (!manifest.name) results.errors.push('name is required');
      if (!manifest.version || !SEMVER_RE.test(manifest.version))
        results.errors.push('version must be semver');
      if (!VALID_TYPES.includes(manifest.type))
        results.errors.push(`type must be one of: ${VALID_TYPES.join(', ')}`);
      if (!manifest.entry)
        results.errors.push('entry is required');
      else if (!existsSync(join(dirPath, manifest.entry)))
        results.errors.push(`entry 文件不存在: ${manifest.entry}`);
    } catch (e) {
      log('fail', `manifest.json 解析失败: ${e.message}`);
      results.errors.push('manifest.json parse error');
    }
  } else {
    log('warn', 'manifest.json 不存在，上传时将自动检测');
    results.warnings.push('no manifest.json');
  }

  // 3. 入口文件检测
  const files = readdirSync(dirPath).filter(f =>
    statSync(join(dirPath, f)).isFile());
  const entries = files.filter(f =>
    KNOWN_ENTRIES.includes(f.toLowerCase()));

  if (!manifest || !manifest.entry) {
    if (entries.length === 1) {
      log('pass', `检测到入口文件: ${entries[0]}`);
    } else if (entries.length > 1) {
      log('warn', `多个候选入口: ${entries.join(', ')}`);
    } else {
      log('fail', '未找到已知入口文件');
      results.errors.push('no entry file found');
    }
  } else {
    log('pass', `入口文件: ${manifest.entry}`);
  }

  // 4. 类型推断
  const allFilesLower = files.map(f => f.toLowerCase());
  let detectedType = 'h5';
  if (allFilesLower.some(f => f.endsWith('.swf'))) detectedType = 'flash';
  if (allFilesLower.some(f => f.endsWith('.wasm') || f.endsWith('.data')))
    detectedType = 'unity-webgl';

  if (!manifest || !manifest.type) {
    log('pass', `类型推断: ${detectedType}`);
  } else if (manifest.type !== detectedType) {
    log('warn', `manifest.type=${manifest.type} 但文件特征推断为 ${detectedType}`);
  }

  // 5. 版本
  const semverMatch = dirName.match(SEMVER_RE);
  if (semverMatch) {
    log('pass', `从文件名检测到版本: ${semverMatch[0]}`);
  } else if (!manifest || !manifest.version) {
    log('warn', '未找到版本号，将使用默认值 0.1.0');
  }

  // 6. 报告
  console.log('');
  if (results.errors.length === 0 && results.warnings.length === 0) {
    console.log('✓ 校验通过');
  } else {
    if (results.errors.length > 0) {
      console.log(`✗ ${results.errors.length} 个错误:`);
      results.errors.forEach(e => console.log(`  - ${e}`));
    }
    if (results.warnings.length > 0) {
      console.log(`⚠ ${results.warnings.length} 个警告:`);
      results.warnings.forEach(w => console.log(`  - ${w}`));
    }
    if (results.errors.length > 0) process.exit(1);
  }
}

const target = process.argv[2] || '.';
detect(target);
```

- [ ] **Step 2: 测试 CLI 脚本**

```bash
mkdir -p /tmp/test-game && echo '<html></html>' > /tmp/test-game/index.html
node scripts/seibox-validate.mjs /tmp/test-game
```

- [ ] **Step 3: Commit**

```bash
git add scripts/seibox-validate.mjs
git commit -m "feat: add CLI pre-check script for game package validation"
```

---

### Task 8: 数据库迁移 — 审核字段

**Files:**
- Create: `box-backend/src/main/resources/db/migration/V6__add_review_fields.sql`

- [ ] **Step 1: 创建迁移 SQL**

```sql
-- V6: 为 mini_game 表增加审核相关字段

ALTER TABLE mini_game
    ADD COLUMN IF NOT EXISTS review_status VARCHAR(32) DEFAULT 'pending_review',
    ADD COLUMN IF NOT EXISTS review_comment TEXT,
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS reviewed_by VARCHAR(64);

-- 已有游戏（如种子数据中的吃豆人）默认设为 approved
UPDATE mini_game SET review_status = 'approved' WHERE review_status = 'pending_review';
```

- [ ] **Step 2: Commit**

```bash
git add box-backend/src/main/resources/db/migration/V6__add_review_fields.sql
git commit -m "feat: add review status fields to mini_game table"
```

---

### Task 9: 后端审核服务

**Files:**
- Modify: `box-backend/src/main/java/com/seibox/seibox/store/developer/DeveloperGameService.java`
- Modify: `box-backend/src/main/java/com/seibox/seibox/store/developer/DeveloperStoreController.java`

- [ ] **Step 1: 在 DeveloperGameService 增加审核方法**

```java
// 新增方法

@Transactional
public void submitForReview(Long gameId) {
    miniGameRepository.findById(gameId).ifPresentOrElse(game -> {
        game.setReviewStatus("pending_review");
        miniGameRepository.save(game);
    }, () -> {
        throw new NoSuchElementException("Game not found: " + gameId);
    });
}

@Transactional
public void approveGame(Long gameId, String reviewerName) {
    miniGameRepository.findById(gameId).ifPresentOrElse(game -> {
        game.setReviewStatus("approved");
        game.setStatus("published");
        game.setReviewedBy(reviewerName);
        game.setReviewedAt(LocalDateTime.now());
        miniGameRepository.save(game);
    }, () -> {
        throw new NoSuchElementException("Game not found: " + gameId);
    });
}

@Transactional
public void rejectGame(Long gameId, String comment, String reviewerName) {
    miniGameRepository.findById(gameId).ifPresentOrElse(game -> {
        game.setReviewStatus("rejected");
        game.setReviewComment(comment);
        game.setReviewedBy(reviewerName);
        game.setReviewedAt(LocalDateTime.now());
        miniGameRepository.save(game);
    }, () -> {
        throw new NoSuchElementException("Game not found: " + gameId);
    });
}

public List<MiniGame> listPendingGames() {
    return miniGameRepository.findByReviewStatus("pending_review");
}
```

- [ ] **Step 2: 在 DeveloperStoreController 增加审核端点**

```java
// 开发者提交审核
@PostMapping("/games/{id}/submit")
public ResponseEntity<?> submitForReview(@PathVariable Long id) {
    developerGameService.submitForReview(id);
    return ResponseEntity.ok(Map.of("success", true, "message", "submitted for review"));
}

// 管理员通过
@PostMapping("/admin/games/{id}/approve")
public ResponseEntity<?> approveGame(
        @PathVariable Long id,
        @RequestParam(defaultValue = "admin") String reviewer) {
    developerGameService.approveGame(id, reviewer);
    return ResponseEntity.ok(Map.of("success", true, "message", "game approved"));
}

// 管理员驳回
@PostMapping("/admin/games/{id}/reject")
public ResponseEntity<?> rejectGame(
        @PathVariable Long id,
        @RequestParam(defaultValue = "admin") String reviewer,
        @RequestBody Map<String, String> body) {
    String comment = body.getOrDefault("comment", "");
    developerGameService.rejectGame(id, comment, reviewer);
    return ResponseEntity.ok(Map.of("success", true, "message", "game rejected"));
}

// 管理员待审列表
@GetMapping("/admin/games/pending")
public ResponseEntity<?> listPendingGames() {
    return ResponseEntity.ok(Map.of("success", true,
        "data", developerGameService.listPendingGames()));
}
```

- [ ] **Step 3: Commit**

```bash
git add box-backend/src/main/java/com/seibox/seibox/store/developer/
git commit -m "feat: add review workflow — submit, approve, reject, list pending"
```

---

### Task 10: 开发者门户 — 上传确认页 + 审核列表

**Files:**
- Create: `dev-portal/src/pages/GameVersion/ManifestConfirm/index.tsx`
- Modify: `dev-portal/src/pages/GameVersion/List/index.tsx`
- Modify: `dev-portal/src/services/api.ts`

- [ ] **Step 1: 创建确认页 ManifestConfirm**

```tsx
// dev-portal/src/pages/GameVersion/ManifestConfirm/index.tsx
import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { api } from '../../../services/api';

interface DetectionResult {
  name: string;
  version: string;
  versionConfidence: string;
  type: string;
  entry: string;
  entryConfidence: string;
  entryAlternatives: string[];
  permissions: string[];
}

export default function ManifestConfirm() {
  const { tempId } = useParams<{ tempId: string }>();
  const navigate = useNavigate();
  const [detection, setDetection] = useState<DetectionResult | null>(null);
  const [form, setForm] = useState({
    name: '', version: '0.1.0', type: 'h5', entry: '', permissions: [] as string[]
  });
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    api.post(`/games/${tempId}/detect`)
      .then(res => {
        const d = res.data.data;
        setDetection(d);
        setForm({
          name: d.name,
          version: d.version,
          type: d.type,
          entry: d.entry,
          permissions: d.permissions || [],
        });
      })
      .catch(err => setError(err.message));
  }, [tempId]);

  const handleSubmit = async () => {
    setSubmitting(true);
    try {
      await api.post(`/games/${tempId}/confirm-manifest`, form);
      navigate('/games', { state: { message: '已提交审核' } });
    } catch (err: any) {
      setError(err.response?.data?.errors?.join(', ') || err.message);
    } finally {
      setSubmitting(false);
    }
  };

  if (!detection) return <div>加载中...</div>;

  return (
    <div className="manifest-confirm">
      <h2>确认游戏信息</h2>
      <p className="hint">系统已根据您的游戏包自动检测以下信息，请确认或修改后提交审核。</p>

      <label>游戏名称</label>
      <input value={form.name} onChange={e => setForm(f => ({...f, name: e.target.value}))} />

      <label>版本号</label>
      <input value={form.version} onChange={e => setForm(f => ({...f, version: e.target.value}))} />
      {detection.versionConfidence === 'low' && <span className="confidence low">自动推断</span>}

      <label>游戏类型</label>
      <select value={form.type} onChange={e => setForm(f => ({...f, type: e.target.value}))}>
        <option value="h5">H5</option>
        <option value="flash">Flash</option>
        <option value="unity-webgl">Unity WebGL</option>
      </select>

      <label>入口文件</label>
      <select value={form.entry} onChange={e => setForm(f => ({...f, entry: e.target.value}))}>
        {detection.entryAlternatives.length > 0
          ? detection.entryAlternatives.map(e => <option key={e} value={e}>{e}</option>)
          : <option value={detection.entry}>{detection.entry}</option>
        }
      </select>

      <label>权限</label>
      <div className="permissions">
        {['network', 'storage', 'websocket'].map(p => (
          <label key={p}>
            <input
              type="checkbox"
              checked={form.permissions.includes(p)}
              onChange={e => {
                setForm(f => ({
                  ...f,
                  permissions: e.target.checked
                    ? [...f.permissions, p]
                    : f.permissions.filter(x => x !== p)
                }));
              }}
            />
            {p}
          </label>
        ))}
      </div>

      {error && <div className="error">{error}</div>}

      <button onClick={handleSubmit} disabled={submitting}>
        {submitting ? '提交中...' : '提交审核'}
      </button>
    </div>
  );
}
```

- [ ] **Step 2: 在游戏列表页增加审核状态**

在 `List/index.tsx` 已有列表组件中，每行增加审核状态标签：

```tsx
// 在列表 column 定义中增加
{
  title: '审核状态',
  dataIndex: 'reviewStatus',
  render: (status: string) => {
    const map: Record<string, { label: string; color: string }> = {
      pending_review: { label: '待审', color: '#faad14' },
      approved: { label: '已通过', color: '#52c41a' },
      rejected: { label: '已驳回', color: '#ff4d4f' },
    };
    const info = map[status] || { label: status, color: '#999' };
    return <Tag color={info.color}>{info.label}</Tag>;
  }
}
```

- [ ] **Step 3: 在 api.ts 增加审核相关接口**

```ts
// dev-portal/src/services/api.ts 增加
export const reviewApi = {
  detect: (tempId: string) => api.post(`/games/${tempId}/detect`),
  confirmManifest: (tempId: string, manifest: Record<string, any>) =>
    api.post(`/games/${tempId}/confirm-manifest`, manifest),
  submitForReview: (gameId: number) => api.post(`/games/${gameId}/submit`),
  approveGame: (gameId: number) => api.post(`/admin/games/${gameId}/approve`),
  rejectGame: (gameId: number, comment: string) =>
    api.post(`/admin/games/${gameId}/reject`, { comment }),
  listPending: () => api.get('/admin/games/pending'),
};
```

- [ ] **Step 4: Commit**

```bash
git add dev-portal/src/
git commit -m "feat: add manifest confirm page and review status UI in dev portal"
```

---

### Task 11: 获取 Ruffle 资源 + 注册 Flutter asset

**Files:**
- Create: `app/assets/ruffle/ruffle.js`
- Create: `app/assets/ruffle/ruffle.wasm`
- Modify: `app/pubspec.yaml`

- [ ] **Step 1: 下载 Ruffle 自托管版本**

```bash
# 下载最新 Ruffle nightly 自托管包
# 从 https://github.com/ruffle-rs/ruffle/releases 获取
curl -L -o app/assets/ruffle/ruffle.js \
  https://github.com/ruffle-rs/ruffle/releases/latest/download/ruffle.js
curl -L -o app/assets/ruffle/ruffle.wasm \
  https://github.com/ruffle-rs/ruffle/releases/latest/download/ruffle.wasm
```

- [ ] **Step 2: 在 pubspec.yaml 注册 asset**

在 `pubspec.yaml` 的 `flutter.assets` 小节中增加：

```yaml
flutter:
  assets:
    - assets/ruffle/ruffle.js
    - assets/ruffle/ruffle.wasm
```

- [ ] **Step 3: Commit**

```bash
git add app/assets/ruffle/ app/pubspec.yaml
git commit -m "feat: bundle Ruffle (ruffle.js + ruffle.wasm) as Flutter assets"
```

---

### Task 12: 实现 RuffleShellGenerator

**Files:**
- Create: `app/lib/core/game_container/ruffle_shell_generator.dart`

- [ ] **Step 1: 创建 RuffleShellGenerator**

```dart
import 'dart:io';

import 'package:flutter/services.dart' show rootBundle;
import 'package:path/path.dart' as p;

/// 为 Flash 游戏生成 Ruffle 壳页。
///
/// 将 ruffle.js / ruffle.wasm 从 Flutter asset 拷贝到游戏目录，
/// 生成一个壳页 HTML 指向实际的 .swf 入口。
class RuffleShellGenerator {
  static const _shellFileName = 'seibox-flash-shell.html';

  /// 生成壳页并返回壳页路径。
  ///
  /// [gameDir] 是解压后的游戏根目录，
  /// [swfEntry] 是 manifest.entry 指向的 .swf 文件名（相对于 gameDir）。
  Future<String> generate({
    required String gameDir,
    required String swfEntry,
  }) async {
    // 拷贝 ruffle.js 和 ruffle.wasm 到游戏目录
    await _copyAsset('assets/ruffle/ruffle.js', p.join(gameDir, 'ruffle.js'));
    await _copyAsset('assets/ruffle/ruffle.wasm', p.join(gameDir, 'ruffle.wasm'));

    // 生成壳页 HTML
    final shellHtml = _buildShellHtml(swfEntry);
    final shellPath = p.join(gameDir, _shellFileName);
    await File(shellPath).writeAsString(shellHtml);

    return shellPath;
  }

  Future<void> _copyAsset(String assetPath, String destPath) async {
    final data = await rootBundle.load(assetPath);
    final file = File(destPath);
    await file.writeAsBytes(data.buffer.asUint8List(), flush: true);
  }

  String _buildShellHtml(String swfEntry) {
    return '''
<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
  <style>
    * { margin: 0; padding: 0; box-sizing: border-box; }
    html, body {
      width: 100%; height: 100%;
      overflow: hidden;
      background: #000;
    }
    body {
      display: flex; justify-content: center; align-items: center;
    }
    #game-container {
      max-width: 100vw; max-height: 100vh;
    }
  </style>
</head>
<body>
  <div id="game-container">
    <embed src="$swfEntry" width="800" height="600">
  </div>
  <script src="ruffle.js"></script>
</body>
</html>''';
  }
}
```

- [ ] **Step 2: Commit**

```bash
git add app/lib/core/game_container/ruffle_shell_generator.dart
git commit -m "feat: add RuffleShellGenerator for Flash game container"
```

---

### Task 13: GameLauncher — Flash 类型分支

**Files:**
- Modify: `app/lib/presentation/launcher/game_launcher.dart:513-539 (_loadGame 方法)`
- Import: `app/lib/core/game_container/ruffle_shell_generator.dart`

- [ ] **Step 1: 在 _loadGame 中增加 Flash 分支**

修改 `_loadGame` 方法，在 `Navigator.of(context).pushReplacement` 之前增加 Flash 壳页生成逻辑：

```dart
Future<void> _loadGame(
  String localPath,
  String entryPath, {
  GameManifest? manifest,
}) async {
  if (!mounted) return;

  setState(() {
    _state = const Loading();
  });

  final cacheIndex = await ref.read(cacheIndexProvider.future);
  await cacheIndex.addLaunchEvent(
    gameId: widget.gameId,
    stage: 'loading',
    status: 'started',
    message: 'Opening ${manifest?.type ?? 'h5'} game: ${widget.gameName}',
  );
  await cacheIndex.clearLaunchSession(widget.gameId);

  if (!mounted) return;

  // Flash 游戏：生成 Ruffle 壳页
  String finalEntryPath = entryPath;
  if (manifest != null && manifest.isFlash) {
    final generator = RuffleShellGenerator();
    final shellPath = await generator.generate(
      gameDir: localPath,
      swfEntry: manifest.entry,
    );
    finalEntryPath = p.basename(shellPath);
  }

  final containerConfig = manifest != null
      ? GameContainerConfig.forGameType(manifest.type)
          .copyWithPermissions(manifest.permissions)
      : const GameContainerConfig();

  Navigator.of(context).pushReplacement(
    MaterialPageRoute(
      builder: (_) => GameWebViewScreen(
        localRootDir: localPath,
        entryPath: finalEntryPath,
        gameName: widget.gameName,
        containerConfig: containerConfig,
        manifest: manifest,
      ),
    ),
  );
}
```

- [ ] **Step 2: Commit**

```bash
git add app/lib/presentation/launcher/game_launcher.dart
git commit -m "feat: add Flash game branch in GameLauncher using RuffleShellGenerator"
```

---

### Task 14: 端到端验证

**Files:**
- Create: `box-backend/test-artifacts/test-flash-game/` (测试 SWF)
- Create: `app/test/core/manifest_test.dart`
- Create: `box-backend/src/test/java/com/seibox/seibox/store/ManifestDetectorTest.java`

- [ ] **Step 1: 编写 Manifest 模型单元测试 (Dart)**

创建 `app/test/core/manifest_test.dart`：

```dart
import 'package:flutter_test/flutter_test.dart';
import 'package:seibox/domain/model/manifest.dart';

void main() {
  group('GameManifest', () {
    test('parses valid manifest', () {
      final json = {
        'name': 'test',
        'version': '1.0.0',
        'type': 'h5',
        'entry': 'index.html',
        'permissions': ['network'],
      };
      final m = GameManifest.fromJson(json);
      expect(m.name, 'test');
      expect(m.version, '1.0.0');
      expect(m.type, 'h5');
      expect(m.entry, 'index.html');
      expect(m.hasPermission('network'), true);
      expect(m.hasPermission('websocket'), false);
      expect(m.isH5, true);
      expect(m.isFlash, false);
    });

    test('defaults for optional fields', () {
      final json = {
        'name': 't', 'version': '0.1.0', 'type': 'flash', 'entry': 'g.swf'
      };
      final m = GameManifest.fromJson(json);
      expect(m.permissions, isEmpty);
      expect(m.containerMinVersion, '0.1.0');
    });

    test('validate rejects bad input', () {
      final json = {
        'name': '', 'version': 'bad', 'type': 'unknown', 'entry': ''
      };
      final m = GameManifest.fromJson(json);
      final errors = m.validate();
      expect(errors.length, greaterThan(0));
      expect(errors.any((e) => e.contains('name')), true);
      expect(errors.any((e) => e.contains('version')), true);
      expect(errors.any((e) => e.contains('type')), true);
      expect(errors.any((e) => e.contains('entry')), true);
    });

    test('validate passes for valid manifest', () {
      final json = {
        'name': 'My Game', 'version': '2.0.0', 'type': 'h5', 'entry': 'shell.html'
      };
      final m = GameManifest.fromJson(json);
      expect(m.validate(), isEmpty);
    });
  });
}
```

运行测试：
```bash
cd app && flutter test test/core/manifest_test.dart
```

- [ ] **Step 2: 编写 ManifestDetector 单元测试 (Java)**

创建 `box-backend/src/test/java/com/seibox/seibox/store/ManifestDetectorTest.java`：

```java
@Test
void detectH5FromZip() throws IOException {
    // 创建包含 index.html 的临时 zip
    Path zipPath = createTestZip(Map.of("index.html", "<html></html>"));
    DetectionResult result = detector.detect(zipPath);
    assertEquals("h5", result.type);
    assertEquals("index.html", result.entry);
    assertEquals("high", result.entryConfidence);
}

@Test
void detectFlashFromZip() throws IOException {
    Path zipPath = createTestZip(Map.of("game.swf", "fake swf content"));
    DetectionResult result = detector.detect(zipPath);
    assertEquals("flash", result.type);
}
```

运行测试：
```bash
cd box-backend && mvn test -Dtest=ManifestDetectorTest
```

- [ ] **Step 3: 手工端到端验证**

```
1. 准备一个 H5 测试游戏（已有吃豆人），验证 manifest 驱动的加载链路
2. 准备一个 Flash .swf 测试游戏，验证 Ruffle 壳页生成 + 加载
3. 上传到开发者门户，验证自动检测 → 确认 → 提交审核 → 管理员通过 全链路
```

- [ ] **Step 4: Commit**

```bash
git add app/test/core/manifest_test.dart \
        box-backend/src/test/java/com/seibox/seibox/store/ManifestDetectorTest.java
git commit -m "test: add unit tests for GameManifest and ManifestDetector"
```

---

## 执行顺序

```
Task 1 (Manifest 模型)          ← 阶段 A 起点
  → Task 2 (GameLauncher 改造)
  → Task 3 (GameContainerConfig)
  → Task 4 (GameWebViewScreen)
  → Task 5 (后端 ManifestDetector)
  → Task 6 (ManifestConfirmController + 上传流)
  → Task 7 (CLI 脚本)
  → Task 8 (DB 迁移)           ← 阶段 B 起点（可与 Task 11 并行）
  → Task 9 (后端审核)
  → Task 10 (门户 UI)
Task 11 (Ruffle assets)        ← 阶段 C 起点（可与 Task 8 并行）
  → Task 12 (RuffleShellGenerator)
  → Task 13 (Flash 加载分支)
Task 14 (测试验证)             ← 收尾
```

阶段 B 和阶段 C 在阶段 A 完成后可并行推进。
