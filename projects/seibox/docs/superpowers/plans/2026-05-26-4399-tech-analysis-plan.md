# 4399 技术栈分析 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 分析 4399 平台多种游戏类型的技术栈（Flash/H5/页游/Unity WebGL），推断平台架构，并通过 SeiBox WebView Demo 验证关键发现。

**Architecture:** 三阶段递进 — 浏览器 DevTools 实战抓包分析 4399 游戏加载流程 → 公开资料补充后端架构推断 → 在 SeiBox Flutter WebView 中写 Demo 验证游戏容器模式。

**Tech Stack:** Chrome DevTools, WebFetch/WebSearch, Flutter WebView, HTML5 Canvas/WebSocket

---

### Task 1: 搭建分析环境 + 筛选 4 类代表性游戏

**Files:**
- Create: `output/4399-analysis/game-selection.md`

- [ ] **Step 1: 打开 4399 首页，浏览游戏分类**

打开 Chrome 隐身窗口，访问 `www.4399.com`，浏览首页和分类列表。
记录看到的游戏分类标签（如：H5游戏、休闲、动作、页游、Unity、3D 等）。

- [ ] **Step 2: 为每类游戏筛选 1 个代表性样本**

按以下 4 类各选 1 个游戏，记录名称和 URL：

```
1. H5 休闲类 — 选择标准：加载快、Canvas 渲染、纯前端
2. 页游/MMO 类 — 选择标准：有登录界面、WebSocket 连接、大型场景
3. Unity WebGL 类 — 选择标准：3D 渲染、.wasm 文件加载、Unity 特征
4. Flash 遗留/模拟类 — 选择标准：如果存在，看是否用 Ruffle 模拟器
```

- [ ] **Step 3: 记录到游戏选择文档**

将筛选结果写入 `output/4399-analysis/game-selection.md`，格式：

```markdown
# 4399 游戏样本选择

| 类型 | 游戏名称 | URL | 选择理由 |
|------|----------|-----|----------|
| H5 休闲 | xxx | https://... | ... |
| 页游 MMO | xxx | https://... | ... |
| Unity WebGL | xxx | https://... | ... |
| Flash 遗留 | xxx | https://... | ... |
```

- [ ] **Step 4: Commit**

```bash
git add output/4399-analysis/game-selection.md
git commit -m "research: select 4 representative 4399 game samples for analysis"
```

---

### Task 2: 分析 H5 休闲类游戏加载流程

**Files:**
- Create: `output/4399-analysis/h5-casual-analysis.md`

- [ ] **Step 1: 打开 Chrome DevTools 并配置录制**

在隐身窗口打开目标 H5 游戏页面。
F12 打开 DevTools → Network 面板，勾选 "Preserve log" 和 "Disable cache"。
切到 Elements 面板，准备观察 DOM 变化。

- [ ] **Step 2: 录制完整加载过程**

刷新页面，从空白到游戏可交互，录制全过程。
分别在 Network 面板记录以下维度的请求：

```
【资源加载】
- 第一个 HTML 文档请求（入口 URL 结构）
- JS 文件（游戏引擎？自研框架？第三方库？）
- CSS 文件
- 图片/音频资源（格式：png/jpg/webp/mp3/ogg？）

【游戏资源】
- 游戏配置 JSON（关卡数据、素材清单）
- 精灵图集/Sprite Sheet
- Canvas 相关初始化代码

【API 请求】
- XHR/Fetch 请求的 URL 模式
- 请求/响应格式（JSON？Protobuf？）
- 是否有用户认证 token

【第三方服务】
- 统计/埋点 SDK
- 广告 SDK
- CDN 域名
```

- [ ] **Step 3: 分析 DOM 容器结构**

在 Elements 面板中检查游戏渲染的 DOM 结构：

```
关键问题：
1. 游戏渲染在什么标签里？（<canvas> / <div> / <iframe>）
2. 如果用了 iframe，有哪些 sandbox/allow 属性？
3. 页面的 CSP (Content-Security-Policy) 头是什么？
4. 游戏画布尺寸如何适配窗口？
```

- [ ] **Step 4: 检查存储策略**

切到 Application 面板：
- LocalStorage：有哪些 key？用途是什么？（设置存档、登录态？）
- IndexedDB：是否用于缓存游戏资源？
- Cookies：有哪些域？是否跨域？

- [ ] **Step 5: 编写分析报告**

将发现写入 `output/4399-analysis/h5-casual-analysis.md`，模板：

```markdown
# H5 休闲类游戏分析

## 基本信息
- 游戏名称：
- URL：
- 分析时间：

## 加载流程
（描述从输入 URL 到游戏可玩的完整加载步骤）

## 资源分析
| 资源类型 | 数量 | 总大小 | 来源域名 |
|----------|------|--------|----------|
| JS | | | |
| 图片 | | | |
| 音频 | | | |
| JSON/数据 | | | |

## DOM 容器结构
（粘贴关键 DOM 树）

## 存储策略
| 存储类型 | 用途 |
|----------|------|
| LocalStorage | |
| IndexedDB | |
| Cookies | |

## API 端点
| 方法 | URL 模式 | 推测用途 |
|------|----------|----------|

## 关键发现
（游戏引擎识别、加载优化策略、安全策略等）
```

