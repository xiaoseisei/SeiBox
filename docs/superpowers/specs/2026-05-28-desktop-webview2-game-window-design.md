# 桌面端原生 WebView2 游戏窗口设计方案

## 问题

当前 SeiBox 桌面端（Windows / Linux）启动游戏时，直接调起系统浏览器（`cmd /c start`），存在以下问题：

1. **浏览器外壳干扰沉浸感**：地址栏、标签页、书签栏无法隐藏，不像"游戏启动器"
2. **Flash 游戏画面过小**：Ruffle shell HTML 的 `<embed>` 元素未自适应铺满，640x480 SWF 在高分辨率屏幕上只有一小块
3. **SeiBox App 与游戏分离**：用户在 SeiBox 里看到一张"游戏已在浏览器中打开"的卡片，需要手动切到浏览器窗口，体验割裂

## 目标

- Windows 端：点击"启动"后弹出独立无边框窗口，内嵌 WebView2 加载游戏，像 Steam 启动游戏一样
- Flash 游戏画面自适应铺满窗口
- Linux 端：暂维持系统浏览器方案不变，后续迭代

## 架构

```
Flutter (Dart)                               Native (C++/Win32)
────────────────                        ──────────────────────────
GameWebViewScreen                       windows/runner/
     │                                       │
     │  MethodChannel                        │
     │  "com.seibox/game-shell"             │
     ├──────────────────────────────────────►│
     │  args: {                               │  创建无边框窗口
     │    url,                                │  ├─ WS_POPUP 无边框
     │    title,                              │  ├─ 顶部 30px 自定义标题栏 (游戏名 + X)
     │    width, height                       │  ├─ WebView2 全窗填充
     │  }                                     │  └─ 加载游戏URL
     │                    ◄──────────────────│
     │  result: {                             │
     │    status: "closed" / "error"         │
     │  }                                     │
```

## 改动范围

### 模块 1：`GameWebViewScreen` — 桌面端路径切换

文件：`app/lib/presentation/webview/game_webview_screen.dart`

- 新增 MethodChannel `com.seibox/game-shell`
- `_openInDesktopShell(url, title, width, height)` 替代 `_openInSystemBrowser(url)`
- 调用 native 创建 WebView2 窗口
- fallback：native 调用失败时降级到 `_openInSystemBrowser`
- 游戏启动后 SeiBox 页面自动返回（`Navigator.pop`），不显示"已在浏览器打开"卡片

### 模块 2：Windows 原生层 — WebView2 窗口

新文件：`windows/runner/game_shell_window.h`
新文件：`windows/runner/game_shell_window.cpp`

窗口规格：

- 窗口风格：`WS_POPUP` 无边框，初始尺寸 1024×768，可缩放
- 顶部 30px 自定义标题栏：背景色 `#1a1a2e`，左侧游戏名白色，右侧 [✕] 关闭按钮
- 可使用系统托盘图标区对应样式，支持拖动窗口
- WebView2 控件填充标题栏下方区域，随窗口 resize
- 窗口关闭时通知 Dart 端（MethodChannel result）

WebView2 初始化：

- `CreateCoreWebView2EnvironmentWithOptions` 创建环境
- `ICoreWebView2Controller` 设置控件边界填充客户区
- `ICoreWebView2Settings` 禁用 DevTools（`AreDevToolsEnabled = FALSE`）
- `Navigate` 加载游戏 URL

依赖：修改 `windows/runner/CMakeLists.txt`，引入 WebView2 NuGet 包

### 模块 3：`RuffleShellGenerator` — Flash 画面自适应

文件：`app/lib/core/game_container/ruffle_shell_generator.dart`

CSS 修改：

```css
/* 之前 */
embed, object { max-width: 100vw; max-height: 100vh; }

/* 之后 */
embed, object {
  width: 100%;
  height: 100%;
}
```

配合 `scale="showAll"` 使 SWF 在保持宽高比的前提下撑满容器。

## 降级策略

| 场景                    | 行为                                                         |
| ----------------------- | ------------------------------------------------------------ |
| WebView2 Runtime 未安装 | MethodChannel 返回 error，回退到系统浏览器                   |
| Linux 平台              | 不受影响，维持 `_openInSystemBrowser`                      |
| 游戏关闭                | WebView2 窗口销毁，MethodChannel 返回 `{status: "closed"}` |

## 不做

- Linux 原生窗口：后续迭代
- 窗口内游戏控制栏（缩放/重玩/全屏）：后续迭代
- 窗口尺寸记忆/持久化：后续迭代
- 多显示器适配：首次默认 1024×768，用户手动调整

## 验收标准

1. Windows 桌面点击"启动"→ 弹出无边框窗口，无地址栏/标签页
2. 窗口显示游戏名 + 关闭按钮，可拖动
3. H5 游戏在窗口内正常运行
4. Flash 游戏（Ruffle）自适应铺满窗口
5. 关闭窗口 → SeiBox 回到大厅
6. WebView2 未安装时自动降级到系统浏览器
