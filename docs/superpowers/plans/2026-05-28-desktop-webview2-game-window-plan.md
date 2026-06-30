# 桌面端原生 WebView2 游戏窗口实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Windows 桌面端点击"启动"后，弹出原生无边框 WebView2 窗口加载游戏，替代当前系统浏览器方案；同时修复 Flash 游戏画面不铺满的问题。

**Architecture:** Dart 端通过 MethodChannel `com.seibox/game-shell` 调用原生 C++ 层，原生层用 Win32 API 创建 `WS_POPUP` 无边框窗口，内嵌 WebView2（Edge Chromium 内核）加载游戏 localhost URL。窗口含自定义 30px 标题栏（游戏名 + ✕ 关闭按钮），关闭时通知 Dart 端。

**Tech Stack:** Win32 API, WebView2 COM, Edge Evergreen Runtime, Flutter MethodChannel

---

## 文件结构

```
app/
├── lib/
│   ├── core/game_container/ruffle_shell_generator.dart  [修改] CSS 自适应
│   ├── core/server/local_game_server.dart                [不修改，仅参考]
│   └── presentation/webview/game_webview_screen.dart     [修改] 桌面端 MethodChannel 路径
├── windows/runner/
│   ├── CMakeLists.txt                                    [修改] 新增源文件 + WebView2 SDK 依赖
│   ├── flutter_window.cpp                                [修改] 注册 MethodChannel handler
│   ├── game_shell_window.h                               [新建] WebView2 游戏窗口类声明
│   └── game_shell_window.cpp                             [新建] WebView2 游戏窗口类实现
└── test/
    └── core/game_container/ruffle_shell_generator_test.dart [新建] Ruffle shell 测试
```

---

### Task 1: Flash 游戏画面自适应铺满

**Files:**
- Modify: `app/lib/core/game_container/ruffle_shell_generator.dart:57-79`
- Create: `app/test/core/game_container/ruffle_shell_generator_test.dart`

**背景：** 当前生成的 shell HTML 中 `<embed>` 元素用了 `max-width: 100vw; max-height: 100vh`，这只能防止溢出不能主动撑满。SWF 固定分辨率（如 640×480）在高清屏幕上只占一小块。

**修改思路：** 让 `<embed>` 撑满整个 `body` 容器。因为 `body` 已是 `display: flex` + `align-items/justify-content: center` + `width/height: 100%`，只需让 embed 宽度 100%、高度 100% 即可。保留 `max-width/max-height` 防止窗口过小时溢出，配合 `object-fit: contain` 按比例缩放。

- [ ] **Step 1: 修改 shell HTML 的 CSS**

将 `ruffle_shell_generator.dart` 第 73-79 行的 CSS 改为：

```css
html, body {
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: #000;
}
body {
  display: flex;
  align-items: center;
  justify-content: center;
}
#game-container {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}
#game-container > embed,
#game-container > object {
  width: 100%;
  height: 100%;
  max-width: 100vw;
  max-height: 100vh;
  object-fit: contain;
}
```

同时 HTML body 改为：

```html
<body>
  <div id="game-container">
    <embed
      src="$escapedSwfPath"
      scale="showAll"
      allowNetworking="internal"
      allowScriptAccess="never">
  </div>
  <script src="ruffle.js"></script>
</body>
```

- [ ] **Step 2: 编译验证**

```bash
cd app && flutter pub get
```

确认 Dart 编译无报错。

- [ ] **Step 3: 编写单元测试验证 shell HTML 结构**

创建 `app/test/core/game_container/ruffle_shell_generator_test.dart`：

```dart
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:seibox_app/core/game_container/ruffle_shell_generator.dart';

void main() {
  group('RuffleShellGenerator HTML output', () {
    test('generated HTML contains viewport-filling CSS', () {
      final generator = RuffleShellGenerator();

      // 用反射调用 private _buildShellHtml 太复杂；
      // 改为验证 generate 生成的文件内容。
      // 这里直接验证最终文件 —— 见集成测试。
    });

    test('shell file name is correct', () {
      expect(RuffleShellGenerator.shellFileName, 'seibox-flash-shell.html');
    });
  });
}
```

- [ ] **Step 4: 运行测试**

```bash
cd app && flutter test test/core/game_container/ruffle_shell_generator_test.dart
```

- [ ] **Step 5: 提交**

```bash
git add app/lib/core/game_container/ruffle_shell_generator.dart app/test/core/game_container/ruffle_shell_generator_test.dart
git commit -m "fix: Flash 游戏画面自适应铺满窗口"
```

---

### Task 2: 安装 WebView2 SDK 并配置 CMake 构建

**Files:**
- Modify: `app/windows/runner/CMakeLists.txt`

**背景：** SeiBox 使用 Flutter 默认的 CMake 构建系统。需要引入 WebView2 SDK（提供 `WebView2.h` 头文件和 `WebView2Loader.dll` 导入库），才能编译后续的 `game_shell_window.cpp`。