- [ ] **Step 6: Commit**

```bash
git add output/4399-analysis/h5-casual-analysis.md
git commit -m "research: analyze 4399 H5 casual game loading mechanism"
```

---

### Task 3: 分析页游/MMO 类游戏加载流程

**Files:**
- Create: `output/4399-analysis/mmo-page-game-analysis.md`

- [ ] **Step 1: 打开页游并录制加载过程**

同 Task 2 步骤 1-2，但额外关注：
- **WebSocket 连接** — Network 面板切到 WS 标签，记录连接 URL、协议、消息格式
- **登录流程** — 是否有独立的登录页？token 如何传递？
- **资源体积** — 页游通常更大，首次加载多少 MB？是否有 loading 进度条？

- [ ] **Step 2: 分析 WebSocket 消息协议**

在 WS 标签中录制至少 2-3 分钟的游戏过程，记录：
```
- 连接建立：URL、子协议
- 心跳机制：间隔？ping/pong 格式？
- 消息格式：JSON？二进制？Protobuf？
- 消息类型：移动同步、战斗、聊天、房间匹配
- 断线重连：是否自动重连？重连逻辑？
```

- [ ] **Step 3: 分析游戏引擎**

在 Sources 面板搜索特征字符串判断引擎：
```
- Egret → 搜索 "egret"
- Laya → 搜索 "Laya"
- Cocos → 搜索 "cc." 或 "cocos"
- PixiJS → 搜索 "PIXI"
- Three.js → 搜索 "THREE"
- Phaser → 搜索 "Phaser"
- 自研 → 无明显第三方引擎特征
```

- [ ] **Step 4: 编写分析报告**

写入 `output/4399-analysis/mmo-page-game-analysis.md`，在 H5 模板基础上增加：
- WebSocket 协议分析表
- 游戏引擎识别结果
- 多人同步策略推断

- [ ] **Step 5: Commit**

```bash
git add output/4399-analysis/mmo-page-game-analysis.md
git commit -m "research: analyze 4399 MMO page game loading and WebSocket protocol"
```

---

### Task 4: 分析 Unity WebGL 和 Flash 遗留游戏

**Files:**
- Create: `output/4399-analysis/unity-webgl-analysis.md`
- Create: `output/4399-analysis/flash-legacy-analysis.md`

- [ ] **Step 1: 分析 Unity WebGL 游戏**

打开一个 Unity WebGL 游戏，在 Network 面板录制：

```
关键特征：
- .wasm 文件（Unity IL2CPP 编译产物）
- .data 文件（Unity asset bundle）
- .js 文件（Unity WebGL loader）
- .mem 文件（Unity memory profile）
```

在 Elements 面板检查：
- Unity 如何在 DOM 中创建 Canvas？
- WebGL 上下文如何初始化？
- 是否有 WebAssembly 实例化过程？

- [ ] **Step 2: 分析 Flash 遗留游戏**

搜索 4399 上是否还有可玩的 Flash 游戏：
- 如果能直接运行 → 检查是否还在用 Flash Player（不太可能）或浏览器内置支持
- 如果是黑屏/加载失败 → 检查是否尝试加载 .swf 但失败
- 如果能用 Ruffle 等模拟器 → 在 Sources 中搜索 "ruffle" 或 ".wasm"

记录发现。

- [ ] **Step 3: 编写分析报告**

分别写入两个文件。

- [ ] **Step 4: Commit**

```bash
git add output/4399-analysis/unity-webgl-analysis.md output/4399-analysis/flash-legacy-analysis.md
git commit -m "research: analyze 4399 Unity WebGL and Flash legacy game mechanisms"
```

---

### Task 5: 分析平台级通用模式 + 编译技术栈对照表

**Files:**
- Create: `output/4399-analysis/platform-patterns.md`
- Create: `output/4399-analysis/game-tech-stack-comparison.md`

- [ ] **Step 1: 提取平台通用模式**

综合 Task 2-4 的发现，提取 4399 平台级别的通用设计：

```markdown
# 4399 平台通用模式

## CDN 策略
- 静态资源 CDN 域名：
- 游戏资源 CDN 域名：
- 是否按游戏分 bucket/目录？

## API 网关模式
- API 基础 URL：
- 认证方式：
- 通用响应格式：

## 游戏隔离机制
- iframe sandbox 属性：
- CSP 策略：
- 跨域处理：

## 统一加载器/SDK
- 是否存在统一的游戏启动脚本？
- 开发者接入规范（从 SDK 代码推断）：
```

- [ ] **Step 2: 编译技术栈对照表**

