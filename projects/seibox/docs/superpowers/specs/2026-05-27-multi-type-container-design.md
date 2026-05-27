# SeiBox 多类型游戏容器差异化设计

## 背景

SeiBox 当前只支持 H5 游戏。4399 分析表明，平台需要兼容多种游戏运行时——
每种类型的入口、渲染方式、权限需求都不同。manifest.json 已预留 `type` 字段
（`h5` / `flash` / `unity-webgl`），容器侧需要对应实现差异化加载策略。

经过技术可行性评估：
- **H5**：已跑通，是基线能力
- **Flash (Ruffle)**：可行（AS2 ~95% 兼容），适合经典小游戏怀旧场景
- **Unity WebGL**：有条件可行（需要 COOP/COEP 头 + 内存管理），移动端限制大，本期不做

## 设计目标

- 容器根据 `manifest.type` 自动选择加载策略
- Flash 游戏通过内嵌 Ruffle 模拟器运行，开发者无需额外处理
- Ruffle 作为容器内置能力，不增加游戏包体积
- Unity WebGL 接口预留，运行时空实现，未来按需开启

## 容器差异化策略

### H5 容器（基线）

```
LocalGameServer → WebView 加载 entry HTML → JS Bridge 注入 → 游戏运行
```

- 渲染：Canvas 2D / WebGL，游戏自己决定
- 资源：游戏自带，本地文件服务
- 权限：按 manifest.permissions 开放

### Flash 容器（Ruffle）

```
LocalGameServer → RuffleShellGenerator 生成壳页 → WebView 加载壳页
                                                      ↓
                                              ruffle.js 接管 .swf
                                                      ↓
                                              Canvas 渲染
```

- 入口不是游戏自己的 HTML，而是容器动态生成的 `seibox-flash-shell.html`
- 壳页加载 `ruffle.js`，用 `<embed>` 指向 `.swf`
- Ruffle 编译到 WebAssembly，在 Canvas 上模拟 Flash 运行时

### 差异对照

| 维度 | H5 | Flash (Ruffle) |
|------|-----|----------------|
| 入口 | 游戏自己的 HTML | 容器提供的 Ruffle 壳页 |
| 游戏文件 | .html / .js / .png... | .swf |
| 运行时 | 浏览器原生 | Ruffle (Wasm) 模拟 |
| 渲染 | 游戏自己控制 | Ruffle → Canvas |
| 存储 | localStorage / IndexedDB | 仅内存（无 LSO） |
| 网络权限 | 按 manifest | 默认关闭（对标 allowNetworking=internal） |
| 脚本权限 | 游戏自由 | 默认关闭（对标 allowScriptAccess=never） |

核心原则：**H5 容器是"打开"，Flash 容器是"套壳后打开"。**

## Ruffle 集成方案

Ruffle 是纯前端库（`ruffle.js` + `ruffle.wasm`），不需要原生插件。
作为容器内置资源随 Flutter 安装包下发，不占游戏包体积。

### 壳页模板

容器动态生成，指向当前游戏的 SWF 入口：

```html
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
    <embed src="__GAME_SWF__" width="800" height="600">
  </div>
  <script src="ruffle.js"></script>
</body>
</html>
```

`__GAME_SWF__` 在生成时替换为实际的 SWF 文件名。

### 资源管理

| 文件 | 来源 | 预计大小 |
|------|------|----------|
| `ruffle.js` | Flutter asset 打包 | ~1.5 MB |
| `ruffle.wasm` | Flutter asset 打包 | ~5 MB |
| `seibox-flash-shell.html` | 容器运行时生成 | < 1 KB |

### 加载流程（Flash 分支）

```
1. 解压游戏包 → 得到 .swf 文件
2. 读取 manifest.type == "flash"
3. RuffleShellGenerator:
   a. 拷贝 ruffle.js / ruffle.wasm 到游戏解压目录
   b. 生成 seibox-flash-shell.html（__GAME_SWF__ 替换为实际文件名）
   c. 返回壳页路径
4. GameWebViewScreen 加载壳页
5. Ruffle 接管 <embed> → Canvas 渲染 SWF
```

## 加载链路分支

所有游戏统一走解压 → 读 manifest → 按 type 分叉：

```
解压 zip → 读 manifest
              ↓
    ┌─ type == "h5" ──→ 直接用 manifest.entry → WebView 加载
    │
    └─ type == "flash" → RuffleShellGenerator 生成壳页
                       → WebView 加载壳页
```

### 具体改动

| 文件 | 改动 |
|------|------|
| `app/pubspec.yaml` | 新增 assets: ruffle.js, ruffle.wasm |
| `app/lib/core/cache/zip_extractor.dart` | 不变（解压逻辑通用） |
| `app/lib/presentation/launcher/game_launcher.dart` | `_loadGame()` 读 manifest.type；flash 分支调用 RuffleShellGenerator，传壳页路径而非原始 entry |
| `app/lib/core/game_container/ruffle_shell_generator.dart` | 新增：拷贝 ruffle assets → 生成 shell.html → 返回壳页路径 |
| `app/lib/presentation/webview/game_webview_screen.dart` | 不变（只管加载 URL/路径，不关心游戏类型） |
| `app/lib/core/game_container/container_config.dart` | 已有 `flashLegacy` 映射，验证即可 |

### GameContainerConfig 映射

```dart
// 已有代码，本期验证映射正确性
GameContainerConfig.forGameType('flash')
  → type: GameContainerType.flashLegacy
  → allowWebSocket: false          // Flash 游戏默认无网络
  → useSandbox: true               // 沙箱隔离
  → jsMode: JavaScriptMode.unrestricted  // Ruffle 需要执行 JS
```

## 范围边界

### 本期实现

| 覆盖 | 说明 |
|------|------|
| H5 容器 | 已有，不动 |
| `manifest.type` 分支加载 | GameLauncher 按 type 分叉 |
| `RuffleShellGenerator` | 拷贝 ruffle + 生成壳页 |
| ruffle.js/wasm Flutter asset | 随 App 打包 |
| `GameContainerConfig` flash 映射 | 验证已有配置 |

### 本期不做

| 不覆盖 | 说明 |
|------|------|
| Unity WebGL 运行时 | 接口预留，运行时空实现抛 UnsupportedError |
| Ruffle AS3 高兼容模式 | 仅支持默认兼容级别 |
| Flash 游戏存储桥接 | Flash LSO 在 Ruffle 中不可用，不做替代方案 |
| 开发者 Flash 审核标准 | 依赖通用审核流，不做 Flash 专项检查 |
| 游戏存档云同步 | 全局能力，不绑 Flash |

### 扩展点

```dart
GameContainerConfig.forGameType()
    ├── 'h5'           ← 本期实现
    ├── 'flash'        ← 本期实现
    └── 'unity-webgl'  ← 接口预留，抛出 UnsupportedError
```

未来 Unity WebGL 接入时只需：
1. 实现 `UnityWebGLShellGenerator`
2. `LocalGameServer` 加 COOP/COEP 响应头
3. 放开 `forGameType('unity-webgl')` 实现

## 风险

- Ruffle 对 AS3 游戏兼容度约 80%，部分大型 Flash 游戏可能渲染异常
- Ruffle 不支持 Flash Local Shared Object，依赖存档的游戏会丢进度
- SWF 内部硬编码的外部资源 URL 可能失效（跨域或链接失效），需接受部分游戏不可玩
- ruffle.wasm 约 5MB，会增加 Flutter App 安装包体积