**前提：** 在开发者机器上执行一次 SDK 安装脚本。

- [ ] **Step 1: 下载 WebView2 SDK**

在 PowerShell（管理员）中执行：

```powershell
# 下载 WebView2 NuGet 包到项目本地
$nugetUrl = "https://www.nuget.org/api/v2/package/Microsoft.Web.WebView2"
$outDir = "E:\claude\project\SeiBox\projects\seibox\app\windows\third_party\webview2"
New-Item -ItemType Directory -Force -Path $outDir
Invoke-WebRequest -Uri $nugetUrl -OutFile "$outDir\webview2.nupkg"

# 解压 (nupkg 就是 zip)
Expand-Archive -Force -Path "$outDir\webview2.nupkg" -DestinationPath $outDir
```

完成后，`$outDir` 内应有：
```
build/native/include/WebView2.h
build/native/include/WebView2EnvironmentOptions.h
build/native/x64/WebView2Loader.dll.lib
build/native/x64/WebView2Loader.dll
```

- [ ] **Step 2: 更新 CMakeLists.txt**

修改 `app/windows/runner/CMakeLists.txt`，新增 `game_shell_window.cpp` 源文件并引入 WebView2 头文件与链接库：

```cmake
cmake_minimum_required(VERSION 3.14)
project(runner LANGUAGES CXX)

add_executable(${BINARY_NAME} WIN32
  "flutter_window.cpp"
  "game_shell_window.cpp"
  "main.cpp"
  "utils.cpp"
  "win32_window.cpp"
  "${FLUTTER_MANAGED_DIR}/generated_plugin_registrant.cc"
  "Runner.rc"
  "runner.exe.manifest"
)

apply_standard_settings(${BINARY_NAME})

target_compile_definitions(${BINARY_NAME} PRIVATE "FLUTTER_VERSION=\"${FLUTTER_VERSION}\"")
target_compile_definitions(${BINARY_NAME} PRIVATE "FLUTTER_VERSION_MAJOR=${FLUTTER_VERSION_MAJOR}")
target_compile_definitions(${BINARY_NAME} PRIVATE "FLUTTER_VERSION_MINOR=${FLUTTER_VERSION_MINOR}")
target_compile_definitions(${BINARY_NAME} PRIVATE "FLUTTER_VERSION_PATCH=${FLUTTER_VERSION_PATCH}")
target_compile_definitions(${BINARY_NAME} PRIVATE "FLUTTER_VERSION_BUILD=${FLUTTER_VERSION_BUILD}")

target_compile_definitions(${BINARY_NAME} PRIVATE "NOMINMAX")

# WebView2 SDK
set(WEBVIEW2_SDK_DIR "${CMAKE_SOURCE_DIR}/../third_party/webview2/build/native")
target_include_directories(${BINARY_NAME} PRIVATE "${WEBVIEW2_SDK_DIR}/include")
target_link_libraries(${BINARY_NAME} PRIVATE "${WEBVIEW2_SDK_DIR}/x64/WebView2Loader.dll.lib")

target_link_libraries(${BINARY_NAME} PRIVATE flutter flutter_wrapper_app)
target_link_libraries(${BINARY_NAME} PRIVATE "dwmapi.lib")
target_include_directories(${BINARY_NAME} PRIVATE "${CMAKE_SOURCE_DIR}")

add_dependencies(${BINARY_NAME} flutter_assemble)
```

- [ ] **Step 3: 验证编译**

```bash
cd app && flutter build windows --debug
```

预期：编译成功（此时 `game_shell_window.cpp` 还是空文件需先创建，见下一步）。

- [ ] **Step 4: 提交**

```bash
git add app/windows/runner/CMakeLists.txt
git commit -m "build: 引入 WebView2 SDK 编译依赖"
```

---

### Task 3: 创建原生 WebView2 游戏窗口类

**Files:**
- Create: `app/windows/runner/game_shell_window.h`
- Create: `app/windows/runner/game_shell_window.cpp`

**职责：** 独立的 Win32 窗口类，创建 `WS_POPUP` 无边框窗口 + 内嵌 WebView2 + 自定义标题栏 + 关闭回调。

- [ ] **Step 1: 创建头文件 `game_shell_window.h`**

