# SeiBox 游戏包规范 + 自动检测 + 审核流 — 设计文档

## 背景

SeiBox 当前最小闭环已通，但每接入一个新游戏都需要人工逆向工程——打开源码确认入口文件、
补充 manifest 信息、手工适配加载流程。4399 分析得出核心结论："平台壳统一，游戏内核多样"，
这意味着平台必须先定义好游戏包的契约，才能承接多样化的游戏内容。

本设计解决三个联动的根问题：
1. 游戏包格式不统一（manifest 信息缺失、入口文件不统一）
2. 开发者接入门槛高（需要理解 SeiBox 内部加载机制才能适配）
3. 缺少内容质量把关（没有审核流程）

## 设计目标

- 定义 SeiBox 游戏包规范（SGPS），让 manifest.json 成为加载链路的唯一契约
- 上传时系统自动检测 manifest 字段，开发者只需确认，无需手写
- 建立管理员审核流程，保证平台内容质量
- 向后兼容：无 manifest 的旧包仍可加载，但标为 legacy

## manifest.json Schema

```json
{
  "name": "吃豆人",
  "version": "1.0.0",
  "type": "h5",
  "entry": "shell.html",
  "permissions": ["storage", "network"],
  "containerMinVersion": "0.1.0"
}
```

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| `name` | string | ✅ | 游戏名称 |
| `version` | string | ✅ | 语义化版本号 (semver) |
| `type` | enum | ✅ | `h5` / `unity-webgl` / `flash` |
| `entry` | string | ✅ | 入口文件路径，相对于包根目录 |
| `permissions` | string[] | 可选 | `network` / `storage` / `websocket`，默认空数组 |
| `containerMinVersion` | string | 可选 | 最低容器版本要求，默认 `0.1.0` |

设计原则：
- `type` + `entry` + `permissions` 三个字段直接映射到 `GameContainerConfig`，加载链路不需要做任何推断
- `permissions` 默认空——不声明就不开放，默认安全
- `containerMinVersion` 为未来容器版本演化预留，当前所有包填 `0.1.0`

## 加载链路改造

### 当前问题

`ZipExtractor.findEntryFile()` 硬编码查找 `index.html`，完全忽略 manifest.json 的 `entry` 字段。
manifest 形同虚设。

### 改造后链路

```
解压 zip → readManifest() → 校验 schema → 取 entry / type / permissions
              ↓
         GameContainerConfig.forGameType(type)
              ↓
         用 manifest.entry 加载入口
              ↓
         （仅当 manifest 不存在时 fallback 到 findEntryFile）
```

| 文件 | 改动 |
|------|------|
| `app/lib/core/cache/zip_extractor.dart` | 新增 `readManifest(rootDir)` 方法；`findEntryFile` 保留但仅在无 manifest 时 fallback |
| `app/lib/presentation/launcher/game_launcher.dart` | `_loadGame()` 传入 manifest 的 type/permissions |
| `app/lib/presentation/webview/game_webview_screen.dart` | 用 `GameContainerConfig.forGameType(type)` 初始化容器 |
| `box-backend/.../GamePackageValidator.java` | 新增 manifest schema 校验：必填字段、type 枚举、entry 路径存在性 |

### 向后兼容

无 manifest 的旧包走原有启发式逻辑，打 warning 日志，容器使用默认 `GameContainerConfig()`。
新上传的包无 manifest 直接拒绝。

## 上传自动检测流程

### 开发者视角

```
1. 开发者打包 zip（不需要任何 SeiBox 特定文件）
2. 上传到开发者门户
3. 系统扫描 zip → 自动检测 → 弹出确认页
4. 开发者确认 / 调整 → 提交审核
5. 管理员审核通过 → 自动入库发布
```

### 自动检测规则

| 字段 | 检测策略 | 示例 |
|------|----------|------|
| `entry` | 扫描 zip 根目录，匹配 `index.html` / `shell.html` / `game.html` / `main.html`；多个候选时让开发者选 | 找到 `index.html`，预填 |
| `type` | 根据文件扩展名推断：有 `.wasm` / `.data` → `unity-webgl`；有 `.swf` → `flash`；其余 → `h5` | 全是 `.html/.js/.png` → `h5` |
| `name` | 取 zip 文件名（去掉扩展名和版本号特征） | `pacman-v1.zip` → `pacman` |
| `version` | 尝试从文件名提取，否则默认 `0.1.0` | `game-2.0.1.zip` → `2.0.1` |
| `permissions` | 扫描 JS/HTML 源码特征：出现 `WebSocket`(keywords) → `websocket`；`fetch` / `XMLHttpRequest` → `network`；`localStorage` / `indexedDB` → `storage` | |

