# 在玩持久化 + 发现页搜索 设计

## 背景

认证体系已打通，"在玩"页和"发现"页的 UI 壳层已完成但使用 demo 数据。本次将两个页面接入真实数据。"在玩"页从 `CacheIndex` 读取已安装游戏并展示游玩指标；"发现"页增加客户端侧搜索。

## 模块一：在玩持久化

### 目标

1. "在玩"页从 `CacheIndex` 读取真实已安装游戏，不再使用 `_demoGames`
2. 点击游戏卡进入新增的 `GameDetailScreen`，展示游玩指标后由用户决定启动
3. 每次启动记录到 `game_play_history` 表，用于计算"近7天首次"和"近7天玩过"

### 数据层

`CacheIndex` 新增迁移逻辑，创建 `game_play_history` 表：

```sql
CREATE TABLE IF NOT EXISTS game_play_history (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    game_id     INTEGER NOT NULL,
    launched_at INTEGER NOT NULL  -- epoch milliseconds
);
CREATE INDEX IF NOT EXISTS idx_play_history_game
    ON game_play_history(game_id, launched_at);
```

表已存在时跳过（`CacheIndex._dbVersion` 从 1 → 2，在 `onUpgrade` 中执行）。

### 数据写入

`GameLauncher` 进入 `Playing` 状态后写入：

```dart
// GameLauncher._onPlaying() 中：
await cacheIndex.insertPlayHistory(gameId);
```

### 数据读取

`CacheIndex` 新增两个查询方法：

```dart
/// 近 7 天玩过的天数（去重日期）。
Future<int> getPlayDaysInLastWeek(int gameId) async {
  final db = await database;
  final weekAgo = DateTime.now()
      .subtract(const Duration(days: 7))
      .millisecondsSinceEpoch;
  final result = await db.rawQuery(
    'SELECT COUNT(DISTINCT date(launched_at/1000, \'unixepoch\')) AS days '
    'FROM game_play_history WHERE game_id=? AND launched_at>?',
    [gameId, weekAgo],
  );
  return (result.first['days'] as int?) ?? 0;
}

/// 是否为近 7 天首次玩（该 game_id 的最早启动时间落在近 7 天内）。
Future<bool> isFirstPlayedThisWeek(int gameId) async {
  final db = await database;
  final weekAgo = DateTime.now()
      .subtract(const Duration(days: 7))
      .millisecondsSinceEpoch;
  final result = await db.rawQuery(
    'SELECT MIN(launched_at) AS first_launch '
    'FROM game_play_history WHERE game_id=?',
    [gameId],
  );
  final firstLaunch = (result.first['first_launch'] as int?) ?? 0;
  return firstLaunch >= weekAgo;
}
```

### 游戏详情页：`GameDetailScreen`

点击游戏卡 → `GameDetailScreen` → 点"启动" → `GameLauncher`

页面结构：

```
┌──────────────────────────────┐
│        封面渐变背景           │  ← 与 seibox_shell.dart 中
│    [图标]                    │    _gradientForCategory 复用
│    游戏名                    │
│    v1.0.0 · 117 MB          │
│    ActionChip: 动作          │
├──────────────────────────────┤
│  ┌──────────┐ ┌───────────┐  │
│  │ 近7天玩过 │ │ 近7天首次  │  │  ← 两个指标卡片
│  │   3 天   │ │   ✓ 本周  │  │
│  └──────────┘ └───────────┘  │
│  ┌──────────┐ ┌───────────┐  │
│  │  占用空间  │ │ 最后游玩   │  │
│  │ 117 MB   │ │ 2 小时前  │  │
│  └──────────┘ └───────────┘  │
├──────────────────────────────┤
│     [      启动游戏      ]    │  ← FilledButton 主按钮
│     [      清除缓存      ]    │  ← OutlinedButton 次按钮
└──────────────────────────────┘
```

### 交互

- `GameDetailScreen` 通过构造函数接收 `GameSummary`，启动后从 `CacheIndex` 查询指标
- "启动游戏" → `Navigator.push(GameLauncher(...))`，与现有逻辑一致
- "清除缓存" → 确认弹窗 → `CacheIndex.deleteGameCache()` → pop 返回
- 返回时 `GameDetailScreen` 重新查询指标（如果刚启动过，指标已更新）