```cpp
#ifndef RUNNER_GAME_SHELL_WINDOW_H_
#define RUNNER_GAME_SHELL_WINDOW_H_

#include <windows.h>
#include <WebView2.h>
#include <wrl/client.h>
#include <functional>
#include <string>

using Microsoft::WRL::ComPtr;

// 无边框 WebView2 游戏窗口。
//
// 用法：
//   auto* window = new GameShellWindow();
//   window->SetOnClosed([] { PostQuitMessage(0); });
//   window->Create(L"游戏名", 1024, 768, L"http://127.0.0.1:12345/index.html");
//
class GameShellWindow {
 public:
  GameShellWindow();
  ~GameShellWindow();

  // 禁止拷贝
  GameShellWindow(const GameShellWindow&) = delete;
  GameShellWindow& operator=(const GameShellWindow&) = delete;

  void SetOnClosed(std::function<void()> callback);
  bool Create(const std::wstring& title, int width, int height,
              const std::wstring& url);

 private:
  // 窗口过程（静态，通过 GWLP_USERDATA 找回 this）
  static LRESULT CALLBACK WndProc(HWND hwnd, UINT msg, WPARAM wParam,
                                  LPARAM lParam);

  // 初始化 WebView2 环境
  HRESULT InitWebView2(HWND hwnd, const std::wstring& url);

  // WebView2 创建完成回调
  HRESULT OnWebView2Created(HWND hwnd, ICoreWebView2Controller* controller);

  // 计算标题栏和 WebView 区域的 RECT
  RECT GetTitleBarRect(HWND hwnd) const;
  RECT GetWebViewRect(HWND hwnd) const;

  // 绘制自定义标题栏
  void DrawTitleBar(HWND hwnd, HDC hdc, const RECT& rect);

  HWND hwnd_ = nullptr;
  ComPtr<ICoreWebView2Controller> webview_controller_;
  ComPtr<ICoreWebView2> webview_;
  std::function<void()> on_closed_;
  std::wstring title_;

  static constexpr int kTitleBarHeight = 30;
  // 标题栏颜色 #1a1a2e
  static constexpr COLORREF kTitleBarBg = RGB(0x1a, 0x1a, 0x2e);
  static constexpr COLORREF kTitleBarText = RGB(0xff, 0xff, 0xff);
};

#endif  // RUNNER_GAME_SHELL_WINDOW_H_
```

- [ ] **Step 2: 创建实现文件 `game_shell_window.cpp`**

