# SeiBox 社区系统设计

## 背景

认证体系已打通，社区页 UI 壳层已存在。本次搭建完整的社区后端+客户端，实现帖子发布/浏览/评论/点赞闭环。

## 核心设计决策

| 决策 | 选择 |
|------|------|
| 帖子内容 | 富文本（支持图片） |
| 图片存储 | 本地磁盘 |
| 话题体系 | 预设固定分区，角色权限控制 |
| 评论结构 | 单层平铺（贴吧式） |
| 排序 | 热门（7天窗口）/ 最新发布 / 最新回复，默认热门 |
| 发帖限制 | 按角色限制各话题发帖数量 |

## 数据模型

### 话题表

```sql
CREATE TABLE community_category (
    id            SERIAL PRIMARY KEY,
    name          VARCHAR(64) NOT NULL,
    slug          VARCHAR(64) NOT NULL UNIQUE,
    color         VARCHAR(7) NOT NULL DEFAULT '#63B85E',
    sort_order    INT NOT NULL DEFAULT 0,
    required_role VARCHAR(32) DEFAULT NULL,  -- NULL=所有用户可用
    post_limit    INT NOT NULL DEFAULT 10,    -- 每日发帖上限
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

种子数据：

| name | slug | required_role | post_limit |
|------|------|--------------|------------|
| 官方发布 | official | admin | - |
| 游戏攻略 | guide | NULL | 5 |
| 闲聊灌水 | chat | NULL | 10 |
| BUG反馈 | bug | NULL | 3 |
| 版本讨论 | version | NULL | 5 |

### 帖子表

```sql
CREATE TABLE community_post (
    id              SERIAL PRIMARY KEY,
    category_id     INT NOT NULL REFERENCES community_category(id),
    author_id       BIGINT NOT NULL REFERENCES mini_user(id),
    title           VARCHAR(128) NOT NULL,
    content         TEXT NOT NULL,             -- HTML
    view_count      INT NOT NULL DEFAULT 0,
    like_count      INT NOT NULL DEFAULT 0,
    comment_count   INT NOT NULL DEFAULT 0,
    is_pinned       BOOLEAN NOT NULL DEFAULT false,
    is_essence      BOOLEAN NOT NULL DEFAULT false,
    hot_score       DOUBLE PRECISION NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_comment_at TIMESTAMPTZ
);
CREATE INDEX idx_post_category ON community_post(category_id, created_at DESC);
CREATE INDEX idx_post_hot ON community_post(hot_score DESC);
CREATE INDEX idx_post_author ON community_post(author_id);
```

### 评论表

```sql
CREATE TABLE community_comment (
    id          SERIAL PRIMARY KEY,
    post_id     INT NOT NULL REFERENCES community_post(id) ON DELETE CASCADE,
    author_id   BIGINT NOT NULL REFERENCES mini_user(id),
    content     TEXT NOT NULL,
    like_count  INT NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_comment_post ON community_comment(post_id, created_at ASC);
```

### 点赞表

```sql
CREATE TABLE community_like (
    id          SERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES mini_user(id),
    target_type VARCHAR(16) NOT NULL,  -- 'post' | 'comment'
    target_id   INT NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, target_type, target_id)
);
```

### 图片表

```sql
CREATE TABLE community_image (
    id            SERIAL PRIMARY KEY,
    uploader_id   BIGINT NOT NULL REFERENCES mini_user(id),
    file_path     VARCHAR(512) NOT NULL,
    original_name VARCHAR(256),
    file_size     BIGINT NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

## 热度算法

近 7 天窗口 + 互动加权，定时刷新（每 10 分钟）：

```
time_factor = (hours_since_post + 2) ^ 1.5
hot_score = (like_count * 2 + comment_count * 3 + view_count * 0.5) / time_factor
```

- 点赞权重 2，评论权重 3，浏览权重 0.5
- 分母用 `hours + 2` 防止新帖分母过小，指数 1.5 保证时效衰减
- 超过 7 天的帖子热度假定为 0（不参与热门排序）
- 置顶帖始终排在热门排序最前面

## API 设计

所有接口前缀 `/api/community`，除 GET 列表/详情外均需认证。

### 话题

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/categories` | 返回话题列表（含当前用户各话题今日已发帖数） |

### 帖子

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/posts` | 帖子列表，query: `category`, `sort`(hot/new/reply), `page`, `size`(默认20) |
| GET | `/posts/{id}` | 帖子详情（+1 浏览数） |
| POST | `/posts` | 发帖，body: `{ categoryId, title, content }` |
| DELETE | `/posts/{id}` | 删帖（作者或管理员） |
| POST | `/posts/{id}/like` | 点赞/取消点赞（toggle） |

### 评论

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/posts/{id}/comments` | 评论列表，按时间升序，query: `page`, `size`(默认50) |
| POST | `/posts/{id}/comments` | 发表评论，body: `{ content }` |
| DELETE | `/comments/{id}` | 删除评论（作者或管理员） |
| POST | `/comments/{id}/like` | 点赞/取消点赞 |

### 图片

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/images/upload` | 上传图片（multipart），返回 `{ url }` |
| GET | `/images/{filename}` | 访问图片（静态资源） |

## Flutter 客户端

### 社区页改造

当前 `CommunityPage` 为静态 demo，需改为从 API 读取：

```
CommunityPage
├── 搜索/发帖入口栏
├── 话题标签流（_CommunityCategoryWrap → API 数据）
├── 排序切换（热门 / 最新 / 回复）
├── 帖子列表（下拉刷新 + 上滑加载更多）
│   └── 帖子卡：标题、摘要、话题标签、作者、时间、互动数
└── 空态/错误态/加载态
```

### 新增页面

| 页面 | 路由 | 说明 |
|------|------|------|
| `PostDetailScreen` | push | 帖子全文 + 评论区 + 发评论 |
| `CreatePostScreen` | push | 选话题 + 标题输入 + 富文本编辑 + 图片上传 + 发布 |
| `ImagePreviewScreen` | push | 图片全屏查看 |

### 交互

- 点击帖子卡 → `PostDetailScreen`
- 点击话题标签（帖子内或话题流） → 筛选该话题的帖子列表
- 发帖按钮 → `CreatePostScreen`，发布后返回并刷新列表
- 帖子列表支持分页（`page`/`size`），`ScrollController` 触底加载更多
- 点赞 toggle，即时更新 UI（乐观更新）

### 富文本编辑

使用 `flutter_quill` 包提供基础富文本能力：
- 加粗、斜体、下划线
- 标题层级（H1-H3）
- 插入图片（先上传获取 URL，再嵌入）
- 内容以 HTML 格式提交到后端

## 文件规划

### 后端新增

| 文件 | 职责 |
|------|------|
| `box-backend/.../community/CommunityCategory.java` | 话题实体 |
| `box-backend/.../community/CommunityPost.java` | 帖子实体 |
| `box-backend/.../community/CommunityComment.java` | 评论实体 |
| `box-backend/.../community/CommunityLike.java` | 点赞实体 |
| `box-backend/.../community/CommunityImage.java` | 图片实体 |
| `box-backend/.../community/CommunityCategoryRepository.java` | 话题数据访问 |
| `box-backend/.../community/CommunityPostRepository.java` | 帖子数据访问 |
| `box-backend/.../community/CommunityCommentRepository.java` | 评论数据访问 |
| `box-backend/.../community/CommunityLikeRepository.java` | 点赞数据访问 |
| `box-backend/.../community/CommunityService.java` | 业务逻辑 + 热度计算 |
| `box-backend/.../community/CommunityController.java` | REST 控制器 |
| `box-backend/.../community/HotScoreScheduler.java` | 热度定时刷新 |
| `box-backend/.../community/dto/*.java` | 请求/响应 DTO |
| `box-backend/.../db/migration/V4__community.sql` | Flyway 迁移 |

### Flutter 新增

| 文件 | 职责 |
|------|------|
| `app/lib/domain/model/community_models.dart` | 帖子/评论/话题数据模型 |
| `app/lib/core/network/community_service.dart` | 社区 API 封装 |
| `app/lib/presentation/community/post_detail_screen.dart` | 帖子详情 + 评论 |
| `app/lib/presentation/community/create_post_screen.dart` | 发帖页 |
| `app/lib/presentation/community/community_controller.dart` | 社区页状态管理 |

### Flutter 修改

| 文件 | 改动 |
|------|------|
| `app/lib/presentation/home/seibox_shell.dart` | `CommunityPage` 接入 API 数据 |
| `app/lib/app.dart` | 注册新路由或确认 push 方式 |
| `app/pubspec.yaml` | 新增 `flutter_quill` 依赖 |

## 图片上传流程

```
客户端: 选择图片 → POST /api/community/images/upload (multipart)
服务端: 校验类型/大小 → 存到 {seibox.upload.dir}/community/images/{uuid}.{ext}
       → INSERT community_image → 返回 {"url": "/api/community/images/{uuid}.{ext}"}
客户端: 拿到 URL → 嵌入编辑器 → 内容以 <img src="url"> 形式提交
```

配置项（`application.yml`）：
```yaml
seibox:
  community:
    upload:
      max-file-size: 10485760  # 10MB
      allowed-types: image/png,image/jpeg,image/gif,image/webp
```

## 发帖限制

- 话题的 `required_role` 不为 NULL 时，只有匹配角色及以上可见/可用
- 每日发帖上限由 `community_category.post_limit` 控制
- `GET /categories` 返回当前用户每个话题今日已发帖数，前端据此禁用按钮

## 依赖

### 后端
- Spring Boot JPA / JDBC（已有）
- Flyway 迁移（已有）

### Flutter
- `flutter_quill` — **需新增**，富文本编辑器，推荐版本 `^10.8.0`
- `flutter_riverpod`（已有）
- `dio`（已有）

## 验收标准

1. 社区页从 API 加载真实话题和帖子列表
2. 三种排序可切换，默认热门
3. 点击话题标签过滤帖子
4. 点击帖子进入详情页，显示全文和评论区
5. 可发表评论，评论按时间升序排列
6. 帖子/评论可点赞（toggle），即时更新
7. 发帖页支持富文本编辑和图片上传
8. 图片上传有大小和类型校验
9. 官方话题仅管理员可见可选
10. 发帖超限时给出提示
11. 热度定时刷新，7 天外帖子不参与热门排序