```markdown
# 4399 游戏技术栈对照表

| 游戏类型 | 运行时 | 渲染方式 | 引擎/框架 | 资源格式 | 网络协议 | 存储 |
|----------|--------|----------|-----------|----------|----------|------|
| H5 休闲 | | | | | | |
| 页游 MMO | | | | | | |
| Unity WebGL | | | | | | |
| Flash 遗留 | | | | | | |

## 回答核心问题：它们都是 HTML 吗？

（详细解释：Flash 是 SWF+ActionScript，通过 NPAPI/PPAPI 插件运行或 Ruffle 模拟
 Unity WebGL 是 C# 编译成 Wasm，在浏览器 WebGL 上下文中运行
 H5 和页游是纯 HTML/CSS/JS 生态
 最终都在浏览器沙箱内，但底层运行机制根本不同）
```

- [ ] **Step 3: Commit**

```bash
git add output/4399-analysis/platform-patterns.md output/4399-analysis/game-tech-stack-comparison.md
git commit -m "research: compile 4399 platform patterns and game tech stack comparison"
```

---

### Task 6: 搜索 4399 公开技术资料

**Files:**
- Create: `output/4399-analysis/public-tech-intel.md`

- [ ] **Step 1: 搜索 4399 技术博客和演讲**

使用 WebSearch 搜索：
- `4399 技术架构 后端`
- `4399 游戏平台 技术栈`
- `4399 招聘 后端开发`
- `四三九九 技术博客`
- `4399 CDN 游戏分发`

- [ ] **Step 2: 搜索 4399 招聘信息推断技术栈**

从招聘 JD 中提取技术关键词：
- 后端语言：Java? Go? PHP? C++?
- 数据库：MySQL? PostgreSQL? Redis? MongoDB?
- 中间件：Kafka? RabbitMQ? RocketMQ?
- 基础设施：K8s? Docker? 云厂商?

- [ ] **Step 3: 搜索 4399 开放平台**

搜索 `4399 开放平台` 或 `4399 开发者`，了解其开发者生态：
- 游戏接入规范
- SDK 文档
- 分成策略

- [ ] **Step 4: 编写公开情报汇总**

```markdown
# 4399 公开技术情报

## 来源汇总
| 来源 | 类型 | 关键信息 |
|------|------|----------|

## 推断的技术栈
| 层次 | 技术 | 推断依据 |
|------|------|----------|
| 前端 | | |
| 后端 | | |
| 数据库 | | |
| 缓存 | | |
| CDN | | |
| 容器化 | | |
```

- [ ] **Step 5: Commit**

```bash
git add output/4399-analysis/public-tech-intel.md
git commit -m "research: collect 4399 public technical intelligence"
```

---

### Task 7: 绘制 4399 平台架构推断图

**Files:**
- Create: `output/4399-analysis/architecture-inference.md`

- [ ] **Step 1: 综合阶段 1 和阶段 2 的发现**

阅读所有已产出的分析文档，提取架构层面的关键发现。

- [ ] **Step 2: 绘制架构分层图**

```markdown
# 4399 平台架构推断图

## 整体架构（Mermaid 图）

```mermaid
graph TB
    subgraph "用户端"
        Browser["浏览器"]
    end

    subgraph "接入层"
        CDN["CDN (静态资源+游戏包)"]
        LB["负载均衡 (Nginx/阿里云SLB)"]
    end

    subgraph "网关层"
        GW["API 网关"]
        Auth["认证服务"]
    end

    subgraph "核心服务"
        GameList["游戏列表/搜索"]
        GameLoad["游戏加载/分发"]
        User["用户系统"]
        Social["社交/聊天"]
        Match["匹配/房间"]
    end

    subgraph "数据层"
        DB["MySQL/PostgreSQL"]
        Cache["Redis Cluster"]
        OSS["对象存储 (OSS/S3)"]
    end

    Browser --> CDN
    Browser --> LB
    LB --> GW
    GW --> Auth
    GW --> GameList
    GW --> User
    GameLoad --> OSS
    Social --> Match
    Match --> Cache
    GameList --> DB
```

## 推断依据
（列出每个组件的推断来源：DevTools 观察 / 招聘 JD / 公开演讲）
```

- [ ] **Step 3: 与 SeiBox 当前架构对比**

```markdown
## SeiBox vs 4399 架构对比

| 维度 | SeiBox 当前 | 4399 推断 | 差距/机会 |
|------|-------------|-----------|-----------|
| 游戏容器 | Flutter WebView | iframe + sandbox | |
| 游戏分发 | 本地 zip 解压 | CDN + 按需加载 | |
| 多人联机 | 无 | WebSocket + 房间匹配 | |
| 开发者后台 | React 管理端 | 开放平台 SDK | |
```

- [ ] **Step 4: Commit**

```bash
git add output/4399-analysis/architecture-inference.md
git commit -m "research: draw 4399 platform architecture inference and SeiBox comparison"
```