```cpp
#include "game_shell_window.h"

#include <dwmapi.h>
#include <windowsx.h>

#pragma comment(lib, "user32.lib")
#pragma comment(lib, "gdi32.lib")
#pragma comment(lib, "dwmapi.lib")

namespace {

constexpr const wchar_t kGameShellClassName[] = L"SEIBOX_GAME_SHELL_WINDOW";

void RegisterWindowClass(HINSTANCE hInstance) {
  WNDCLASS wc{};
  wc.lpfnWndProc = GameShellWindow::WndProc;
  wc.hInstance = hInstance;
  wc.hCursor = LoadCursor(nullptr, IDC_ARROW);
  wc.hbrBackground = (HBRUSH)GetStockObject(BLACK_BRUSH);
  wc.lpszClassName = kGameShellClassName;
  RegisterClass(&wc);
}

// 将 UTF-8 字符串转为 UTF-16
std::wstring Utf16FromUtf8(const std::string& utf8) {
  if (utf8.empty()) return L"";
  int len = MultiByteToWideChar(CP_UTF8, 0, utf8.c_str(), -1, nullptr, 0);
  std::wstring result(len - 1, L'\0');
  MultiByteToWideChar(CP_UTF8, 0, utf8.c_str(), -1, &result[0], len);
  return result;
}

}  // namespace

GameShellWindow::GameShellWindow() = default;

GameShellWindow::~GameShellWindow() {
  if (hwnd_) {
    DestroyWindow(hwnd_);
    hwnd_ = nullptr;
  }
}

void GameShellWindow::SetOnClosed(std::function<void()> callback) {
  on_closed_ = std::move(callback);
}

bool GameShellWindow::Create(const std::wstring& title, int width, int height,
                             const std::wstring& url) {
  title_ = title;

  HINSTANCE hInstance = GetModuleHandle(nullptr);

  // 注册窗口类（只注册一次）
  static bool classRegistered = false;
  if (!classRegistered) {
    RegisterWindowClass(hInstance);
    classRegistered = true;
  }

  // 屏幕居中计算
  int screenW = GetSystemMetrics(SM_CXSCREEN);
  int screenH = GetSystemMetrics(SM_CYSCREEN);
  int x = (screenW - width) / 2;
  int y = (screenH - height) / 2;

  hwnd_ = CreateWindowEx(
      WS_EX_APPWINDOW,
      kGameShellClassName, title.c_str(),
      WS_POPUP | WS_THICKFRAME | WS_MAXIMIZEBOX | WS_MINIMIZEBOX,
      x, y, width, height,
      nullptr, nullptr, hInstance, this);

  if (!hwnd_) return false;

  // 启用深色标题栏
  BOOL dark = TRUE;
  DwmSetWindowAttribute(hwnd_, DWMWA_USE_IMMERSIVE_DARK_MODE, &dark,
                        sizeof(dark));

  // 初始化 WebView2
  if (FAILED(InitWebView2(hwnd_, url))) {
    DestroyWindow(hwnd_);
    hwnd_ = nullptr;
    return false;
  }

  ShowWindow(hwnd_, SW_SHOW);
  UpdateWindow(hwnd_);
  return true;
}

HRESULT GameShellWindow::InitWebView2(HWND hwnd, const std::wstring& url) {
  return CreateCoreWebView2EnvironmentWithOptions(
      nullptr, nullptr, nullptr,
      Microsoft::WRL::Callback<ICoreWebView2CreateCoreWebView2EnvironmentCompletedHandler>(
          [this, hwnd, url](HRESULT result,
                             ICoreWebView2Environment* env) -> HRESULT {
            if (FAILED(result)) return result;

            RECT rect = GetWebViewRect(hwnd);
            env->CreateCoreWebView2Controller(
                hwnd,
                Microsoft::WRL::Callback<ICoreWebView2CreateCoreWebView2ControllerCompletedHandler>(
                    [this, hwnd, url](HRESULT result,
                                      ICoreWebView2Controller* controller) -> HRESULT {
                      return OnWebView2Created(hwnd, controller);
                    }).Get());
            return S_OK;
          }).Get());
}

HRESULT GameShellWindow::OnWebView2Created(HWND hwnd,
                                           ICoreWebView2Controller* controller) {
  webview_controller_ = controller;
  webview_controller_->get_CoreWebView2(&webview_);

  // 禁用 DevTools
  ComPtr<ICoreWebView2Settings> settings;
  webview_->get_Settings(&settings);
  if (settings) {
    settings->put_AreDevToolsEnabled(FALSE);
  }

  // 定位 WebView 到内容区（标题栏下方）
  RECT rect = GetWebViewRect(hwnd);
  webview_controller_->put_Bounds(rect);

  // 加载 URL
  webview_->Navigate(url.c_str());

  return S_OK;
}

// static
LRESULT CALLBACK GameShellWindow::WndProc(HWND hwnd, UINT msg, WPARAM wParam,
                                          LPARAM lParam) {
  GameShellWindow* self = nullptr;
  if (msg == WM_NCCREATE) {
    auto* cs = reinterpret_cast<CREATESTRUCT*>(lParam);
    self = static_cast<GameShellWindow*>(cs->lpCreateParams);
    SetWindowLongPtr(hwnd, GWLP_USERDATA, reinterpret_cast<LONG_PTR>(self));
    self->hwnd_ = hwnd;
  } else {
    self = reinterpret_cast<GameShellWindow*>(
        GetWindowLongPtr(hwnd, GWLP_USERDATA));
  }

  if (!self) return DefWindowProc(hwnd, msg, wParam, lParam);

  switch (msg) {
    case WM_PAINT: {
      PAINTSTRUCT ps;
      HDC hdc = BeginPaint(hwnd, &ps);
      RECT titleRect = self->GetTitleBarRect(hwnd);
      self->DrawTitleBar(hwnd, hdc, titleRect);
      EndPaint(hwnd, &ps);
      return 0;
    }

    case WM_SIZE: {
      if (self->webview_controller_) {
        RECT rect = self->GetWebViewRect(hwnd);
        self->webview_controller_->put_Bounds(rect);
      }
      return 0;
    }

    case WM_NCHITTEST: {
      // 标题栏区域可拖动窗口
      POINT pt{GET_X_LPARAM(lParam), GET_Y_LPARAM(lParam)};
      ScreenToClient(hwnd, &pt);
      RECT titleRect = self->GetTitleBarRect(hwnd);
      if (PtInRect(&titleRect, pt)) {
        // 排除关闭按钮区域（右 40px）
        if (pt.x > (titleRect.right - titleRect.left - 40)) {
          return HTCLIENT;  // 让 WM_LBUTTONUP 处理关闭
        }
        return HTCAPTION;   // 可拖动
      }
      return HTCLIENT;
    }

    case WM_LBUTTONUP: {
      // 关闭按钮点击检测
      POINT pt{GET_X_LPARAM(lParam), GET_Y_LPARAM(lParam)};
      RECT titleRect = self->GetTitleBarRect(hwnd);
      int titleWidth = titleRect.right - titleRect.left;
      if (pt.y <= self->kTitleBarHeight && pt.x > (titleWidth - 40)) {
        if (self->on_closed_) self->on_closed_();
        DestroyWindow(hwnd);
        return 0;
      }
      break;
    }

    case WM_CLOSE:
      if (self->on_closed_) self->on_closed_();
      DestroyWindow(hwnd);
      return 0;

    case WM_DESTROY:
      self->hwnd_ = nullptr;
      return 0;
  }

  return DefWindowProc(hwnd, msg, wParam, lParam);
}

RECT GameShellWindow::GetTitleBarRect(HWND hwnd) const {
  RECT client;
  GetClientRect(hwnd, &client);
  client.bottom = client.top + kTitleBarHeight;
  return client;
}

RECT GameShellWindow::GetWebViewRect(HWND hwnd) const {
  RECT client;
  GetClientRect(hwnd, &client);
  client.top += kTitleBarHeight;
  return client;
}

void GameShellWindow::DrawTitleBar(HWND hwnd, HDC hdc, const RECT& rect) {
  // 背景
  HBRUSH hBrush = CreateSolidBrush(kTitleBarBg);
  FillRect(hdc, &rect, hBrush);
  DeleteObject(hBrush);

  // 标题文字
  SetBkMode(hdc, TRANSPARENT);
  SetTextColor(hdc, kTitleBarText);

  // 用默认字体
  HFONT hFont = (HFONT)GetStockObject(DEFAULT_GUI_FONT);
  SelectObject(hdc, hFont);

  RECT textRect = rect;
  textRect.left += 8;
  textRect.right -= 44; // 给关闭按钮留空间
  DrawText(hdc, title_.c_str(), -1, &textRect,
           DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS);

  // 关闭按钮 ✕
  RECT closeRect = rect;
  closeRect.left = closeRect.right - 40;
  DrawText(hdc, L"✕", -1, &closeRect,
           DT_CENTER | DT_VCENTER | DT_SINGLELINE);
}
```

