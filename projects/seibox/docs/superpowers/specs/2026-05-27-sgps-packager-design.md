# SGPS 游戏打包组件设计

## 概述

为 SeiBox 开发者门户新增一个"打包工具"功能。开发者上传原始游戏 ZIP（可无 manifest.json），系统自动识别游戏类型（H5/Flash）和入口文件，开发者编辑确认后，生成符合 SGPS 标准的 ZIP 包，支持下载到本地或直接发布到商店。

与现有 ReleaseStudio 的区别：ReleaseStudio 面向**已有 SGPS 包的发布**，Packager 面向**从原始包生成 SGPS 包**。

## 流程

```
[上传原始 ZIP] → [自动识别 & 展示] → [编辑配置] → [生成 SGPS ZIP] → [下载 / 发布]
```

## 后端 API

### POST /api/developer/packages/analyze（新增，包分析）

区别于现有 `/packages/inspect`（要求 manifest.json 必须存在且合法），此接口接受原始 ZIP，弱校验，重在自动推断。

**Request:** multipart，字段 `file`（原始 ZIP）

**Response:**
```json
{
  "analyzeToken": "az_xxx",
  "fileName": "game.zip",
  "sizeBytes": 12345678,
  "sha256": "abc...",
  "totalFiles": 42,
  "hasExistingManifest": false,
  "manifest": {
    "name": "大鱼吃小鱼",
    "version": "1.0.0",
    "type": "flash",
    "entry": "game.swf"
  },
  "detected": {
    "entryCandidates": ["game.swf", "preload.swf"],
    "fileList": ["game.swf", "preload.swf", "logo.png", ...]
  }
}
```

**自动推断逻辑：**
1. 解压 ZIP 到 temp，列出所有文件
2. 确定 packageRootPrefix（同上 stripping 逻辑）
3. 存在 manifest.json → 解析并预填 manifest 字段
4. 不存在 manifest.json → 自动推断：
   - 扫描所有文件：查找 .swf → `type=flash`；查找 .html/.htm → `type=h5`；查找 .wasm/.data → `type=unity-webgl`
   - 若检测到多个候选 entry，全部放入 `detected.entryCandidates` 让用户选择
   - name 用原始文件名（去扩展名），version 默认 `1.0.0`
5. `detected.fileList` 包含 ZIP 内所有文件的逻辑路径（去前缀后），供前端入口文件下拉选择

**Session 管理：** 不同于 InspectSession（一次性消费），analyze 会话存储在 `AnalyzeSessionManager` 中，可重复使用（用户可多次 generate），无"消费"语义，仅 TTL 30 分钟后自动清理。

### POST /api/developer/packages/generate（新增，生成 SGPS ZIP）

根据原始 ZIP + 用户编辑后的 manifest，生成符合 SGPS 标准的 ZIP。

**Request:** multipart
- `manifest`: JSON 字符串，用户编辑后的 manifest 字段
- `analyzeToken`: 必传，后端据此定位已上传的原始 ZIP 文件

**Response:** application/zip 流，文件名为 `{name}-v{version}.zip`（如 `大鱼吃小鱼-v1.0.0.zip`）

**处理逻辑：**
1. 根据 analyzeToken 获取已存储的原始 ZIP 路径（不重新上传）
2. 解压原始 ZIP 到新的 temp 目录
3. 校验 manifest 字段（复用 `GameManifest.validate()`）
4. 校验 entry 和声明的 assets 是否在解压目录中存在
5. 生成 `manifest.json` 写入解压目录根
6. 重新打包为 ZIP（排除原始包中可能存在的旧 manifest.json）
7. 返回 ZIP 流
8. 清理本次生成的临时目录（原始 ZIP 保留至 analyzeToken 过期）

### POST /api/developer/packages/generate-and-publish（新增，生成并发布）

生成 SGPS ZIP 后直接发布到指定游戏。

**Request:** multipart
- `manifest`: JSON 字符串
- `analyzeToken`: 预检令牌
- `gameId`: 目标游戏 ID
- `changelog`: 更新日志
- `forceUpdate`: 是否强制更新（默认 false）

**Response:** 发布结果（同现有 PublishResponse）

**处理逻辑：**
1. 调用 generate 生成 SGPS ZIP 到临时路径
2. 将生成的 ZIP 存储到永久存储
3. 创建游戏版本记录
4. 返回发布结果
5. 清理 generate 临时目录

## 前端 — 打包工具页面

### 路由

新增 `/packager` 路由，左侧菜单栏添加"打包工具"入口，icon 使用 `tool`。

### 页面结构

四步骤向导，每步一个 Card，使用 Ant Design Steps 组件导航。

#### 步骤 1 — 上传原始包

复用 `PackageDropzone` 组件的样式（文件拖拽区），只接受 `.zip`。
上传后调用 `POST /packages/analyze`。
显示上传进度（Spin）。

#### 步骤 2 — 检测结果

展示后端返回的自动识别结果（基于 `AnalyzeResponse`）：