---

### Task 8: 创建模拟 4399 游戏容器的 H5 测试页面

**Files:**
- Create: `app/test-game-4399-style/index.html`
- Create: `app/test-game-4399-style/game.js`
- Create: `app/test-game-4399-style/manifest.json`

- [ ] **Step 1: 创建 manifest.json**

```json
{
  "name": "4399-style-test-game",
  "version": "1.0.0",
  "type": "h5",
  "entry": "index.html",
  "description": "模拟 4399 游戏容器模式的测试页面",
  "permissions": ["storage", "network"]
}
```

- [ ] **Step 2: 创建 index.html — 游戏容器壳页**

基于阶段 1 发现的 4399 容器模式，写一个模拟壳页：

```html
<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
  <title>4399-Style Game Container</title>
  <style>
    * { margin: 0; padding: 0; box-sizing: border-box; }
    html, body {
      width: 100%; height: 100%;
      overflow: hidden;
      background: #1a1a2e;
      font-family: 'Microsoft YaHei', sans-serif;
    }
    #game-wrapper {
      display: flex;
      flex-direction: column;
      width: 100%;
      height: 100%;
    }
    /* 模拟 4399 顶栏 */
    #game-header {
      display: flex;
      align-items: center;
      justify-content: space-between;
      height: 44px;
      padding: 0 12px;
      background: linear-gradient(180deg, #2d2d44 0%, #1a1a2e 100%);
      color: #fff;
      font-size: 14px;
      flex-shrink: 0;
    }
    #game-header .back-btn {
      cursor: pointer;
      padding: 6px 10px;
      border: none;
      background: rgba(255,255,255,0.1);
      color: #fff;
      border-radius: 4px;
      font-size: 13px;
    }
    /* Canvas 游戏画布区 */
    #game-canvas-container {
      flex: 1;
      display: flex;
      align-items: center;
      justify-content: center;
      position: relative;
      background: #0f0f23;
    }
    #gameCanvas {
      display: block;
      image-rendering: pixelated;
    }
    /* 底栏信息 */
    #game-footer {
      display: flex;
      align-items: center;
      justify-content: center;
      height: 32px;
      background: #2d2d44;
      color: #888;
      font-size: 11px;
      flex-shrink: 0;
      gap: 16px;
    }
    /* loading 遮罩 */
    #loading-overlay {
      position: absolute;
      top: 0; left: 0; right: 0; bottom: 0;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      background: rgba(15,15,35,0.95);
      z-index: 10;
    }
    #loading-bar {
      width: 200px;
      height: 6px;
      background: #333;
      border-radius: 3px;
      overflow: hidden;
      margin-top: 12px;
    }
    #loading-bar-fill {
      height: 100%;
      width: 0%;
      background: linear-gradient(90deg, #667eea, #764ba2);
      transition: width 0.3s ease;
    }
    #loading-text {
      color: #aaa;
      font-size: 13px;
      margin-top: 8px;
    }
  </style>
</head>
<body>
  <div id="game-wrapper">
    <div id="game-header">
      <span>🎮 测试游戏 — 4399 容器模拟</span>
      <button class="back-btn" onclick="handleBack()">退出</button>
    </div>
    <div id="game-canvas-container">
      <canvas id="gameCanvas"></canvas>
      <div id="loading-overlay">
        <div>⏳</div>
        <div id="loading-bar"><div id="loading-bar-fill"></div></div>
        <div id="loading-text">资源加载中...</div>
      </div>
    </div>
    <div id="game-footer">
      <span id="fps-display">FPS: --</span>
      <span>SeiBox Game Container v0.1</span>
    </div>
  </div>
  <script src="game.js"></script>
</body>
</html>
```

- [ ] **Step 3: 创建 game.js — 游戏逻辑 + 容器接口**