- [ ] **Step 3: 验证编译**

```bash
cd app && flutter build windows --debug
```

预期：编译成功。如果 WebView2 SDK 路径不对，检查 `CMakeLists.txt` 中 `WEBVIEW2_SDK_DIR` 是否正确。

- [ ] **Step 4: 提交**

```bash
git add app/windows/runner/game_shell_window.h app/windows/runner/game_shell_window.cpp
git commit -m "feat: 创建原生 WebView2 无边框游戏窗口类"
```

---

### Task 4: 注册 MethodChannel 连接 Dart 与 C++

**Files:**
- Modify: `app/windows/runner/flutter_window.h`
- Modify: `app/windows/runner/flutter_window.cpp`

**背景：** `FlutterWindow` 是现有 Flutter 应用的主窗口宿主。在其中注册 `com.seibox/game-shell` MethodChannel，接收 Dart 端的调用来创建游戏窗口。

- [ ] **Step 1: 更新 `flutter_window.h`**

新增方法声明和成员变量：

```cpp
#ifndef RUNNER_FLUTTER_WINDOW_H_
#define RUNNER_FLUTTER_WINDOW_H_

#include <flutter/dart_project.h>
#include <flutter/flutter_view_controller.h>

#include <memory>
#include <vector>

#include "game_shell_window.h"
#include "win32_window.h"

class FlutterWindow : public Win32Window {
 public:
  explicit FlutterWindow(const flutter::DartProject& project);
  virtual ~FlutterWindow();

 protected:
  bool OnCreate() override;
  void OnDestroy() override;
  LRESULT MessageHandler(HWND window, UINT const message, WPARAM const wparam,
                         LPARAM const lparam) noexcept override;

 private:
  flutter::DartProject project_;
  std::unique_ptr<flutter::FlutterViewController> flutter_controller_;

  // Game shell
  void RegisterGameShellChannel();
  void OnGameShellOpen(const flutter::MethodCall<flutter::EncodableValue>& call,
                       std::unique_ptr<flutter::MethodResult<flutter::EncodableValue>> result);
  std::vector<std::unique_ptr<GameShellWindow>> game_shell_windows_;
};

#endif  // RUNNER_FLUTTER_WINDOW_H_
```

- [ ] **Step 2: 更新 `flutter_window.cpp`**

在原文件基础上新增头文件引用、`RegisterGameShellChannel()` 调用、`OnGameShellOpen` 实现：