| 字段 | 显示方式 |
|------|----------|
| 文件名 | 只读 Text |
| 文件大小 | 只读 Text |
| 文件总数 | 只读 Text |
| 已有 manifest | Tag：是/否 |
| 类型 | 若 detected.entryCandidates 仅一个 → 自动选中；多个 → Radio 组让用户选 |
| 入口文件 | 下拉选择（从 detected.entryCandidates 或 detected.fileList 中选） |
| 资源数 | 只读 Text |
| 权限声明 | Checkbox 组：network / storage / websocket |

用户核对无误后点"下一步"。

#### 步骤 3 — 编辑配置

可编辑字段（表单）：

| 字段 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| name | Input | manifest.name \|\| 文件名 | 游戏名称 |
| version | Input | manifest.version \|\| "1.0.0" | 语义化版本号 |
| entry | Select | 自动检测值 | 从文件列表中选择 |
| type | Radio | 自动推断值 | h5 / flash / unity-webgl |
| permissions | Checkbox | 空 | network / storage / websocket |
| containerMinVersion | Input | "0.1.0" | 容器最低版本 |

底部显示预生成的 manifest.json 预览（只读 code block）。

#### 步骤 4 — 生成与操作

两个按钮：

- **下载 SGPS 包** → 调用 `/packages/generate` → 浏览器下载 zip
- **直接发布** → 弹出对话框选择已有游戏 + 填写版本号和更新日志 → 调用 `/packages/generate-and-publish` → 成功后显示发布结果

两个操作都显示进度状态和结果反馈。

### 状态管理

使用 React state（不使用全局状态），类型定义：

```typescript
interface AnalyzeResponse {
  analyzeToken: string;
  fileName: string;
  sizeBytes: number;
  sha256: string;
  totalFiles: number;
  hasExistingManifest: boolean;
  manifest: {
    name: string;
    version: string;
    type: 'h5' | 'flash' | 'unity-webgl';
    entry: string;
    permissions?: string[];
    containerMinVersion?: string;
  };
  detected: {
    entryCandidates: string[];
    fileList: string[];
  };
}

type PackagerState =
  | { phase: 'upload' }
  | { phase: 'analyzing' }
  | { phase: 'analyzeResult'; result: AnalyzeResponse }
  | { phase: 'editing'; result: AnalyzeResponse; editedManifest: EditedManifest }
  | { phase: 'generating' }
  | { phase: 'generated' }
  | { phase: 'publishing' }
  | { phase: 'error'; message: string };

interface EditedManifest {
  name: string;
  version: string;
  type: 'h5' | 'flash' | 'unity-webgl';
  entry: string;
  permissions: string[];
  containerMinVersion: string;
}
```

### 组件拆分

```
pages/Packager/index.tsx        — 主页面，步骤导航 + 状态机
components/packager/
  UploadStep.tsx                — 步骤1：文件上传
  InspectResultStep.tsx         — 步骤2：检测结果展示
  EditConfigStep.tsx            — 步骤3：编辑配置 + manifest 预览
  GenerateStep.tsx              — 步骤4：生成与操作
  GameSelectorModal.tsx         — 选择目标游戏的弹窗
```

## 后端新增文件

```
box-backend/src/main/java/com/seibox/seibox/store/developer/
  PackageAnalyzeService.java          — 分析原始 ZIP 并自动推断元数据
  AnalyzeSessionManager.java          — analyzeToken 会话管理（可重复使用，30min TTL）
  PackageGeneratorService.java        — 生成 SGPS ZIP 的核心逻辑
  PackageGenerateController.java      — /packages/analyze, /packages/generate, /packages/generate-and-publish 端点
  dto/
    AnalyzeResponse.java              — /packages/analyze 响应 DTO
    AnalyzeSession.java               — 分析会话记录（tempKey, detected manifest, fileList）
    GeneratePublishRequest.java       — /packages/generate-and-publish 请求 DTO

box-backend/src/test/java/com/seibox/seibox/store/developer/
  PackageAnalyzeServiceTest.java      — 单元测试
  PackageGeneratorServiceTest.java    — 单元测试
  PackageGenerateControllerTest.java  — 集成测试
```

## 边界情况

1. **空 ZIP / 无效 ZIP** — quickCheck 已覆盖
2. **ZIP 内无任何可识别文件**（无 .swf、.html、.htm、.wasm）— 返回错误"未能识别游戏类型，请确认包内容"
3. **多个候选 entry** — 全部列出供用户选择，不自动决定
4. **文件名编码问题** — 参考现有 LocalGameServer 的扩展名回退策略，generate 时保留原始 entry 名
5. **超大型包**（>200MB）— inspect 阶段已有大小限制
6. **已存在 manifest.json** — 读取并预填表单，用户仍可覆盖
7. **路径穿越** — 现有 validator 已防护
8. **权限声明为空** — 默认无权限，不自动添加

## 与非功能需求

- 临时文件 TTL 30 分钟（复用现有 InspectSessionManager 机制）
- 生成操作完成后，temp 文件立即清理
- 不支持断点续传（MVP）