```javascript
// ============================================================
// 4399-Style Game Container — 游戏容器 + 加载器模拟
// ============================================================

(function () {
  'use strict';

  // ---------- 游戏容器 API（模拟 4399 的 SDK 接口）----------
  const GameContainer = {
    // 游戏状态
    state: 'loading', // loading | running | paused | destroyed

    // 暴露给 Flutter 的通信接口
    postMessage: function (type, data) {
      // 通过 postMessage 与 Flutter WebView 通信
      if (window.flutter_inappwebview) {
        window.flutter_inappwebview.callHandler('onGameEvent', {
          type: type,
          data: data,
          timestamp: Date.now()
        });
      }
      console.log('[GameContainer]', type, data);
    },

    // 初始化完成回调
    onReady: function () {
      this.state = 'running';
      this.postMessage('game.ready', {});
      console.log('[GameContainer] Game ready');
    },

    // 暂停/恢复
    pause: function () {
      this.state = 'paused';
      this.postMessage('game.pause', {});
    },

    resume: function () {
      this.state = 'running';
      this.postMessage('game.resume', {});
    },

    // 销毁
    destroy: function () {
      this.state = 'destroyed';
      this.postMessage('game.destroy', {});
    }
  };

  // ---------- 资源加载器（模拟 4399 的加载流程）----------
  const AssetLoader = {
    totalAssets: 0,
    loadedAssets: 0,

    // 模拟资源清单（实际 4399 游戏会从 JSON 配置读取）
    manifest: [
      { type: 'image', name: 'spritesheet', size: 51200 },
      { type: 'audio', name: 'bgm', size: 102400 },
      { type: 'json', name: 'level_config', size: 2048 },
      { type: 'image', name: 'ui_atlas', size: 25600 },
      { type: 'script', name: 'game_logic', size: 8192 }
    ],

    loadAll: async function () {
      this.totalAssets = this.manifest.length;
      this.loadedAssets = 0;

      for (const asset of this.manifest) {
        // 模拟异步加载（实际场景会 fetch 真实资源）
        await this._simulateLoad(asset);
        this.loadedAssets++;
        this._updateProgress();
      }
    },

    _simulateLoad: function (asset) {
      // 模拟网络延迟：100-500ms
      const delay = 100 + Math.random() * 400;
      return new Promise(function (resolve) {
        setTimeout(function () {
          console.log('[AssetLoader] Loaded:', asset.name, '(' + asset.size + ' bytes)');
          resolve();
        }, delay);
      });
    },

    _updateProgress: function () {
      var pct = Math.round((this.loadedAssets / this.totalAssets) * 100);
      document.getElementById('loading-bar-fill').style.width = pct + '%';
      document.getElementById('loading-text').textContent =
        '加载中 ' + pct + '% (' + this.loadedAssets + '/' + this.totalAssets + ')';
    }
  };

  // ---------- 游戏主循环 ----------
  var canvas, ctx;
  var lastFrameTime = 0;
  var frameCount = 0;
  var fpsTimer = 0;
  var player = { x: 200, y: 150, radius: 20, color: '#667eea' };
  var particles = [];
  var animationId;

  function initCanvas() {
    canvas = document.getElementById('gameCanvas');
    var container = document.getElementById('game-canvas-container');
    canvas.width = container.clientWidth;
    canvas.height = container.clientHeight;
    ctx = canvas.getContext('2d');
  }

  // 简单的粒子系统（模拟游戏渲染）
  function spawnParticle() {
    if (Math.random() < 0.3) {
      particles.push({
        x: player.x,
        y: player.y,
        vx: (Math.random() - 0.5) * 4,
        vy: (Math.random() - 0.5) * 4,
        life: 1.0,
        color: 'hsl(' + Math.floor(Math.random() * 60 + 240) + ', 70%, 60%)'
      });
    }
    // 限制粒子数量
    if (particles.length > 100) {
      particles.splice(0, 10);
    }
  }

  function updateParticles() {
    for (var i = particles.length - 1; i >= 0; i--) {
      var p = particles[i];
      p.x += p.vx;
      p.y += p.vy;
      p.life -= 0.02;
      if (p.life <= 0) {
        particles.splice(i, 1);
      }
    }
  }

  function drawParticles() {
    for (var i = 0; i < particles.length; i++) {
      var p = particles[i];
      ctx.globalAlpha = p.life;
      ctx.fillStyle = p.color;
      ctx.beginPath();
      ctx.arc(p.x, p.y, 3, 0, Math.PI * 2);
      ctx.fill();
    }
    ctx.globalAlpha = 1;
  }

  function drawPlayer() {
    ctx.fillStyle = player.color;
    ctx.beginPath();
    ctx.arc(player.x, player.y, player.radius, 0, Math.PI * 2);
    ctx.fill();

    // 外圈光晕
    ctx.strokeStyle = 'rgba(102, 126, 234, 0.3)';
    ctx.lineWidth = 6;
    ctx.beginPath();
    ctx.arc(player.x, player.y, player.radius + 8, 0, Math.PI * 2);
    ctx.stroke();
  }

  function gameLoop(timestamp) {
    if (GameContainer.state === 'destroyed') return;

    // FPS 计算
    if (fpsTimer === 0) fpsTimer = timestamp;
    frameCount++;
    if (timestamp - fpsTimer >= 1000) {
      var fps = Math.round(frameCount / ((timestamp - fpsTimer) / 1000));
      document.getElementById('fps-display').textContent = 'FPS: ' + fps;
      frameCount = 0;
      fpsTimer = timestamp;
    }

    // 清屏
    ctx.clearRect(0, 0, canvas.width, canvas.height);

    // 移动玩家（演示用：随鼠标或触屏移动）
    spawnParticle();
    updateParticles();
    drawParticles();
    drawPlayer();

    lastFrameTime = timestamp;
    animationId = requestAnimationFrame(gameLoop);
  }

  // ---------- 输入处理 ----------
  function setupInput() {
    canvas.addEventListener('mousemove', function (e) {
      var rect = canvas.getBoundingClientRect();
      player.x = e.clientX - rect.left;
      player.y = e.clientY - rect.top;
    });

    canvas.addEventListener('touchmove', function (e) {
      e.preventDefault();
      var rect = canvas.getBoundingClientRect();
      player.x = e.touches[0].clientX - rect.left;
      player.y = e.touches[0].clientY - rect.top;
    });

    window.addEventListener('resize', function () {
      initCanvas();
    });
  }

  // ---------- 退出处理 ----------
  window.handleBack = function () {
    GameContainer.postMessage('ui.back', {});
    // 通知 Flutter 关闭 WebView
    if (window.flutter_inappwebview) {
      window.flutter_inappwebview.callHandler('onGameEvent', {
        type: 'ui.back',
        data: {}
      });
    }
  };

  // ---------- 启动流程 ----------
  async function bootstrap() {
    try {
      initCanvas();
      setupInput();

      // 模拟资源加载
      await AssetLoader.loadAll();

      // 隐藏 loading
      document.getElementById('loading-overlay').style.display = 'none';

      // 启动游戏循环
      animationId = requestAnimationFrame(gameLoop);

      GameContainer.onReady();
    } catch (err) {
      console.error('[Bootstrap] Failed:', err);
      GameContainer.postMessage('error', { message: err.message });
    }
  }

  // 页面生命周期 — 通知 Flutter
  document.addEventListener('visibilitychange', function () {
    if (document.hidden) {
      GameContainer.pause();
    } else {
      GameContainer.resume();
    }
  });

  window.addEventListener('beforeunload', function () {
    GameContainer.destroy();
  });

  // 启动
  bootstrap();
})();
```