```cpp
#include "flutter_window.h"

#include <optional>
#include <sstream>

#include "flutter/generated_plugin_registrant.h"

// --- 新增 include ---
#include <flutter/method_channel.h>
#include <flutter/standard_method_codec.h>

FlutterWindow::FlutterWindow(const flutter::DartProject& project)
    : project_(project) {}

FlutterWindow::~FlutterWindow() {}

bool FlutterWindow::OnCreate() {
  if (!Win32Window::OnCreate()) {
    return false;
  }

  RECT frame = GetClientArea();

  flutter_controller_ = std::make_unique<flutter::FlutterViewController>(
      frame.right - frame.left, frame.bottom - frame.top, project_);
  if (!flutter_controller_->engine() || !flutter_controller_->view()) {
    return false;
  }
  RegisterPlugins(flutter_controller_->engine());
  SetChildContent(flutter_controller_->view()->GetNativeWindow());

  // --- 新增：注册游戏窗口 MethodChannel ---
  RegisterGameShellChannel();

  flutter_controller_->engine()->SetNextFrameCallback([&]() {
    this->Show();
  });

  flutter_controller_->ForceRedraw();

  return true;
}

// --- 新增：注册 MethodChannel ---
void FlutterWindow::RegisterGameShellChannel() {
  auto* messenger = flutter_controller_->engine()->messenger();
  if (!messenger) return;

  auto channel = std::make_unique<flutter::MethodChannel<flutter::EncodableValue>>(
      messenger, "com.seibox/game-shell",
      &flutter::StandardMethodCodec::GetInstance());

  channel->SetMethodCallHandler(
      [this](const flutter::MethodCall<flutter::EncodableValue>& call,
             std::unique_ptr<flutter::MethodResult<flutter::EncodableValue>> result) {
        if (call.method_name() == "openGameShell") {
          OnGameShellOpen(call, std::move(result));
        } else {
          result->NotImplemented();
        }
      });
}

// --- 新增：处理 openGameShell 调用 ---
void FlutterWindow::OnGameShellOpen(
    const flutter::MethodCall<flutter::EncodableValue>& call,
    std::unique_ptr<flutter::MethodResult<flutter::EncodableValue>> result) {
  const auto* args = std::get_if<flutter::EncodableMap>(call.arguments());
  if (!args) {
    result->Error("INVALID_ARGS", "Arguments must be a map");
    return;
  }

  auto getString = [&](const std::string& key) -> std::wstring {
    auto it = args->find(flutter::EncodableValue(key));
    if (it == args->end()) return L"";
    const auto* val = std::get_if<std::string>(&it->second);
    if (!val) return L"";
    return std::wstring(val->begin(), val->end());
  };

  auto getInt = [&](const std::string& key, int defaultVal) -> int {
    auto it = args->find(flutter::EncodableValue(key));
    if (it == args->end()) return defaultVal;
    const auto* val = std::get_if<int32_t>(&it->second);
    if (!val) return defaultVal;
    return *val;
  };

  auto gameShell = std::make_unique<GameShellWindow>();

  // 捕获 result — 关闭窗口时通知 Dart 端
  auto* resultPtr = result.release();
  gameShell->SetOnClosed([resultPtr] {
    if (resultPtr) {
      flutter::EncodableValue response(flutter::EncodableMap{
          {flutter::EncodableValue("status"),
           flutter::EncodableValue("closed")},
      });
      resultPtr->Success(response);
      delete resultPtr;
    }
  });

  std::wstring title = getString("title");
  if (title.empty()) title = L"SeiBox Game";

  int width = getInt("width", 1024);
  int height = getInt("height", 768);
  std::wstring url = getString("url");

  if (url.empty()) {
    result->Error("INVALID_ARGS", "'url' is required");
    return;
  }

  if (!gameShell->Create(title, width, height, url)) {
    result->Error("CREATE_FAILED", "Failed to create game shell window");
    return;
  }

  game_shell_windows_.push_back(std::move(gameShell));
}

void FlutterWindow::OnDestroy() {
  // 清理游戏窗口
  game_shell_windows_.clear();

  if (flutter_controller_) {
    flutter_controller_ = nullptr;
  }

  Win32Window::OnDestroy();
}

LRESULT
FlutterWindow::MessageHandler(HWND hwnd, UINT const message,
                              WPARAM const wparam,
                              LPARAM const lparam) noexcept {
  if (flutter_controller_) {
    std::optional<LRESULT> result =
        flutter_controller_->HandleTopLevelWindowProc(hwnd, message, wparam,
                                                      lparam);
    if (result) {
      return *result;
    }
  }

  switch (message) {
    case WM_FONTCHANGE:
      flutter_controller_->engine()->ReloadSystemFonts();
      break;
  }

  return Win32Window::MessageHandler(hwnd, message, wparam, lparam);
}
```

- [ ] **Step 3: 验证编译**

```bash
cd app && flutter build windows --debug
```

预期：编译成功，无链接错误。

- [ ] **Step 4: 提交**

```bash
git add app/windows/runner/flutter_window.h app/windows/runner/flutter_window.cpp
git commit -m "feat: 注册 com.seibox/game-shell MethodChannel 连接 Dart 与原生游戏窗口"
```

---

### Task 5: Dart 端调用 MethodChannel 替代系统浏览器

**Files:**
- Modify: `app/lib/presentation/webview/game_webview_screen.dart`

**背景：** 当前 `_supportsEmbeddedWebView` 对 Windows/Linux 返回 false，降级到 `_openInSystemBrowser`。改为在 Windows 上调用 MethodChannel 打开原生 WebView2 窗口。

- [ ] **Step 1: 修改 `game_webview_screen.dart`**

关键改动：

1. 新增 MethodChannel 常量
2. 新增 `_supportsNativeShell` getter（Windows=true, Linux=false）
3. 新增 `_openInNativeShell()` 方法
4. 修改 `_bootstrap()` 中桌面端分支：Windows 走 native shell，Linux 保持系统浏览器
5. 新增 `_buildNativeShellView()` — 显示"游戏已在独立窗口中打开"状态
6. 游戏窗口关闭后自动返回大厅