### 修改文件

| 文件 | 改动 |
|------|------|
| `app/lib/core/cache/cache_index.dart` | `_dbVersion` → 2，`onUpgrade` 创建 `game_play_history`；新增 `insertPlayHistory`、`getPlayDaysInLastWeek`、`isFirstPlayedThisWeek` |
| `app/lib/presentation/launcher/game_launcher.dart` | Playing 状态后调用 `cacheIndex.insertPlayHistory` |
| `app/lib/presentation/home/seibox_shell.dart` | `PlayingPage` 改为从 `CacheIndex` 读取真实数据；游戏卡点击改为 `_openGameDetail` |
| `app/lib/presentation/home/home_screen_controller.dart` | 可新增 `PlayingState` 或在 shell 层直接查询 |

### 新增文件

| 文件 | 职责 |
|------|------|
| `app/lib/presentation/game/game_detail_screen.dart` | 游戏详情启动页 |

---

## 模块二：发现页搜索

### 目标

1. 点击搜索栏推入 `SearchScreen`
2. 客户端侧过滤：从已加载的 `HomeScreenState.games` 匹配 `name`/`description`/`category`
3. 搜索历史持久化，热门搜索静态推荐

### 搜索栏改造

`_DiscoverSearchPill` 从装饰改为可点击，点击推入 `SearchScreen`：

```dart
onTap: () => Navigator.of(context).push(
  MaterialPageRoute(builder: (_) => const SearchScreen()),
)
```

搜索栏文字改为"搜索游戏名称、类型"。

### 搜索页结构

```
SearchScreen
├── 搜索框 + 自动聚焦 + 清除按钮 + 取消按钮
├── 默认态（输入为空）
│   ├── 搜索历史 标题 + 清空按钮
│   ├── 历史标签流（最近 10 条，删除按钮）
│   └── 热门搜索 标题
│       └── 热词标签流（静态：动作/射击/益智/街机/竞速/休闲）
└── 过滤态（输入非空）
    ├── 结果网格（与发现页 _DiscoverGameCard 复用）
    └── 空结果兜底："未找到包含'xxx'的游戏，换个关键词试试"
```

### 数据流

- `SearchScreen` 接收 `List<GameSummary>`（从 `HomeScreenState.games` 传入）
- 或通过 Riverpod 直接 `watch(homeScreenControllerProvider)` 获取
- 过滤逻辑：`game.name.contains(query) || game.description.contains(query) || game.category.contains(query)`（忽略大小写）
- 搜索历史用 `SharedPreferences` 存储 JSON 数组，最多 10 条，去重

### 新增文件

| 文件 | 职责 |
|------|------|
| `app/lib/presentation/search/search_screen.dart` | 搜索页 UI + 过滤逻辑 + 历史管理 |

### 修改文件

| 文件 | 改动 |
|------|------|
| `app/lib/presentation/home/seibox_shell.dart` | `_DiscoverSearchPill` 改为可点击，推入 `SearchScreen` |

---

## 不改动

- 后端所有代码
- `GameLauncher` 除新增一行 `insertPlayHistory` 外不变
- `DownloadManager`、`ZipExtractor`、`LocalGameServer`、`GameWebViewScreen`
- "社区"页、"我的"页（本次不涉及）

## 依赖

- `shared_preferences` — **需新增**，用于搜索历史持久化。推荐版本 `^2.3.0`

## 验收标准

### 在玩

1. 已安装游戏出现在"在玩"页，按最近访问时间排序
2. 无安装游戏时显示空态引导
3. 点击游戏卡进入详情页，显示真实指标（近7天玩过天数、是否首次、占用空间、最后游玩）
4. 启动游戏后指标更新（再进入详情页可见）
5. 详情页可清除缓存并返回
6. 详情页可启动游戏进入 GameLauncher

### 搜索

1. 点击搜索栏进入搜索页，搜索框自动聚焦
2. 输入关键词后实时过滤游戏列表
3. 搜索结果卡片可点击进入游戏详情页
4. 搜索历史保存最近 10 条，可删除单条或清空全部
5. 无匹配结果显示兜底提示
6. 点击取消或返回不出栈