- [ ] **Step 4: Commit**

```bash
git add app/test-game-4399-style/index.html app/test-game-4399-style/game.js app/test-game-4399-style/manifest.json
git commit -m "feat: create 4399-style game container test page with loader and lifecycle"
```

---

### Task 9: 在 SeiBox WebView 中加载测试页面并验证

**Files:**
- Modify: `app/lib/presentation/webview/game_webview_screen.dart`
- Create: `app/lib/core/game_container/container_config.dart`

- [ ] **Step 1: 创建游戏容器配置类**

创建 `app/lib/core/game_container/container_config.dart`：

```dart
/// 游戏容器配置 — 基于 4399 分析结果的沙箱策略。
class GameContainerConfig {
  /// 是否启用 iframe sandbox 隔离（Web 端适用）。
  final bool useSandbox;

  /// JavaScript 模式。
  final JavaScriptMode jsMode;

  /// 是否允许文件系统访问。
  final bool allowFileAccess;

  /// 允许的导航域白名单。
  final List<String> allowedDomains;

  /// 是否启用 WebSocket。
  final bool allowWebSocket;

  const GameContainerConfig({
    this.useSandbox = true,
    this.jsMode = JavaScriptMode.unrestricted,
    this.allowFileAccess = true,
    this.allowedDomains = const [],
    this.allowWebSocket = true,
  });

  /// 从 manifest.json 或游戏类型推导配置。
  factory GameContainerConfig.forGameType(String gameType) {
    switch (gameType) {
      case 'h5':
        return const GameContainerConfig();
      case 'mmo':
        return GameContainerConfig(allowWebSocket: true);
      case 'unity-webgl':
        return GameContainerConfig(
          jsMode: JavaScriptMode.unrestricted,
          allowWebSocket: true,
        );
      default:
        return const GameContainerConfig();
    }
  }
}
```

- [ ] **Step 2: 扩展 GameWebViewScreen 支持容器配置**

修改 `app/lib/presentation/webview/game_webview_screen.dart`，增加容器配置参数和 JS 通信通道：

```dart
// 在 _GameWebViewScreenState 的 _bootstrap 方法中，
// 在 controller 初始化后增加 JS Channel 注册：

// 注册 Flutter ↔ H5 双向通信通道
_controller!.addJavaScriptChannel(
  'onGameEvent',
  onMessageReceived: (JavaScriptMessage message) {
    // 处理 H5 游戏发来的事件（game.ready / game.pause / ui.back 等）
    debugPrint('SeiBox Game Event: ${message.message}');
    // TODO: 根据事件类型触发对应 Flutter 行为
  },
);
```

- [ ] **Step 3: 手动测试验证清单**

将测试页面复制到本地游戏目录，通过 SeiBox 加载：

```
验证清单：
[ ] 游戏页面能通过本地 HTTP 服务正常加载
[ ] Canvas 渲染正常，FPS 稳定在 55-60
[ ] 鼠标/触屏输入响应正常
[ ] loading 流程完整展示
[ ] Flutter ↔ H5 postMessage 通信正常
[ ] 页面切换/后台恢复不影响游戏状态
[ ] WebView dispose 后资源正确释放（无内存泄漏）
[ ] 退出按钮能触发 Flutter 导航返回
```