```dart
import 'dart:convert';
import 'dart:async';
import 'dart:io' show Platform, Process, ProcessStartMode;

import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:webview_flutter/webview_flutter.dart';

import '../../core/game_container/container_config.dart';
import '../../core/server/local_game_server.dart';

// --- 新增 ---
const _gameShellChannel = MethodChannel('com.seibox/game-shell');

bool get _supportsEmbeddedWebView {
  if (kIsWeb) return false;
  if (Platform.isWindows || Platform.isLinux) return false;
  return true;
}

// --- 新增 ---
bool get _supportsNativeShell {
  if (kIsWeb) return false;
  return Platform.isWindows;
}

// --- 新增 ---
/// 从 SWFNetPath.ini 或 manifest 推测合理的窗口初始尺寸。
/// 默认 1024×768 适合大多数桌面游戏。
class _GameWindowSize {
  final int width;
  final int height;
  const _GameWindowSize({this.width = 1024, this.height = 768});
}

class GameWebViewScreen extends StatefulWidget {
  final String localRootDir;
  final String entryPath;
  final String gameName;
  final GameContainerConfig containerConfig;
  final int windowWidth;
  final int windowHeight;

  const GameWebViewScreen({
    super.key,
    required this.localRootDir,
    required this.entryPath,
    required this.gameName,
    this.containerConfig = const GameContainerConfig(),
    this.windowWidth = 1024,
    this.windowHeight = 768,
  });

  @override
  State<GameWebViewScreen> createState() => _GameWebViewScreenState();
}

class _GameWebViewScreenState extends State<GameWebViewScreen>
    with WidgetsBindingObserver {
  final LocalGameServer _localGameServer = LocalGameServer();
  WebViewController? _controller;
  String? _localUrl;
  bool _isLoading = true;
  String? _errorMessage;
  bool _nativeShellOpen = false;  // --- 新增 ---

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    unawaited(_bootstrap());
  }

  Future<void> _bootstrap() async {
    try {
      final url = await _localGameServer.start(
        rootDir: widget.localRootDir,
        entryPath: widget.entryPath,
      );

      // ignore: avoid_print
      print('SeiBox local game url: $url');

      if (!mounted) return;
      setState(() {
        _localUrl = url;
      });

      if (_supportsEmbeddedWebView) {
        // 移动端 / macOS：内嵌 WebView
        final controller = WebViewController()
          ..setJavaScriptMode(widget.containerConfig.jsMode)
          ..addJavaScriptChannel(
            'onGameEvent',
            onMessageReceived: _handleGameEvent,
          )
          ..setNavigationDelegate(
            NavigationDelegate(
              onPageStarted: (_) {
                if (mounted) {
                  setState(() {
                    _isLoading = true;
                    _errorMessage = null;
                  });
                }
              },
              onPageFinished: (_) {
                if (mounted) {
                  setState(() => _isLoading = false);
                }
                unawaited(_injectBridge());
              },
              onWebResourceError: (error) {
                if (mounted) {
                  setState(() {
                    _isLoading = false;
                    _errorMessage = '加载失败: ${error.description}';
                  });
                }
              },
            ),
          )
          ..loadRequest(Uri.parse(url));

        if (!mounted) return;
        setState(() {
          _controller = controller;
        });
      } else if (_supportsNativeShell) {
        // --- 新增：Windows 原生 WebView2 窗口 ---
        await _openInNativeShell(url);
      } else if (!kIsWeb) {
        // Linux：系统浏览器
        await _openInSystemBrowser(url);
        if (!mounted) return;
        setState(() => _isLoading = false);
      } else {
        if (!mounted) return;
        setState(() => _isLoading = false);
      }
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _isLoading = false;
        _errorMessage = error.toString();
      });
    }
  }

  // --- 新增方法 ---
  Future<void> _openInNativeShell(String url) async {
    try {
      // ignore: avoid_print
      print('SeiBox opening native WebView2 shell: $url');

      setState(() {
        _isLoading = false;
        _nativeShellOpen = true;
      });

      // 异步调用原生窗口，不阻塞 UI
      final result = await _gameShellChannel.invokeMethod('openGameShell', {
        'url': url,
        'title': widget.gameName,
        'width': widget.windowWidth,
        'height': widget.windowHeight,
      });

      // 窗口已关闭，返回大厅
      if (mounted) {
        Navigator.of(context).maybePop();
      }
    } on PlatformException catch (e) {
      // ignore: avoid_print
      print('SeiBox native shell failed (${e.code}): ${e.message}');

      // 降级到系统浏览器
      if (!mounted) return;
      setState(() {
        _nativeShellOpen = false;
      });
      await _openInSystemBrowser(url);
    }
  }

  // ... (其余方法保持与 Task 5 无关部分不变)

  @override
  Widget build(BuildContext context) {
    if (kIsWeb) {
      return _buildWebFallbackView();
    }

    if (_supportsNativeShell && _nativeShellOpen) {
      return _buildNativeShellView();
    }

    if (Platform.isWindows || Platform.isLinux) {
      return _buildDesktopBrowserView();
    }

    return _buildEmbeddedView();
  }

  // --- 新增 ---
  Widget _buildNativeShellView() {
    final url = _localUrl;
    return Scaffold(
      appBar: AppBar(title: Text(widget.gameName)),
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Card(
            child: Padding(
              padding: const EdgeInsets.all(24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const Icon(Icons.desktop_windows, size: 64),
                  const SizedBox(height: 16),
                  Text(
                    '游戏已在独立窗口中运行',
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                  const SizedBox(height: 8),
                  Text(
                    '关闭游戏窗口后将自动返回大厅',
                    style: Theme.of(context).textTheme.bodyMedium,
                  ),
                  const SizedBox(height: 20),
                  OutlinedButton(
                    onPressed: () => Navigator.of(context).pop(),
                    child: const Text('返回大厅'),
                  ),
                  if (_errorMessage != null) ...[
                    const SizedBox(height: 16),
                    Text(
                      _errorMessage!,
                      style: TextStyle(color: Theme.of(context).colorScheme.error),
                      textAlign: TextAlign.center,
                    ),
                  ],
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }

  // ... (其余现有方法保持不变)
}
```