### 涉及改动

| 层 | 改动 |
|----|------|
| 后端新增 `ManifestDetector` | 接收 zip 路径，返回检测结果 + 置信度 |
| 后端 `GameUploadService` | 上传后调用 `ManifestDetector`，返回结果给前端，暂不入库 |
| 后端新增 `ManifestConfirmController` | 接收开发者确认/修改后的 manifest，写入 zip 并入库 |
| 开发者门户 | 上传完成 → 展示检测结果 → 可编辑字段 → 确认提交 |

### 开发者 CLI 校验工具

定位为"预检测"工具，让开发者本地提前知道系统会检测出什么：

```bash
node scripts/seibox-validate.mjs ./my-game/
```

输出示例：
```
✓ 找到入口文件: index.html
✓ 类型推断: h5
✓ 检测到权限需求: network, storage
⚠ 未找到版本号，将使用默认值 0.1.0
```

此工具为独立 Node.js 脚本，零依赖，和上传接口的检测逻辑使用相同的检测规则但独立实现。

## 审核流程

### 完整链路

```
开发者上传 zip
  → 系统自动检测 manifest（预填）
  → 开发者确认 / 调整
  → 提交审核
  → status = pending_review
  → 管理员后台看到待审列表
  → 操作：通过 / 驳回（附原因）/ 要求修改
  → 通过 → status = published，客户端可见
  → 驳回 → 开发者收到通知和原因，可修改后重新提交
```

### 管理员审核页信息

| 信息 | 来源 |
|------|------|
| 游戏名称、类型、版本 | manifest（开发者确认过的） |
| 包大小、文件列表 | 系统扫描 |
| 入口文件内容预览 | 读取 entry HTML 的前 50 行 |
| 截图 / 封面 | 开发者上传时附加（可选字段） |
| 审核历史 | 该游戏之前的提交/驳回记录 |
| 操作按钮 | 通过 / 驳回（附文字反馈） |

### 数据库改动

`mini_game` 表新增字段：
- `review_status` VARCHAR(32) — `pending_review` / `approved` / `rejected`
- `review_comment` TEXT — 管理员审核意见
- `reviewed_at` TIMESTAMP — 审核时间
- `reviewed_by` VARCHAR(64) — 审核人

### 后端改动

| 方法 | 端点 | 说明 |
|------|------|------|
| `submitForReview` | POST `/api/dev/games/{id}/submit` | 开发者提交审核 |
| `approveGame` | POST `/api/admin/games/{id}/approve` | 管理员通过 |
| `rejectGame` | POST `/api/admin/games/{id}/reject` | 管理员驳回 |
| `listPendingGames` | GET `/api/admin/games/pending` | 待审列表 |

### 开发者门户改动

- 上传确认页增加"提交审核"按钮
- 游戏列表页增加审核状态标签：`待审` / `已通过` / `已驳回`
- 驳回状态可展开查看管理员反馈

## 未来提升项（本期不做）

### Agent 智能审核 (P2)

当前人工审核可以被 AI agent 替代或辅助：
- 自动检测恶意代码（eval 滥用、外部脚本注入）
- 自动检测资源劫持风险（导航跳转、弹窗）
- 自动评估游戏包体量合理性
- 人工只处理 agent 标记为 uncertain 的边缘 case

### L2 Bridge SDK (P2)

`seibox-bridge.js` — 让游戏主动调用平台能力（存档云同步、排行榜、支付），
基于当前已实现的 JS Channel 封装。待 L1 规范稳定、有真实第三方游戏需求后再启动。

## 范围内外

| 覆盖 | 不覆盖（本期） |
|------|----------------|
| manifest.json schema 定义与强制校验 | L2 Bridge SDK |
| 加载链路改造（manifest 为真相源） | AI agent 审核 |
| 上传自动检测 + 开发者确认 UI | Flash/Unity 真实运行时支持 |
| 管理员审核流（通过/驳回） | 分成机制、支付系统 |
| CLI 预检测脚本 | 审核规则引擎化 |

## 关键设计约束

- 所有 manifest 相关类型/方法签名在 Flutter 和 Java 两侧保持命名一致
- `ManifestDetector` 的检测规则必须与 CLI 脚本使用相同的算法描述（各实现一遍但逻辑一致）
- 审核操作记录不可删除，保留完整审计链