- [ ] **Step 4: Commit**

```bash
git add app/lib/core/game_container/container_config.dart app/lib/presentation/webview/game_webview_screen.dart
git commit -m "feat: extend WebView container with game event channel and config"
```

---

### Task 10: 验证沙箱隔离和资源加载安全性

**Files:**
- Create: `output/4399-analysis/container-verification-report.md`

- [ ] **Step 1: 测试 iframe/WebView 沙箱隔离**

在测试页面中尝试以下操作，记录 SeiBox WebView 的行为：

```javascript
// 测试脚本 — 粘贴到浏览器 Console 或嵌入测试页面

// 1. 跨域请求测试
fetch('https://www.example.com').then(r => console.log('CORS:', r.status));

// 2. LocalStorage 写入测试
try {
  localStorage.setItem('seibox_test', 'container_isolation_check');
  console.log('LocalStorage: OK');
} catch(e) { console.log('LocalStorage: BLOCKED', e.message); }

// 3. Cookie 写入测试
document.cookie = 'seibox_test=1; SameSite=Strict';
console.log('Cookie set:', document.cookie);

// 4. 弹窗测试
var popup = window.open('about:blank', 'test', 'width=100,height=100');
if (popup) { popup.close(); console.log('Popup: ALLOWED'); }
else { console.log('Popup: BLOCKED'); }

// 5. 导航测试
window.location.href = 'https://www.example.com';
```

- [ ] **Step 2: 测试资源加载安全性**

验证 WebView 对本地资源的访问控制和对外部资源的限制。

- [ ] **Step 3: 编写验证报告**

```markdown
# SeiBox 游戏容器验证报告

## 沙箱隔离测试
| 测试项 | 预期行为 | 实际行为 | 通过/失败 |
|--------|----------|----------|-----------|
| 跨域请求 | | | |
| LocalStorage | | | |
| Cookie | | | |
| 弹窗 | | | |
| 导航劫持 | | | |

## 资源加载测试
| 测试项 | 预期行为 | 实际行为 | 通过/失败 |
|--------|----------|----------|-----------|

## 生命周期测试
| 测试项 | 预期行为 | 实际行为 | 通过/失败 |
|--------|----------|----------|-----------|
| 进入后台 | 游戏暂停 | | |
| 恢复前台 | 游戏恢复 | | |
| WebView dispose | 资源释放 | | |

## 建议改进项
1.
2.
3.
```

- [ ] **Step 4: Commit**

```bash
git add output/4399-analysis/container-verification-report.md
git commit -m "research: verify SeiBox game container sandbox, security, and lifecycle"
```

---

### Task 11: (可选) 验证 WebSocket 多人状态同步能力

> **条件触发：** 仅当阶段 1 在 4399 中发现了有效的 WebSocket 通信模式时执行此任务。

**Files:**
- Create: `app/test-game-4399-style/server.js` (简易 Node.js WS 服务)
- Modify: `app/test-game-4399-style/game.js` (增加多人同步逻辑)

- [ ] **Step 1: 创建简易 WebSocket 广播服务**

```javascript
// server.js — 简易 WebSocket 房间服务器，用于验证 SeiBox WebView 的 WS 能力
const WebSocket = require('ws');
const wss = new WebSocket.Server({ port: 9527 });

const rooms = new Map(); // roomId -> Set<WebSocket>

wss.on('connection', (ws) => {
  ws.on('message', (data) => {
    try {
      const msg = JSON.parse(data.toString());
      switch (msg.type) {
        case 'join':
          if (!rooms.has(msg.roomId)) rooms.set(msg.roomId, new Set());
          rooms.get(msg.roomId).add(ws);
          ws.roomId = msg.roomId;
          break;
        case 'player_move':
          const room = rooms.get(ws.roomId);
          if (room) {
            room.forEach((client) => {
              if (client !== ws && client.readyState === WebSocket.OPEN) {
                client.send(JSON.stringify({
                  type: 'player_update',
                  playerId: msg.playerId,
                  x: msg.x,
                  y: msg.y
                }));
              }
            });
          }
          break;
      }
    } catch (e) { /* ignore malformed */ }
  });

  ws.on('close', () => {
    if (ws.roomId && rooms.has(ws.roomId)) {
      rooms.get(ws.roomId).delete(ws);
    }
  });
});

console.log('SeiBox WS test server running on ws://localhost:9527');
```

- [ ] **Step 2: 在 game.js 中增加多人同步**

在 `game.js` 末尾追加 WebSocket 连接和状态同步逻辑：