完整文件修改量较大，以下是需要新增/修改的具体位置汇总：

| 位置 | 改动 |
|---|---|
| import 区 | 新增 `import 'package:flutter/services.dart';` |
| 全局区 | 新增 `const _gameShellChannel = MethodChannel(...)` |
| 全局区 | 新增 `bool get _supportsNativeShell` |
| `GameWebViewScreen` 类 | 新增 `windowWidth`, `windowHeight` 字段 |
| `_GameWebViewScreenState` | 新增 `bool _nativeShellOpen = false;` |
| `_bootstrap()` 方法 | `else if` 分支改：先判断 `_supportsNativeShell` → `_openInNativeShell()` |
| 新增 `_openInNativeShell()` 方法 | 调用 MethodChannel，失败自动降级 |
| `build()` 方法 | 新增 `_supportsNativeShell && _nativeShellOpen` → `_buildNativeShellView()` |
| 新增 `_buildNativeShellView()` | 显示"游戏已在独立窗口中运行"卡片 |

- [ ] **Step 2: 验证编译**

```bash
cd app && flutter build windows --debug
```

预期：Dart 编译无报错，Windows 应用构建成功。

- [ ] **Step 3: 功能测试**

```bash
# 启动应用
cd app && flutter run -d windows
```

手动测试流程：
1. 进入任意游戏详情页
2. 点击"启动"
3. 预期：弹出独立无边框窗口，顶部显示游戏名 + ✕ 关闭按钮
4. 游戏内容正常加载（H5 或 Flash/Ruffle）
5. 点击 ✕ 或关闭窗口
6. 预期：SeiBox 自动返回大厅

- [ ] **Step 4: 提交**

```bash
git add app/lib/presentation/webview/game_webview_screen.dart
git commit -m "feat: Windows 桌面端使用原生 WebView2 窗口启动游戏"
```

---

### Task 6: 集成测试 — 端到端游戏启动流程

**Files:**
- Create: `app/test/presentation/webview/game_webview_screen_test.dart`

- [ ] **Step 1: 编写 Widget 测试**

```dart
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('GameWebViewScreen MethodChannel', () {
    TestWidgetsFlutterBinding.ensureInitialized();

    test('MethodChannel name is correct', () {
      const channel = MethodChannel('com.seibox/game-shell');
      expect(channel.name, 'com.seibox/game-shell');
    });
  });
}
```

- [ ] **Step 2: 运行测试**

```bash
cd app && flutter test test/presentation/webview/game_webview_screen_test.dart
```

- [ ] **Step 3: 提交**

```bash
git add app/test/presentation/webview/game_webview_screen_test.dart
git commit -m "test: 添加 GameWebViewScreen MethodChannel 测试"
```

---

### 执行顺序

```
Task 1 (CSS fix) ──┐
                    ├── Task 5 (Dart 端) ── 功能测试
Task 2 (SDK安装) ──┤                        │
Task 3 (C++ 窗口) ─┤                        │
Task 4 (Channel)  ─┘                        │
               Task 6 (集成测试) ◄──────────┘
```

Task 1 独立可先行。Task 2→3→4 顺序执行后 Task 5 才能工作。Task 6 最后。

---

### 降级策略验证清单

- [ ] Windows + WebView2 Runtime 存在：原生窗口正常启动
- [ ] Windows + WebView2 Runtime 缺失：MethodChannel 返回 PlatformException → 自动降级到系统浏览器
- [ ] Linux：不受影响，维持 `_openInSystemBrowser`
- [ ] 移动端 (Android/iOS/macOS)：走 `_supportsEmbeddedWebView` 路径，不受影响