```javascript
// 多人联机测试（条件编译：仅在 URL 参数 ?multi=1 时启用）
if (new URLSearchParams(window.location.search).get('multi') === '1') {
  (function () {
    var ws = new WebSocket('ws://localhost:9527');
    var playerId = 'player_' + Math.random().toString(36).slice(2, 8);
    var remotePlayers = {};

    ws.onopen = function () {
      ws.send(JSON.stringify({ type: 'join', roomId: 'test_room', playerId: playerId }));
      console.log('[Multi] Connected as', playerId);
    };

    ws.onmessage = function (event) {
      var msg = JSON.parse(event.data);
      if (msg.type === 'player_update' && msg.playerId !== playerId) {
        remotePlayers[msg.playerId] = { x: msg.x, y: msg.y, ts: Date.now() };
      }
    };

    // 广播自己的位置（节流 50ms）
    var lastBroadcast = 0;
    var originalLoop = window.gameLoop || function () {};
    // 在 gameLoop 中增加广播（此处简化，实际需 hook 到原 gameLoop）
    setInterval(function () {
      if (ws.readyState === WebSocket.OPEN) {
        ws.send(JSON.stringify({
          type: 'player_move', playerId: playerId, x: player.x, y: player.y
        }));
      }
    }, 50);

    // 绘制其他玩家
    // 在 drawPlayer 之后增加 drawRemotePlayers
  })();
}
```

- [ ] **Step 3: 验证 WebSocket 通信**

```
验证清单：
[ ] SeiBox WebView 中 WebSocket 连接成功建立
[ ] 消息收发延迟 < 100ms（局域网）
[ ] WebView 进入后台时 WS 断开，恢复时重连
[ ] 多个 WebView 实例间状态同步正常
```

- [ ] **Step 4: Commit**

```bash
git add app/test-game-4399-style/server.js app/test-game-4399-style/game.js
git commit -m "feat: add WebSocket multiplayer state sync demo"
```

---

### Task 12: 编写 SeiBox 游戏容器改进建议

**Files:**
- Create: `output/4399-analysis/seibox-container-improvements.md`

- [ ] **Step 1: 汇总所有发现，提炼可落地的改进项**

基于全部分析结果，针对 SeiBox 当前游戏容器提出改进建议：

```markdown
# SeiBox 游戏容器改进建议

## 现状回顾
- WebView 加载本地游戏（通过 LocalGameServer）
- 移动端内嵌 WebView，桌面端打开系统浏览器
- 无沙箱隔离策略
- 无游戏生命周期管理

## 改进建议（按优先级排序）

### P0 — 立即执行
1. **游戏生命周期管理**
   - 当前问题：进入后台不暂停，销毁不通知 H5
   - 建议：监听 AppLifecycleState，通过 JS Channel 通知游戏 pause/resume/destroy
   - 参考 4399：window.visibilitychange 事件

2. **H5 ↔ Flutter 双向通信通道**
   - 当前问题：只有单向加载，游戏无法通知 Flutter 事件（存档、支付、分享）
   - 建议：建立 postMessage/JSChannel 双向通信协议
   - 参考 4399：游戏 SDK 的 postMessage 接口

### P1 — 短期改进
3. **资源加载进度标准化**
   - 当前问题：SeiBox 下载在 Flutter 侧，H5 侧不知道加载进度
   - 建议：统一 Loading 协议，Flutter 下载阶段 → H5 资源加载阶段 → 游戏就绪

4. **游戏沙箱隔离**
   - 当前问题：无 CSP、无 sandbox 属性
   - 建议：按游戏类型注入 CSP 策略

### P2 — 中期改进
5. **多人在线能力**
   - 当前问题：完全无多人能力
   - 建议：后端增加 WebSocket 网关 + 房间匹配服务

6. **游戏存档云同步**
   - 建议：通过 JS Channel 统一存档接口 → Flutter 层加密上传

## 技术选型对照表
| 能力 | 4399 方案 | SeiBox 当前 | 建议方案 |
|------|-----------|-------------|----------|
| 游戏容器 | iframe + sandbox | Flutter WebView | WebView + JSChannel |
| 资源加载 | CDN 按需 | 本地 zip 解压 | 本地解压 + CDN 增量 |
| 多人联机 | WebSocket 长连接 | 无 | WS 网关 + 房间服务 |
| 存档 | LocalStorage + 云同步 | 无 | JSChannel → Flutter → API |
```

- [ ] **Step 2: Commit**

```bash
git add output/4399-analysis/seibox-container-improvements.md
git commit -m "docs: write SeiBox game container improvement recommendations based on 4399 analysis"
```

---

## 执行顺序

```
Task 1 (游戏筛选)
  → Task 2 (H5 分析) ─┐
  → Task 3 (页游分析) ─┤ 并行
  → Task 4 (Unity/Flash)┘
  → Task 5 (技术栈对照表)
  → Task 6 (公开资料)
  → Task 7 (架构推断图)
  → Task 8 (创建测试页面)
  → Task 9 (WebView 加载验证)
  → Task 10 (沙箱安全验证)
  → Task 11 (WebSocket Demo, 条件触发)
  → Task 12 (改进建议)
```

**任务 2/3/4 可以并行执行**（各自独立分析不同游戏类型），其余任务按序执行。
