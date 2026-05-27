# 社区系统 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 搭建完整社区系统——帖子发布/浏览/评论/点赞闭环，后端 Spring Boot + Flutter 客户端

**Architecture:** 后端：5 张新表 → Entity → Repository → Service → Controller，热度定时刷新。客户端：CommunityService（API 封装）→ CommunityController（Riverpod）→ 页面层（列表/详情/发帖）

**Tech Stack:** Spring Boot 3 + JDBC, Flutter + Riverpod + flutter_quill

---

### Task 1: Flyway 数据库迁移

**Files:**
- Create: `box-backend/src/main/resources/db/migration/V5__add_community_tables.sql`

- [ ] **Step 1: 创建迁移脚本**

```sql
CREATE TABLE community_category (
    id            SERIAL PRIMARY KEY,
    name          VARCHAR(64) NOT NULL,
    slug          VARCHAR(64) NOT NULL UNIQUE,
    color         VARCHAR(7) NOT NULL DEFAULT '#63B85E',
    sort_order    INT NOT NULL DEFAULT 0,
    required_role VARCHAR(32) DEFAULT NULL,
    post_limit    INT NOT NULL DEFAULT 10,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE community_post (
    id              SERIAL PRIMARY KEY,
    category_id     INT NOT NULL REFERENCES community_category(id),
    author_id       BIGINT NOT NULL REFERENCES mini_user(id),
    title           VARCHAR(128) NOT NULL,
    content         TEXT NOT NULL,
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

CREATE TABLE community_comment (
    id          SERIAL PRIMARY KEY,
    post_id     INT NOT NULL REFERENCES community_post(id) ON DELETE CASCADE,
    author_id   BIGINT NOT NULL REFERENCES mini_user(id),
    content     TEXT NOT NULL,
    like_count  INT NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_comment_post ON community_comment(post_id, created_at ASC);

CREATE TABLE community_like (
    id          SERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES mini_user(id),
    target_type VARCHAR(16) NOT NULL,
    target_id   INT NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, target_type, target_id)
);

CREATE TABLE community_image (
    id            SERIAL PRIMARY KEY,
    uploader_id   BIGINT NOT NULL REFERENCES mini_user(id),
    file_path     VARCHAR(512) NOT NULL,
    original_name VARCHAR(256),
    file_size     BIGINT NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 种子数据
INSERT INTO community_category (name, slug, color, sort_order, required_role, post_limit) VALUES
    ('官方发布', 'official',   '#D06A6A', 0, 'admin', 0),
    ('游戏攻略', 'guide',     '#63B85E', 1, NULL,    5),
    ('闲聊灌水', 'chat',      '#7ED8BF', 2, NULL,    10),
    ('BUG反馈',  'bug',       '#F0C97A', 3, NULL,    3),
    ('版本讨论', 'version',   '#86B9FF', 4, NULL,    5);
```

- [ ] **Step 2: 提交**

```bash
git add box-backend/src/main/resources/db/migration/V5__add_community_tables.sql
git commit -m "feat: add community tables migration (V5)"
```

---

### Task 2: 社区实体类

**Files:**
- Create: `box-backend/src/main/java/com/seibox/seibox/community/entity/CommunityCategory.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/entity/CommunityPost.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/entity/CommunityComment.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/entity/CommunityLike.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/entity/CommunityImage.java`

- [ ] **Step 1: 创建实体类**

```java
// CommunityCategory.java
package com.seibox.seibox.community.entity;

import java.time.Instant;

public class CommunityCategory {
    private Integer id;
    private String name;
    private String slug;
    private String color;
    private int sortOrder;
    private String requiredRole;
    private int postLimit;
    private Instant createdAt;

    public CommunityCategory() {}

    // getters + setters (full)
    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public String getRequiredRole() { return requiredRole; }
    public void setRequiredRole(String requiredRole) { this.requiredRole = requiredRole; }
    public int getPostLimit() { return postLimit; }
    public void setPostLimit(int postLimit) { this.postLimit = postLimit; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
```

```java
// CommunityPost.java
package com.seibox.seibox.community.entity;

import java.time.Instant;

public class CommunityPost {
    private Integer id;
    private int categoryId;
    private long authorId;
    private String title;
    private String content;
    private int viewCount;
    private int likeCount;
    private int commentCount;
    private boolean isPinned;
    private boolean isEssence;
    private double hotScore;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant lastCommentAt;

    // 联表字段（非数据库列）
    private String authorNickname;
    private String categoryName;
    private String categoryColor;
    private boolean likedByCurrentUser;

    public CommunityPost() {}

    // getters + setters
    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public int getCategoryId() { return categoryId; }
    public void setCategoryId(int categoryId) { this.categoryId = categoryId; }
    public long getAuthorId() { return authorId; }
    public void setAuthorId(long authorId) { this.authorId = authorId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public int getViewCount() { return viewCount; }
    public void setViewCount(int viewCount) { this.viewCount = viewCount; }
    public int getLikeCount() { return likeCount; }
    public void setLikeCount(int likeCount) { this.likeCount = likeCount; }
    public int getCommentCount() { return commentCount; }
    public void setCommentCount(int commentCount) { this.commentCount = commentCount; }
    public boolean isPinned() { return isPinned; }
    public void setPinned(boolean pinned) { isPinned = pinned; }
    public boolean isEssence() { return isEssence; }
    public void setEssence(boolean essence) { isEssence = essence; }
    public double getHotScore() { return hotScore; }
    public void setHotScore(double hotScore) { this.hotScore = hotScore; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Instant getLastCommentAt() { return lastCommentAt; }
    public void setLastCommentAt(Instant lastCommentAt) { this.lastCommentAt = lastCommentAt; }
    public String getAuthorNickname() { return authorNickname; }
    public void setAuthorNickname(String authorNickname) { this.authorNickname = authorNickname; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public String getCategoryColor() { return categoryColor; }
    public void setCategoryColor(String categoryColor) { this.categoryColor = categoryColor; }
    public boolean isLikedByCurrentUser() { return likedByCurrentUser; }
    public void setLikedByCurrentUser(boolean likedByCurrentUser) { this.likedByCurrentUser = likedByCurrentUser; }
}
```

```java
// CommunityComment.java
package com.seibox.seibox.community.entity;

import java.time.Instant;

public class CommunityComment {
    private Integer id;
    private int postId;
    private long authorId;
    private String content;
    private int likeCount;
    private Instant createdAt;

    private String authorNickname;
    private boolean likedByCurrentUser;

    public CommunityComment() {}

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public int getPostId() { return postId; }
    public void setPostId(int postId) { this.postId = postId; }
    public long getAuthorId() { return authorId; }
    public void setAuthorId(long authorId) { this.authorId = authorId; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public int getLikeCount() { return likeCount; }
    public void setLikeCount(int likeCount) { this.likeCount = likeCount; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public String getAuthorNickname() { return authorNickname; }
    public void setAuthorNickname(String authorNickname) { this.authorNickname = authorNickname; }
    public boolean isLikedByCurrentUser() { return likedByCurrentUser; }
    public void setLikedByCurrentUser(boolean likedByCurrentUser) { this.likedByCurrentUser = likedByCurrentUser; }
}
```

```java
// CommunityLike.java
package com.seibox.seibox.community.entity;

import java.time.Instant;

public class CommunityLike {
    private Integer id;
    private long userId;
    private String targetType; // "post" | "comment"
    private int targetId;
    private Instant createdAt;

    public CommunityLike() {}

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public String getTargetType() { return targetType; }
    public void setTargetType(String targetType) { this.targetType = targetType; }
    public int getTargetId() { return targetId; }
    public void setTargetId(int targetId) { this.targetId = targetId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
```

```java
// CommunityImage.java
package com.seibox.seibox.community.entity;

import java.time.Instant;

public class CommunityImage {
    private Integer id;
    private long uploaderId;
    private String filePath;
    private String originalName;
    private long fileSize;
    private Instant createdAt;

    public CommunityImage() {}

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public long getUploaderId() { return uploaderId; }
    public void setUploaderId(long uploaderId) { this.uploaderId = uploaderId; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public String getOriginalName() { return originalName; }
    public void setOriginalName(String originalName) { this.originalName = originalName; }
    public long getFileSize() { return fileSize; }
    public void setFileSize(long fileSize) { this.fileSize = fileSize; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
```

- [ ] **Step 2: 提交**

```bash
git add box-backend/src/main/java/com/seibox/seibox/community/entity/
git commit -m "feat: add community entity classes"
```

---

### Task 3: 社区 DTO

**Files:**
- Create: `box-backend/src/main/java/com/seibox/seibox/community/dto/CreatePostRequest.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/dto/CreateCommentRequest.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/dto/PostListResponse.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/dto/PostDetailResponse.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/dto/CommentResponse.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/dto/CategoryResponse.java`

- [ ] **Step 1: 创建 DTO records**

```java
// CreatePostRequest.java
package com.seibox.seibox.community.dto;

public record CreatePostRequest(int categoryId, String title, String content) {}
```

```java
// CreateCommentRequest.java
package com.seibox.seibox.community.dto;

public record CreateCommentRequest(String content) {}
```

```java
// PostListResponse.java
package com.seibox.seibox.community.dto;

import java.time.Instant;

public record PostListResponse(
    int id,
    String title,
    String contentPreview,     // 前 120 字符纯文本
    int categoryId,
    String categoryName,
    String categoryColor,
    long authorId,
    String authorNickname,
    int viewCount,
    int likeCount,
    int commentCount,
    boolean isPinned,
    boolean isEssence,
    boolean likedByCurrentUser,
    double hotScore,
    Instant createdAt,
    Instant lastCommentAt
) {}
```

```java
// PostDetailResponse.java
package com.seibox.seibox.community.dto;

import java.time.Instant;

public record PostDetailResponse(
    int id,
    String title,
    String content,             // 完整 HTML
    int categoryId,
    String categoryName,
    String categoryColor,
    long authorId,
    String authorNickname,
    int viewCount,
    int likeCount,
    int commentCount,
    boolean isPinned,
    boolean isEssence,
    boolean likedByCurrentUser,
    Instant createdAt,
    Instant updatedAt
) {}
```

```java
// CommentResponse.java
package com.seibox.seibox.community.dto;

import java.time.Instant;

public record CommentResponse(
    int id,
    int postId,
    long authorId,
    String authorNickname,
    String content,
    int likeCount,
    boolean likedByCurrentUser,
    Instant createdAt
) {}
```

```java
// CategoryResponse.java
package com.seibox.seibox.community.dto;

public record CategoryResponse(
    int id,
    String name,
    String slug,
    String color,
    int sortOrder,
    String requiredRole,
    int postLimit,
    int todayPostCount          // 当前用户今日已发帖数
) {}
```

- [ ] **Step 2: 提交**

```bash
git add box-backend/src/main/java/com/seibox/seibox/community/dto/
git commit -m "feat: add community DTO records"
```

---

### Task 4: Repository 层

**Files:**
- Create: `box-backend/src/main/java/com/seibox/seibox/community/repository/CommunityCategoryRepository.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/repository/CommunityPostRepository.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/repository/CommunityCommentRepository.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/repository/CommunityLikeRepository.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/repository/CommunityImageRepository.java`

- [ ] **Step 1: 创建 Repository**

```java
// CommunityCategoryRepository.java
package com.seibox.seibox.community.repository;

import com.seibox.seibox.community.entity.CommunityCategory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public class CommunityCategoryRepository {
    private final JdbcTemplate jdbc;
    private final RowMapper<CommunityCategory> rowMapper = (rs, _) -> {
        var c = new CommunityCategory();
        c.setId(rs.getInt("id"));
        c.setName(rs.getString("name"));
        c.setSlug(rs.getString("slug"));
        c.setColor(rs.getString("color"));
        c.setSortOrder(rs.getInt("sort_order"));
        c.setRequiredRole(rs.getString("required_role"));
        c.setPostLimit(rs.getInt("post_limit"));
        c.setCreatedAt(rs.getTimestamp("created_at").toInstant());
        return c;
    };

    public CommunityCategoryRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<CommunityCategory> findAll() {
        return jdbc.query("SELECT * FROM community_category ORDER BY sort_order", rowMapper);
    }

    public Optional<CommunityCategory> findById(int id) {
        var list = jdbc.query("SELECT * FROM community_category WHERE id=?", rowMapper, id);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.getFirst());
    }

    public Optional<CommunityCategory> findBySlug(String slug) {
        var list = jdbc.query("SELECT * FROM community_category WHERE slug=?", rowMapper, slug);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.getFirst());
    }

    public int countTodayPosts(int categoryId, long userId) {
        var sql = """
            SELECT COUNT(*) FROM community_post
            WHERE category_id=? AND author_id=?
              AND created_at >= CURRENT_DATE
        """;
        var result = jdbc.queryForObject(sql, Integer.class, categoryId, userId);
        return result != null ? result : 0;
    }
}
```

```java
// CommunityPostRepository.java
package com.seibox.seibox.community.repository;

import com.seibox.seibox.community.entity.CommunityPost;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import java.sql.Statement;
import java.time.Instant;
import java.util.*;

@Repository
public class CommunityPostRepository {
    private final JdbcTemplate jdbc;

    public CommunityPostRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public CommunityPost insert(CommunityPost post) {
        var sql = """
            INSERT INTO community_post (category_id, author_id, title, content,
                view_count, like_count, comment_count, is_pinned, is_essence,
                hot_score, created_at, updated_at, last_comment_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
        """;
        var keyHolder = new GeneratedKeyHolder();
        var now = Instant.now();
        jdbc.update(con -> {
            var ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, post.getCategoryId());
            ps.setLong(2, post.getAuthorId());
            ps.setString(3, post.getTitle());
            ps.setString(4, post.getContent());
            ps.setInt(5, 0); ps.setInt(6, 0); ps.setInt(7, 0);
            ps.setBoolean(8, false); ps.setBoolean(9, false);
            ps.setDouble(10, 0);
            ps.setObject(11, now); ps.setObject(12, now); ps.setObject(13, null);
            return ps;
        }, keyHolder);
        post.setId(Objects.requireNonNull(keyHolder.getKey()).intValue());
        return post;
    }

    public Optional<CommunityPost> findById(int id, Long currentUserId) {
        var sql = """
            SELECT p.*, u.nickname AS author_nickname,
                   c.name AS category_name, c.color AS category_color,
                   EXISTS(SELECT 1 FROM community_like l
                     WHERE l.user_id=? AND l.target_type='post' AND l.target_id=p.id) AS liked
            FROM community_post p
            JOIN mini_user u ON p.author_id = u.id
            JOIN community_category c ON p.category_id = c.id
            WHERE p.id=?
        """;
        var list = jdbc.query(sql, postRowMapper(), currentUserId != null ? currentUserId : 0, id);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.getFirst());
    }

    public List<CommunityPost> findList(Integer categoryId, String sort, int page, int size,
                                         Long currentUserId) {
        var where = new StringBuilder();
        var params = new ArrayList<>();
        if (categoryId != null) {
            where.append(" AND p.category_id=?");
            params.add(categoryId);
        }
        String orderBy = switch (sort != null ? sort : "hot") {
            case "new" -> "p.created_at DESC";
            case "reply" -> "p.last_comment_at DESC NULLS LAST, p.created_at DESC";
            default -> "p.is_pinned DESC, p.hot_score DESC, p.created_at DESC";
        };
        params.add(currentUserId != null ? currentUserId : 0);
        params.add(size);
        params.add(page * size);
        var sql = """
            SELECT p.*, u.nickname AS author_nickname,
                   c.name AS category_name, c.color AS category_color,
                   EXISTS(SELECT 1 FROM community_like l
                     WHERE l.user_id=? AND l.target_type='post' AND l.target_id=p.id) AS liked
            FROM community_post p
            JOIN mini_user u ON p.author_id = u.id
            JOIN community_category c ON p.category_id = c.id
            WHERE 1=1 %s
            ORDER BY %s
            LIMIT ? OFFSET ?
        """.formatted(where, orderBy);
        return jdbc.query(sql, postRowMapper(), params.toArray());
    }

    public int countByCategory(Integer categoryId) {
        if (categoryId != null)
            return jdbc.queryForObject("SELECT COUNT(*) FROM community_post WHERE category_id=?", Integer.class, categoryId);
        return jdbc.queryForObject("SELECT COUNT(*) FROM community_post", Integer.class);
    }

    public void incrementViews(int postId) {
        jdbc.update("UPDATE community_post SET view_count=view_count+1 WHERE id=?", postId);
    }

    public void incrementComments(int postId) {
        jdbc.update("UPDATE community_post SET comment_count=comment_count+1, last_comment_at=NOW() WHERE id=?", postId);
    }

    public void updateHotScores() {
        jdbc.update("""
            UPDATE community_post SET hot_score =
                (like_count * 2.0 + comment_count * 3.0 + view_count * 0.5)
                / POWER(EXTRACT(EPOCH FROM (NOW() - created_at)) / 3600.0 + 2, 1.5)
            WHERE created_at >= NOW() - INTERVAL '7 days'
        """);
        jdbc.update("UPDATE community_post SET hot_score=0 WHERE created_at < NOW() - INTERVAL '7 days'");
    }

    public void updateLikeCount(int postId, int delta) {
        jdbc.update("UPDATE community_post SET like_count=GREATEST(0, like_count+?) WHERE id=?", delta, postId);
    }

    public void delete(int postId) {
        jdbc.update("DELETE FROM community_post WHERE id=?", postId);
    }

    private RowMapper<CommunityPost> postRowMapper() {
        return (rs, _) -> {
            var p = new CommunityPost();
            p.setId(rs.getInt("id"));
            p.setCategoryId(rs.getInt("category_id"));
            p.setAuthorId(rs.getLong("author_id"));
            p.setTitle(rs.getString("title"));
            p.setContent(rs.getString("content"));
            p.setViewCount(rs.getInt("view_count"));
            p.setLikeCount(rs.getInt("like_count"));
            p.setCommentCount(rs.getInt("comment_count"));
            p.setPinned(rs.getBoolean("is_pinned"));
            p.setEssence(rs.getBoolean("is_essence"));
            p.setHotScore(rs.getDouble("hot_score"));
            p.setCreatedAt(rs.getTimestamp("created_at").toInstant());
            var updatedAt = rs.getTimestamp("updated_at");
            if (updatedAt != null) p.setUpdatedAt(updatedAt.toInstant());
            var lastCommentAt = rs.getTimestamp("last_comment_at");
            if (lastCommentAt != null) p.setLastCommentAt(lastCommentAt.toInstant());
            p.setAuthorNickname(rs.getString("author_nickname"));
            p.setCategoryName(rs.getString("category_name"));
            p.setCategoryColor(rs.getString("category_color"));
            p.setLikedByCurrentUser(rs.getBoolean("liked"));
            return p;
        };
    }
}
```

```java
// CommunityCommentRepository.java
package com.seibox.seibox.community.repository;

import com.seibox.seibox.community.entity.CommunityComment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import java.sql.Statement;
import java.time.Instant;
import java.util.*;

@Repository
public class CommunityCommentRepository {
    private final JdbcTemplate jdbc;
    public CommunityCommentRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public CommunityComment insert(CommunityComment comment) {
        var sql = "INSERT INTO community_comment (post_id, author_id, content, like_count, created_at) VALUES (?,?,?,0,?)";
        var keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            var ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, comment.getPostId());
            ps.setLong(2, comment.getAuthorId());
            ps.setString(3, comment.getContent());
            ps.setObject(4, Instant.now());
            return ps;
        }, keyHolder);
        comment.setId(Objects.requireNonNull(keyHolder.getKey()).intValue());
        return comment;
    }

    public List<CommunityComment> findByPostId(int postId, Long currentUserId, int page, int size) {
        return jdbc.query("""
            SELECT c.*, u.nickname AS author_nickname,
                   EXISTS(SELECT 1 FROM community_like l
                     WHERE l.user_id=? AND l.target_type='comment' AND l.target_id=c.id) AS liked
            FROM community_comment c
            JOIN mini_user u ON c.author_id = u.id
            WHERE c.post_id=?
            ORDER BY c.created_at ASC
            LIMIT ? OFFSET ?
        """, (rs, _) -> {
            var c = new CommunityComment();
            c.setId(rs.getInt("id"));
            c.setPostId(rs.getInt("post_id"));
            c.setAuthorId(rs.getLong("author_id"));
            c.setContent(rs.getString("content"));
            c.setLikeCount(rs.getInt("like_count"));
            c.setCreatedAt(rs.getTimestamp("created_at").toInstant());
            c.setAuthorNickname(rs.getString("author_nickname"));
            c.setLikedByCurrentUser(rs.getBoolean("liked"));
            return c;
        }, currentUserId != null ? currentUserId : 0, postId, size, page * size);
    }

    public void updateLikeCount(int commentId, int delta) {
        jdbc.update("UPDATE community_comment SET like_count=GREATEST(0, like_count+?) WHERE id=?", delta, commentId);
    }

    public void delete(int commentId) {
        jdbc.update("DELETE FROM community_comment WHERE id=?", commentId);
    }
}
```

```java
// CommunityLikeRepository.java
package com.seibox.seibox.community.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CommunityLikeRepository {
    private final JdbcTemplate jdbc;
    public CommunityLikeRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public boolean exists(long userId, String targetType, int targetId) {
        var result = jdbc.queryForObject(
            "SELECT COUNT(*) FROM community_like WHERE user_id=? AND target_type=? AND target_id=?",
            Integer.class, userId, targetType, targetId);
        return result != null && result > 0;
    }

    public void add(long userId, String targetType, int targetId) {
        jdbc.update("INSERT INTO community_like (user_id, target_type, target_id) VALUES (?,?,?) ON CONFLICT DO NOTHING",
            userId, targetType, targetId);
    }

    public void remove(long userId, String targetType, int targetId) {
        jdbc.update("DELETE FROM community_like WHERE user_id=? AND target_type=? AND target_id=?",
            userId, targetType, targetId);
    }
}
```

```java
// CommunityImageRepository.java
package com.seibox.seibox.community.repository;

import com.seibox.seibox.community.entity.CommunityImage;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import java.sql.Statement;
import java.time.Instant;
import java.util.Objects;

@Repository
public class CommunityImageRepository {
    private final JdbcTemplate jdbc;
    public CommunityImageRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public CommunityImage insert(CommunityImage img) {
        var sql = "INSERT INTO community_image (uploader_id, file_path, original_name, file_size, created_at) VALUES (?,?,?,?,?)";
        var keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            var ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, img.getUploaderId());
            ps.setString(2, img.getFilePath());
            ps.setString(3, img.getOriginalName());
            ps.setLong(4, img.getFileSize());
            ps.setObject(5, Instant.now());
            return ps;
        }, keyHolder);
        img.setId(Objects.requireNonNull(keyHolder.getKey()).intValue());
        return img;
    }
}
```

- [ ] **Step 2: 提交**

```bash
git add box-backend/src/main/java/com/seibox/seibox/community/repository/
git commit -m "feat: add community repository layer"
```

---

### Task 5: CommunityService + HotScoreScheduler

**Files:**
- Create: `box-backend/src/main/java/com/seibox/seibox/community/CommunityService.java`
- Create: `box-backend/src/main/java/com/seibox/seibox/community/HotScoreScheduler.java`

- [ ] **Step 1: 创建 CommunityService**

```java
package com.seibox.seibox.community;

import com.seibox.seibox.community.dto.*;
import com.seibox.seibox.community.entity.*;
import com.seibox.seibox.community.repository.*;
import com.seibox.seibox.storage.StorageService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class CommunityService {
    private final CommunityCategoryRepository categoryRepo;
    private final CommunityPostRepository postRepo;
    private final CommunityCommentRepository commentRepo;
    private final CommunityLikeRepository likeRepo;
    private final CommunityImageRepository imageRepo;
    private final StorageService storage;

    private static final Pattern PLAIN_TEXT = Pattern.compile("<[^>]*>");
    private static final int PREVIEW_LEN = 120;

    public CommunityService(CommunityCategoryRepository categoryRepo,
                            CommunityPostRepository postRepo,
                            CommunityCommentRepository commentRepo,
                            CommunityLikeRepository likeRepo,
                            CommunityImageRepository imageRepo,
                            StorageService storage) {
        this.categoryRepo = categoryRepo;
        this.postRepo = postRepo;
        this.commentRepo = commentRepo;
        this.likeRepo = likeRepo;
        this.imageRepo = imageRepo;
        this.storage = storage;
    }

    // ── Category ───────────────────────────────────────────

    public List<CategoryResponse> getCategories(Long userId) {
        return categoryRepo.findAll().stream().map(c -> {
            int today = userId != null ? categoryRepo.countTodayPosts(c.getId(), userId) : 0;
            return new CategoryResponse(c.getId(), c.getName(), c.getSlug(),
                c.getColor(), c.getSortOrder(), c.getRequiredRole(), c.getPostLimit(), today);
        }).toList();
    }

    // ── Post ───────────────────────────────────────────────

    public List<PostListResponse> listPosts(Integer categoryId, String sort,
                                            int page, int size, Long userId) {
        return postRepo.findList(categoryId, sort, page, size, userId).stream()
            .map(this::toListResponse).toList();
    }

    public PostDetailResponse getPost(int id, Long userId) {
        var post = postRepo.findById(id, userId)
            .orElseThrow(() -> new NoSuchElementException("帖子不存在"));
        postRepo.incrementViews(id);
        return toDetailResponse(post);
    }

    @Transactional
    public PostDetailResponse createPost(CreatePostRequest req, long authorId, String userRole) {
        var cat = categoryRepo.findById(req.categoryId())
            .orElseThrow(() -> new IllegalArgumentException("话题不存在"));

        if (cat.getRequiredRole() != null && !userRole.equals(cat.getRequiredRole())) {
            throw new SecurityException("该话题仅限 %s 发布".formatted(cat.getRequiredRole()));
        }

        int today = categoryRepo.countTodayPosts(req.categoryId(), authorId);
        if (cat.getPostLimit() > 0 && today >= cat.getPostLimit()) {
            throw new IllegalStateException("今日发帖已达上限 (%d)".formatted(cat.getPostLimit()));
        }

        var post = new CommunityPost();
        post.setCategoryId(req.categoryId());
        post.setAuthorId(authorId);
        post.setTitle(req.title());
        post.setContent(req.content());
        postRepo.insert(post);

        return getPost(post.getId(), authorId);
    }

    @Transactional
    public void deletePost(int postId, long userId, String userRole) {
        var post = postRepo.findById(postId, null)
            .orElseThrow(() -> new NoSuchElementException("帖子不存在"));
        if (post.getAuthorId() != userId && !"admin".equals(userRole)) {
            throw new SecurityException("无权删除此帖子");
        }
        postRepo.delete(postId);
    }

    // ── Comment ────────────────────────────────────────────

    public List<CommentResponse> listComments(int postId, Long userId, int page, int size) {
        return commentRepo.findByPostId(postId, userId, page, size).stream()
            .map(this::toCommentResponse).toList();
    }

    @Transactional
    public CommentResponse createComment(int postId, CreateCommentRequest req, long authorId) {
        var comment = new CommunityComment();
        comment.setPostId(postId);
        comment.setAuthorId(authorId);
        comment.setContent(req.content());
        commentRepo.insert(comment);
        postRepo.incrementComments(postId);

        var result = commentRepo.findByPostId(postId, authorId, 0, 100).stream()
            .filter(c -> c.getId() == comment.getId()).findFirst()
            .orElseThrow();
        return toCommentResponse(result);
    }

    @Transactional
    public void deleteComment(int commentId, long userId, String userRole) {
        var comments = commentRepo.findByPostId(0, null, 0, 1000);
        var target = comments.stream().filter(c -> c.getId() == commentId).findFirst()
            .orElseThrow(() -> new NoSuchElementException("评论不存在"));
        if (target.getAuthorId() != userId && !"admin".equals(userRole)) {
            throw new SecurityException("无权删除此评论");
        }
        commentRepo.delete(commentId);
    }

    // ── Like ───────────────────────────────────────────────

    @Transactional
    public boolean toggleLike(long userId, String targetType, int targetId) {
        if (likeRepo.exists(userId, targetType, targetId)) {
            likeRepo.remove(userId, targetType, targetId);
            updateLikeCount(targetType, targetId, -1);
            return false;
        } else {
            likeRepo.add(userId, targetType, targetId);
            updateLikeCount(targetType, targetId, 1);
            return true;
        }
    }

    private void updateLikeCount(String type, int targetId, int delta) {
        if ("post".equals(type)) postRepo.updateLikeCount(targetId, delta);
        else commentRepo.updateLikeCount(targetId, delta);
    }

    // ── Image ──────────────────────────────────────────────

    public String uploadImage(MultipartFile file, long uploaderId) throws IOException {
        var img = new CommunityImage();
        img.setUploaderId(uploaderId);
        img.setOriginalName(file.getOriginalFilename());
        img.setFileSize(file.getSize());

        // 类型校验
        var contentType = file.getContentType();
        if (contentType == null || !contentType.matches("image/(png|jpeg|gif|webp)")) {
            throw new IllegalArgumentException("不支持的图片类型: " + contentType);
        }
        if (file.getSize() > 10 * 1024 * 1024) {
            throw new IllegalArgumentException("图片大小不能超过 10MB");
        }

        var filename = UUID.randomUUID() + getExtension(file.getOriginalFilename());
        var storedPath = storage.store(file.getInputStream(), "community/images/" + filename, file.getSize());
        img.setFilePath(storedPath);
        imageRepo.insert(img);

        return "/api/community/images/" + filename;
    }

    private String getExtension(String name) {
        if (name == null || !name.contains(".")) return "";
        return name.substring(name.lastIndexOf('.'));
    }

    // ── Mapping helpers ────────────────────────────────────

    private PostListResponse toListResponse(CommunityPost p) {
        return new PostListResponse(p.getId(), p.getTitle(),
            PLAIN_TEXT.matcher(p.getContent()).replaceAll("")
                .substring(0, Math.min(p.getContent().length(), PREVIEW_LEN)),
            p.getCategoryId(), p.getCategoryName(), p.getCategoryColor(),
            p.getAuthorId(), p.getAuthorNickname(),
            p.getViewCount(), p.getLikeCount(), p.getCommentCount(),
            p.isPinned(), p.isEssence(), p.isLikedByCurrentUser(),
            p.getHotScore(), p.getCreatedAt(), p.getLastCommentAt());
    }

    private PostDetailResponse toDetailResponse(CommunityPost p) {
        return new PostDetailResponse(p.getId(), p.getTitle(), p.getContent(),
            p.getCategoryId(), p.getCategoryName(), p.getCategoryColor(),
            p.getAuthorId(), p.getAuthorNickname(),
            p.getViewCount(), p.getLikeCount(), p.getCommentCount(),
            p.isPinned(), p.isEssence(), p.isLikedByCurrentUser(),
            p.getCreatedAt(), p.getUpdatedAt());
    }

    private CommentResponse toCommentResponse(CommunityComment c) {
        return new CommentResponse(c.getId(), c.getPostId(),
            c.getAuthorId(), c.getAuthorNickname(), c.getContent(),
            c.getLikeCount(), c.isLikedByCurrentUser(), c.getCreatedAt());
    }
}
```

- [ ] **Step 2: 创建 HotScoreScheduler**

```java
package com.seibox.seibox.community;

import com.seibox.seibox.community.repository.CommunityPostRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class HotScoreScheduler {
    private static final Logger log = LoggerFactory.getLogger(HotScoreScheduler.class);
    private final CommunityPostRepository postRepo;

    public HotScoreScheduler(CommunityPostRepository postRepo) {
        this.postRepo = postRepo;
    }

    @Scheduled(fixedRate = 600_000) // 每 10 分钟
    public void refreshHotScores() {
        log.debug("Refreshing hot scores...");
        postRepo.updateHotScores();
    }
}
```

- [ ] **Step 3: 提交**

```bash
git add box-backend/src/main/java/com/seibox/seibox/community/
git commit -m "feat: add CommunityService and HotScoreScheduler"
```

---

### Task 6: CommunityController + SecurityConfig 更新

**Files:**
- Create: `box-backend/src/main/java/com/seibox/seibox/community/CommunityController.java`
- Modify: `box-backend/src/main/java/com/seibox/seibox/common/SecurityConfig.java`

- [ ] **Step 1: 创建 CommunityController**

```java
package com.seibox.seibox.community;

import com.seibox.seibox.common.ApiResponse;
import com.seibox.seibox.common.CurrentUser;
import com.seibox.seibox.community.dto.*;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/community")
public class CommunityController {
    private final CommunityService service;

    public CommunityController(CommunityService service) { this.service = service; }

    @GetMapping("/categories")
    public ApiResponse<List<CategoryResponse>> categories() {
        Long userId = CurrentUser.getUserIdOrNull();
        return ApiResponse.ok(service.getCategories(userId));
    }

    @GetMapping("/posts")
    public ApiResponse<List<PostListResponse>> posts(
            @RequestParam(required = false) Integer category,
            @RequestParam(defaultValue = "hot") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long userId = CurrentUser.getUserIdOrNull();
        return ApiResponse.ok(service.listPosts(category, sort, page, size, userId));
    }

    @GetMapping("/posts/{id}")
    public ApiResponse<PostDetailResponse> postDetail(@PathVariable int id) {
        Long userId = CurrentUser.getUserIdOrNull();
        return ApiResponse.ok(service.getPost(id, userId));
    }

    @PostMapping("/posts")
    public ApiResponse<PostDetailResponse> createPost(@RequestBody CreatePostRequest req) {
        long userId = CurrentUser.requireUserId();
        String role = CurrentUser.getRoleOrDefault("user");
        return ApiResponse.ok(service.createPost(req, userId, role));
    }

    @DeleteMapping("/posts/{id}")
    public ApiResponse<Void> deletePost(@PathVariable int id) {
        long userId = CurrentUser.requireUserId();
        String role = CurrentUser.getRoleOrDefault("user");
        service.deletePost(id, userId, role);
        return ApiResponse.ok(null);
    }

    @PostMapping("/posts/{id}/like")
    public ApiResponse<Boolean> likePost(@PathVariable int id) {
        long userId = CurrentUser.requireUserId();
        return ApiResponse.ok(service.toggleLike(userId, "post", id));
    }

    @GetMapping("/posts/{id}/comments")
    public ApiResponse<List<CommentResponse>> comments(
            @PathVariable int id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        Long userId = CurrentUser.getUserIdOrNull();
        return ApiResponse.ok(service.listComments(id, userId, page, size));
    }

    @PostMapping("/posts/{id}/comments")
    public ApiResponse<CommentResponse> createComment(
            @PathVariable int id, @RequestBody CreateCommentRequest req) {
        long userId = CurrentUser.requireUserId();
        return ApiResponse.ok(service.createComment(id, req, userId));
    }

    @DeleteMapping("/comments/{id}")
    public ApiResponse<Void> deleteComment(@PathVariable int id) {
        long userId = CurrentUser.requireUserId();
        String role = CurrentUser.getRoleOrDefault("user");
        service.deleteComment(id, userId, role);
        return ApiResponse.ok(null);
    }

    @PostMapping("/comments/{id}/like")
    public ApiResponse<Boolean> likeComment(@PathVariable int id) {
        long userId = CurrentUser.requireUserId();
        return ApiResponse.ok(service.toggleLike(userId, "comment", id));
    }

    @PostMapping(value = "/images/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<String> uploadImage(@RequestParam("file") MultipartFile file) throws IOException {
        long userId = CurrentUser.requireUserId();
        return ApiResponse.ok(service.uploadImage(file, userId));
    }
}
```

- [ ] **Step 2: 修改 SecurityConfig 添加社区路由权限**

```java
// SecurityConfig.java filterChain 方法中，在 "/api/client/**" 行后添加：
.requestMatchers(HttpMethod.GET, "/api/community/posts/**").permitAll()
.requestMatchers(HttpMethod.GET, "/api/community/categories").permitAll()
.requestMatchers(HttpMethod.GET, "/api/community/images/**").permitAll()
.requestMatchers("/api/community/**").authenticated()
```

需要在文件头部新增 `import org.springframework.http.HttpMethod;`

- [ ] **Step 3: 修改 CurrentUser 添加辅助方法**

`CurrentUser.java` 新增两个静态方法：

```java
public static Long getUserIdOrNull() {
    try {
        return requireUserId();
    } catch (Exception e) {
        return null;
    }
}

public static String getRoleOrDefault(String defaultRole) {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth != null && auth.getPrincipal() instanceof TokenUser user) {
        return user.getRole() != null ? user.getRole() : defaultRole;
    }
    return defaultRole;
}
```

- [ ] **Step 4: 提交**

```bash
git add box-backend/src/main/java/com/seibox/seibox/community/CommunityController.java
git add box-backend/src/main/java/com/seibox/seibox/common/
git commit -m "feat: add CommunityController and wire security config"
```

---

### Task 7: Flutter 社区数据模型

**Files:**
- Create: `app/lib/domain/model/community_models.dart`

- [ ] **Step 1: 创建 community_models.dart**

```dart
class CommunityCategory {
  final int id;
  final String name;
  final String slug;
  final String color;
  final int sortOrder;
  final String? requiredRole;
  final int postLimit;
  final int todayPostCount;

  const CommunityCategory({
    required this.id,
    required this.name,
    required this.slug,
    required this.color,
    required this.sortOrder,
    this.requiredRole,
    required this.postLimit,
    required this.todayPostCount,
  });

  factory CommunityCategory.fromJson(Map<String, dynamic> json) {
    return CommunityCategory(
      id: json['id'] as int,
      name: json['name'] as String,
      slug: json['slug'] as String,
      color: json['color'] as String? ?? '#63B85E',
      sortOrder: (json['sortOrder'] as num?)?.toInt() ?? 0,
      requiredRole: json['requiredRole'] as String?,
      postLimit: (json['postLimit'] as num?)?.toInt() ?? 10,
      todayPostCount: (json['todayPostCount'] as num?)?.toInt() ?? 0,
    );
  }
}

class PostSummary {
  final int id;
  final String title;
  final String contentPreview;
  final int categoryId;
  final String categoryName;
  final String categoryColor;
  final int authorId;
  final String authorNickname;
  final int viewCount;
  final int likeCount;
  final int commentCount;
  final bool isPinned;
  final bool isEssence;
  final bool likedByCurrentUser;
  final double hotScore;
  final DateTime createdAt;
  final DateTime? lastCommentAt;

  const PostSummary({
    required this.id,
    required this.title,
    required this.contentPreview,
    required this.categoryId,
    required this.categoryName,
    required this.categoryColor,
    required this.authorId,
    required this.authorNickname,
    required this.viewCount,
    required this.likeCount,
    required this.commentCount,
    required this.isPinned,
    required this.isEssence,
    required this.likedByCurrentUser,
    required this.hotScore,
    required this.createdAt,
    this.lastCommentAt,
  });

  factory PostSummary.fromJson(Map<String, dynamic> json) {
    return PostSummary(
      id: json['id'] as int,
      title: json['title'] as String,
      contentPreview: json['contentPreview'] as String? ?? '',
      categoryId: json['categoryId'] as int,
      categoryName: json['categoryName'] as String? ?? '',
      categoryColor: json['categoryColor'] as String? ?? '#63B85E',
      authorId: json['authorId'] as int,
      authorNickname: json['authorNickname'] as String? ?? '',
      viewCount: (json['viewCount'] as num?)?.toInt() ?? 0,
      likeCount: (json['likeCount'] as num?)?.toInt() ?? 0,
      commentCount: (json['commentCount'] as num?)?.toInt() ?? 0,
      isPinned: json['isPinned'] as bool? ?? false,
      isEssence: json['isEssence'] as bool? ?? false,
      likedByCurrentUser: json['likedByCurrentUser'] as bool? ?? false,
      hotScore: (json['hotScore'] as num?)?.toDouble() ?? 0,
      createdAt: DateTime.parse(json['createdAt'] as String),
      lastCommentAt: json['lastCommentAt'] != null
          ? DateTime.parse(json['lastCommentAt'] as String)
          : null,
    );
  }
}

class PostDetail {
  final int id;
  final String title;
  final String content;
  final int categoryId;
  final String categoryName;
  final String categoryColor;
  final int authorId;
  final String authorNickname;
  final int viewCount;
  final int likeCount;
  final int commentCount;
  final bool isPinned;
  final bool isEssence;
  final bool likedByCurrentUser;
  final DateTime createdAt;
  final DateTime updatedAt;

  const PostDetail({
    required this.id,
    required this.title,
    required this.content,
    required this.categoryId,
    required this.categoryName,
    required this.categoryColor,
    required this.authorId,
    required this.authorNickname,
    required this.viewCount,
    required this.likeCount,
    required this.commentCount,
    required this.isPinned,
    required this.isEssence,
    required this.likedByCurrentUser,
    required this.createdAt,
    required this.updatedAt,
  });

  factory PostDetail.fromJson(Map<String, dynamic> json) {
    return PostDetail(
      id: json['id'] as int,
      title: json['title'] as String,
      content: json['content'] as String? ?? '',
      categoryId: json['categoryId'] as int,
      categoryName: json['categoryName'] as String? ?? '',
      categoryColor: json['categoryColor'] as String? ?? '#63B85E',
      authorId: json['authorId'] as int,
      authorNickname: json['authorNickname'] as String? ?? '',
      viewCount: (json['viewCount'] as num?)?.toInt() ?? 0,
      likeCount: (json['likeCount'] as num?)?.toInt() ?? 0,
      commentCount: (json['commentCount'] as num?)?.toInt() ?? 0,
      isPinned: json['isPinned'] as bool? ?? false,
      isEssence: json['isEssence'] as bool? ?? false,
      likedByCurrentUser: json['likedByCurrentUser'] as bool? ?? false,
      createdAt: DateTime.parse(json['createdAt'] as String),
      updatedAt: DateTime.parse(json['updatedAt'] as String),
    );
  }
}

class CommentItem {
  final int id;
  final int postId;
  final int authorId;
  final String authorNickname;
  final String content;
  final int likeCount;
  final bool likedByCurrentUser;
  final DateTime createdAt;

  const CommentItem({
    required this.id,
    required this.postId,
    required this.authorId,
    required this.authorNickname,
    required this.content,
    required this.likeCount,
    required this.likedByCurrentUser,
    required this.createdAt,
  });

  factory CommentItem.fromJson(Map<String, dynamic> json) {
    return CommentItem(
      id: json['id'] as int,
      postId: json['postId'] as int,
      authorId: json['authorId'] as int,
      authorNickname: json['authorNickname'] as String? ?? '',
      content: json['content'] as String? ?? '',
      likeCount: (json['likeCount'] as num?)?.toInt() ?? 0,
      likedByCurrentUser: json['likedByCurrentUser'] as bool? ?? false,
      createdAt: DateTime.parse(json['createdAt'] as String),
    );
  }
}
```

- [ ] **Step 2: 提交**

```bash
git add app/lib/domain/model/community_models.dart
git commit -m "feat: add community data models"
```

---

### Task 8: Flutter CommunityService + 配置更新

**Files:**
- Create: `app/lib/core/network/community_service.dart`
- Modify: `app/pubspec.yaml`（新增 flutter_quill 依赖）
- Modify: `app/lib/core/di/providers.dart`（新增 communityServiceProvider）

- [ ] **Step 1: 创建 CommunityService**

```dart
import '../../domain/model/community_models.dart';
import 'api_client.dart';

class CommunityService {
  final ApiClient _client;

  CommunityService(this._client);

  Future<List<CommunityCategory>> getCategories() async {
    final json = await _client.getJson('/api/community/categories');
    final list = json['data'] as List;
    return list.map((e) => CommunityCategory.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<List<PostSummary>> getPosts({
    int? category,
    String sort = 'hot',
    int page = 0,
    int size = 20,
  }) async {
    final json = await _client.getJson('/api/community/posts', queryParameters: {
      if (category != null) 'category': category.toString(),
      'sort': sort,
      'page': page.toString(),
      'size': size.toString(),
    });
    final list = json['data'] as List;
    return list.map((e) => PostSummary.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<PostDetail> getPostDetail(int id) async {
    final json = await _client.getJson('/api/community/posts/$id');
    return PostDetail.fromJson(json['data'] as Map<String, dynamic>);
  }

  Future<PostDetail> createPost(int categoryId, String title, String content) async {
    final json = await _client.postJson('/api/community/posts', data: {
      'categoryId': categoryId,
      'title': title,
      'content': content,
    });
    return PostDetail.fromJson(json['data'] as Map<String, dynamic>);
  }

  Future<void> deletePost(int id) async {
    await _client.postJson('/api/community/posts/$id');
  }

  Future<bool> likePost(int id) async {
    final json = await _client.postJson('/api/community/posts/$id/like');
    return json['data'] as bool;
  }

  Future<List<CommentItem>> getComments(int postId, {int page = 0, int size = 50}) async {
    final json = await _client.getJson('/api/community/posts/$postId/comments', queryParameters: {
      'page': page.toString(),
      'size': size.toString(),
    });
    final list = json['data'] as List;
    return list.map((e) => CommentItem.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<CommentItem> createComment(int postId, String content) async {
    final json = await _client.postJson('/api/community/posts/$postId/comments', data: {
      'content': content,
    });
    return CommentItem.fromJson(json['data'] as Map<String, dynamic>);
  }

  Future<void> deleteComment(int id) async {
    await _client.postJson('/api/community/comments/$id');
  }

  Future<bool> likeComment(int id) async {
    final json = await _client.postJson('/api/community/comments/$id/like');
    return json['data'] as bool;
  }
}
```

- [ ] **Step 2: 新增 flutter_quill 依赖**

```bash
cd app && flutter pub add flutter_quill
```

- [ ] **Step 3: 在 providers.dart 新增 communityServiceProvider**

```dart
// 在 providers.dart 文件末尾追加：
final communityServiceProvider = Provider<CommunityService>((ref) {
  return CommunityService(ref.watch(apiClientProvider));
});
```

需要新增 import：
```dart
import '../network/community_service.dart';
```

- [ ] **Step 4: 提交**

```bash
git add app/lib/core/network/community_service.dart app/lib/core/di/providers.dart app/pubspec.yaml app/pubspec.lock
git commit -m "feat: add Flutter CommunityService and flutter_quill"
```

---

### Task 9: Flutter CommunityController (Riverpod)

**Files:**
- Create: `app/lib/presentation/community/community_controller.dart`

- [ ] **Step 1: 创建 community_controller.dart**

```dart
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/di/providers.dart';
import '../../domain/model/community_models.dart';

class CommunityState {
  final bool isLoading;
  final List<CommunityCategory> categories;
  final List<PostSummary> posts;
  final int? selectedCategoryId;
  final String sortMode;
  final String? errorMessage;
  final bool hasMore;

  const CommunityState({
    required this.isLoading,
    required this.categories,
    required this.posts,
    this.selectedCategoryId,
    this.sortMode = 'hot',
    this.errorMessage,
    this.hasMore = true,
  });

  CommunityState copyWith({
    bool? isLoading,
    List<CommunityCategory>? categories,
    List<PostSummary>? posts,
    int? selectedCategoryId,
    bool clearCategory = false,
    String? sortMode,
    String? errorMessage,
    bool? hasMore,
  }) {
    return CommunityState(
      isLoading: isLoading ?? this.isLoading,
      categories: categories ?? this.categories,
      posts: posts ?? this.posts,
      selectedCategoryId: clearCategory ? null : (selectedCategoryId ?? this.selectedCategoryId),
      sortMode: sortMode ?? this.sortMode,
      errorMessage: errorMessage,
      hasMore: hasMore ?? this.hasMore,
    );
  }

  factory CommunityState.initial() => const CommunityState(
    isLoading: true,
    categories: [],
    posts: [],
  );
}

class CommunityController extends StateNotifier<CommunityState> {
  final Ref _ref;

  CommunityController(this._ref) : super(CommunityState.initial());

  Future<void> init() async {
    final service = _ref.read(communityServiceProvider);
    try {
      final categories = await service.getCategories();
      final posts = await service.getPosts(sort: state.sortMode);
      state = state.copyWith(
        isLoading: false,
        categories: categories,
        posts: posts,
        hasMore: posts.length >= 20,
      );
    } catch (e) {
      state = state.copyWith(isLoading: false, errorMessage: e.toString());
    }
  }

  Future<void> selectCategory(int? categoryId) async {
    state = state.copyWith(
      isLoading: true,
      selectedCategoryId: categoryId,
      clearCategory: categoryId == null,
    );
    await _loadPosts(page: 0);
  }

  Future<void> changeSort(String sort) async {
    state = state.copyWith(sortMode: sort, isLoading: true);
    await _loadPosts(page: 0);
  }

  Future<void> loadMore() async {
    if (!state.hasMore || state.isLoading) return;
    await _loadPosts(page: (state.posts.length ~/ 20));
  }

  Future<void> refresh() async {
    await _loadPosts(page: 0);
  }

  Future<void> _loadPosts({required int page}) async {
    final service = _ref.read(communityServiceProvider);
    try {
      final posts = await service.getPosts(
        category: state.selectedCategoryId,
        sort: state.sortMode,
        page: page,
      );
      state = state.copyWith(
        isLoading: false,
        posts: page == 0 ? posts : [...state.posts, ...posts],
        hasMore: posts.length >= 20,
        errorMessage: null,
      );
    } catch (e) {
      state = state.copyWith(isLoading: false, errorMessage: e.toString());
    }
  }
}

final communityControllerProvider =
    StateNotifierProvider<CommunityController, CommunityState>((ref) {
  return CommunityController(ref);
});
```

- [ ] **Step 2: 提交**

```bash
git add app/lib/presentation/community/community_controller.dart
git commit -m "feat: add CommunityController with pagination and sort"
```

---

### Task 10: 改造 CommunityPage 接入真实数据

**Files:**
- Modify: `app/lib/presentation/home/seibox_shell.dart`

- [ ] **Step 1: 重写 CommunityPage**

`CommunityPage` 从 `StatelessWidget` 改为 `ConsumerStatefulWidget`，使用 `CommunityController`：

```dart
class CommunityPage extends ConsumerStatefulWidget {
  final VoidCallback onOpenLogin;

  const CommunityPage({super.key, required this.onOpenLogin});

  @override
  ConsumerState<CommunityPage> createState() => _CommunityPageState();
}

class _CommunityPageState extends ConsumerState<CommunityPage> {
  final _scrollCtrl = ScrollController();

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      ref.read(communityControllerProvider.notifier).init();
    });
    _scrollCtrl.addListener(() {
      if (_scrollCtrl.position.pixels >= _scrollCtrl.position.maxScrollExtent - 200) {
        ref.read(communityControllerProvider.notifier).loadMore();
      }
    });
  }

  @override
  void dispose() {
    _scrollCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(communityControllerProvider);
    final authState = ref.watch(authNotifierProvider);

    if (state.isLoading && state.posts.isEmpty) {
      return const _DiscoverStateScreen(
        title: '加载社区中',
        subtitle: '正在拉取社区内容，请稍候。',
        icon: Icons.forum_rounded,
      );
    }

    return DecoratedBox(
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [Color(0xFFFBFCFA), Color(0xFFF4F8F2)],
        ),
      ),
      child: RefreshIndicator(
        onRefresh: () async {
          await ref.read(communityControllerProvider.notifier).refresh();
        },
        child: CustomScrollView(
          controller: _scrollCtrl,
          physics: const AlwaysScrollableScrollPhysics(),
          slivers: [
            SliverToBoxAdapter(child: _CommunityHeader()),
            // 登录卡片
            SliverToBoxAdapter(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
                child: _CommunityLoginCard(onOpenLogin: widget.onOpenLogin),
              ),
            ),
            // 话题标签流
            SliverToBoxAdapter(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
                child: _CommunityCategoryTabs(
                  categories: state.categories,
                  selectedId: state.selectedCategoryId,
                  onSelect: (id) => ref.read(communityControllerProvider.notifier).selectCategory(id),
                ),
              ),
            ),
            // 排序切换
            SliverToBoxAdapter(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
                child: _SortSwitcher(
                  current: state.sortMode,
                  onChanged: (s) => ref.read(communityControllerProvider.notifier).changeSort(s),
                ),
              ),
            ),
            // 帖子列表
            if (state.posts.isEmpty)
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.all(40),
                  child: Center(
                    child: Text(
                      state.errorMessage ?? '暂无帖子，快来发布第一篇吧',
                      style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                        color: const Color(0xFF8B958E),
                      ),
                    ),
                  ),
                ),
              )
            else
              SliverList(
                delegate: SliverChildBuilderDelegate(
                  (context, index) {
                    final post = state.posts[index];
                    return Padding(
                      padding: EdgeInsets.fromLTRB(16, 0, 16, index == state.posts.length - 1 ? 24 : 12),
                      child: _PostCard(
                        post: post,
                        onTap: () => Navigator.of(context).push(
                          MaterialPageRoute(
                            builder: (_) => PostDetailScreen(postId: post.id),
                          ),
                        ),
                      ),
                    );
                  },
                  childCount: state.posts.length,
                ),
              ),
          ],
        ),
      ),
    );
  }
}
```

新增组件：`_CommunityCategoryTabs`、`_SortSwitcher`、`_PostCard`（添加到文件末尾）

```dart
class _CommunityCategoryTabs extends StatelessWidget {
  final List<CommunityCategory> categories;
  final int? selectedId;
  final ValueChanged<int?> onSelect;

  const _CommunityCategoryTabs({
    required this.categories,
    required this.selectedId,
    required this.onSelect,
  });

  @override
  Widget build(BuildContext context) {
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      child: Row(
        children: [
          _CategoryTab(label: '全部', selected: selectedId == null, onTap: () => onSelect(null)),
          for (final c in categories)
            _CategoryTab(
              label: c.name,
              color: Color(int.parse('FF${c.color.substring(1)}', radix: 16)),
              selected: selectedId == c.id,
              onTap: () => onSelect(c.id),
            ),
        ],
      ),
    );
  }
}

class _CategoryTab extends StatelessWidget {
  final String label;
  final Color? color;
  final bool selected;
  final VoidCallback onTap;

  const _CategoryTab({
    required this.label,
    this.color,
    required this.selected,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(right: 8),
      child: GestureDetector(
        onTap: onTap,
        child: Container(
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
          decoration: BoxDecoration(
            color: selected ? (color ?? const Color(0xFF63B85E)) : const Color(0xFFF5F7F4),
            borderRadius: BorderRadius.circular(999),
          ),
          child: Text(
            label,
            style: TextStyle(
              color: selected ? Colors.white : const Color(0xFF4D5850),
              fontSize: 13,
              fontWeight: FontWeight.w700,
            ),
          ),
        ),
      ),
    );
  }
}

class _SortSwitcher extends StatelessWidget {
  final String current;
  final ValueChanged<String> onChanged;

  const _SortSwitcher({required this.current, required this.onChanged});

  @override
  Widget build(BuildContext context) {
    const sorts = [
      ('hot', '热门'),
      ('new', '最新'),
      ('reply', '回复'),
    ];
    return Row(
      children: sorts.map((s) {
        final active = current == s.$1;
        return Padding(
          padding: const EdgeInsets.only(right: 4),
          child: TextButton(
            onPressed: () => onChanged(s.$1),
            style: TextButton.styleFrom(
              foregroundColor: active ? const Color(0xFF63B85E) : const Color(0xFF8B958E),
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
            ),
            child: Text(s.$2),
          ),
        );
      }).toList(),
    );
  }
}

class _PostCard extends StatelessWidget {
  final PostSummary post;
  final VoidCallback onTap;

  const _PostCard({required this.post, required this.onTap});

  @override
  Widget build(BuildContext context) {
    return Material(
      color: Colors.white,
      borderRadius: BorderRadius.circular(22),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            border: Border.all(color: const Color(0xFFE7EEE2)),
            borderRadius: BorderRadius.circular(22),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                    decoration: BoxDecoration(
                      color: Color(int.parse('1A${post.categoryColor.substring(1)}', radix: 16)),
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      post.categoryName,
                      style: TextStyle(
                        color: Color(int.parse('FF${post.categoryColor.substring(1)}', radix: 16)),
                        fontSize: 11,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                  if (post.isPinned) ...[
                    const SizedBox(width: 6),
                    const Text('置顶', style: TextStyle(color: Color(0xFFD06A6A), fontSize: 11, fontWeight: FontWeight.w700)),
                  ],
                ],
              ),
              const SizedBox(height: 10),
              Text(post.title, style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w800)),
              const SizedBox(height: 6),
              Text(post.contentPreview, maxLines: 2, overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.bodySmall?.copyWith(color: const Color(0xFF7D8880))),
              const SizedBox(height: 12),
              Row(
                children: [
                  Text(post.authorNickname, style: Theme.of(context).textTheme.labelSmall?.copyWith(color: const Color(0xFF8B958E))),
                  const Spacer(),
                  _PostStat(icon: Icons.visibility_outlined, value: '${post.viewCount}'),
                  const SizedBox(width: 12),
                  _PostStat(icon: Icons.chat_bubble_outline_rounded, value: '${post.commentCount}'),
                  const SizedBox(width: 12),
                  _PostStat(icon: post.likedByCurrentUser ? Icons.favorite : Icons.favorite_border, value: '${post.likeCount}',
                    active: post.likedByCurrentUser),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _PostStat extends StatelessWidget {
  final IconData icon;
  final String value;
  final bool active;

  const _PostStat({required this.icon, required this.value, this.active = false});

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(icon, size: 14, color: active ? const Color(0xFFD06A6A) : const Color(0xFF8B958E)),
        const SizedBox(width: 3),
        Text(value, style: TextStyle(fontSize: 12, color: active ? const Color(0xFFD06A6A) : const Color(0xFF8B958E))),
      ],
    );
  }
}
```

原有的静态 `_CommunityCategoryWrap`、`_ForumTile`、`_CommunityHighlightCard`、`_CommunityPostCard` 可以删除。

- [ ] **Step 2: 提交**

```bash
git add app/lib/presentation/home/seibox_shell.dart
git commit -m "feat: rewrite CommunityPage with real API data"
```

---

### Task 11: 创建 PostDetailScreen

**Files:**
- Create: `app/lib/presentation/community/post_detail_screen.dart`

- [ ] **Step 1: 创建 post_detail_screen.dart**

```dart
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/di/providers.dart';
import '../../domain/model/community_models.dart';
import '../auth/login_screen.dart';

class PostDetailScreen extends ConsumerStatefulWidget {
  final int postId;

  const PostDetailScreen({super.key, required this.postId});

  @override
  ConsumerState<PostDetailScreen> createState() => _PostDetailScreenState();
}

class _PostDetailScreenState extends ConsumerState<PostDetailScreen> {
  PostDetail? _post;
  List<CommentItem> _comments = [];
  final _commentCtrl = TextEditingController();
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _commentCtrl.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    final service = ref.read(communityServiceProvider);
    try {
      final post = await service.getPostDetail(widget.postId);
      final comments = await service.getComments(widget.postId);
      if (!mounted) return;
      setState(() { _post = post; _comments = comments; _loading = false; });
    } catch (e) {
      if (!mounted) return;
      setState(() { _error = e.toString(); _loading = false; });
    }
  }

  Future<void> _submitComment() async {
    final text = _commentCtrl.text.trim();
    if (text.isEmpty) return;

    final authState = ref.read(authNotifierProvider);
    if (authState is! Authenticated) {
      Navigator.of(context).push(MaterialPageRoute(builder: (_) => const LoginScreen()));
      return;
    }

    final service = ref.read(communityServiceProvider);
    try {
      await service.createComment(widget.postId, text);
      _commentCtrl.clear();
      _load();
    } catch (e) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('评论失败: $e')));
    }
  }

  Future<void> _toggleLikePost() async {
    final authState = ref.read(authNotifierProvider);
    if (authState is! Authenticated) {
      Navigator.of(context).push(MaterialPageRoute(builder: (_) => const LoginScreen()));
      return;
    }
    final service = ref.read(communityServiceProvider);
    try {
      await service.likePost(widget.postId);
      _load();
    } catch (_) {}
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Scaffold(body: Center(child: CircularProgressIndicator()));
    if (_error != null) return Scaffold(appBar: AppBar(), body: Center(child: Text(_error!)));

    final post = _post!;
    final categoryColor = Color(int.parse('FF${post.categoryColor.substring(1)}', radix: 16));

    return Scaffold(
      extendBody: true,
      backgroundColor: const Color(0xFFF3F7F1),
      appBar: AppBar(
        backgroundColor: Colors.transparent,
        surfaceTintColor: Colors.transparent,
        title: Text(post.categoryName, style: TextStyle(color: categoryColor, fontWeight: FontWeight.w700)),
      ),
      body: Column(
        children: [
          Expanded(
            child: SingleChildScrollView(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  // 标题
                  Text(post.title, style: Theme.of(context).textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.w800)),
                  const SizedBox(height: 10),
                  // 作者信息
                  Row(
                    children: [
                      Container(
                        width: 36, height: 36,
                        decoration: BoxDecoration(
                          shape: BoxShape.circle,
                          gradient: LinearGradient(
                            colors: [categoryColor, categoryColor.withValues(alpha: 0.6)],
                          ),
                        ),
                        alignment: Alignment.center,
                        child: Text(post.authorNickname[0].toUpperCase(),
                          style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w800)),
                      ),
                      const SizedBox(width: 10),
                      Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(post.authorNickname, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 14)),
                          Text(_formatTime(post.createdAt), style: Theme.of(context).textTheme.bodySmall),
                        ],
                      ),
                      const Spacer(),
                      GestureDetector(
                        onTap: _toggleLikePost,
                        child: Row(
                          children: [
                            Icon(post.likedByCurrentUser ? Icons.favorite : Icons.favorite_border,
                              color: post.likedByCurrentUser ? const Color(0xFFD06A6A) : const Color(0xFF8B958E), size: 20),
                            const SizedBox(width: 4),
                            Text('${post.likeCount}', style: TextStyle(color: post.likedByCurrentUser ? const Color(0xFFD06A6A) : const Color(0xFF8B958E))),
                          ],
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 16),
                  const Divider(),
                  const SizedBox(height: 16),
                  // 正文（HTML 渲染）
                  _HtmlContent(html: post.content),
                  const SizedBox(height: 24),
                  // 评论区
                  Text('评论 (${post.commentCount})', style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w800)),
                  const SizedBox(height: 12),
                  if (_comments.isEmpty)
                    const Padding(
                      padding: EdgeInsets.all(20),
                      child: Center(child: Text('暂无评论，来抢沙发吧', style: TextStyle(color: Color(0xFF8B958E)))),
                    )
                  else
                    ...(_comments.map((c) => _CommentTile(comment: c, onLike: () async {
                      final authState = ref.read(authNotifierProvider);
                      if (authState is! Authenticated) {
                        Navigator.of(context).push(MaterialPageRoute(builder: (_) => const LoginScreen()));
                        return;
                      }
                      await ref.read(communityServiceProvider).likeComment(c.id);
                      _load();
                    }))),
                ],
              ),
            ),
          ),
          // 底部评论输入
          Container(
            padding: const EdgeInsets.fromLTRB(16, 10, 16, 36),
            decoration: BoxDecoration(
              color: Colors.white,
              border: Border(top: BorderSide(color: const Color(0xFFE7EEE2))),
            ),
            child: Row(
              children: [
                Expanded(
                  child: TextField(
                    controller: _commentCtrl,
                    decoration: const InputDecoration(
                      hintText: '说点什么...',
                      border: InputBorder.none,
                      contentPadding: EdgeInsets.symmetric(horizontal: 12),
                    ),
                  ),
                ),
                IconButton(
                  onPressed: _submitComment,
                  icon: const Icon(Icons.send_rounded, color: Color(0xFF63B85E)),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  String _formatTime(DateTime t) {
    final diff = DateTime.now().difference(t);
    if (diff.inMinutes < 1) return '刚刚';
    if (diff.inMinutes < 60) return '${diff.inMinutes} 分钟前';
    if (diff.inHours < 24) return '${diff.inHours} 小时前';
    if (diff.inDays < 7) return '${diff.inDays} 天前';
    return '${t.month}/${t.day}';
  }
}

class _HtmlContent extends StatelessWidget {
  final String html;
  const _HtmlContent({required this.html});

  @override
  Widget build(BuildContext context) {
    // 简易 HTML 渲染 — MVP 阶段用 flutter_widget_from_html
    // 或以纯文本 + 图片分离方式展示
    final plain = html.replaceAll(RegExp(r'<[^>]*>'), '').trim();
    return SelectableText(plain, style: Theme.of(context).textTheme.bodyLarge?.copyWith(height: 1.8));
  }
}

class _CommentTile extends StatelessWidget {
  final CommentItem comment;
  final VoidCallback onLike;

  const _CommentTile({required this.comment, required this.onLike});

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 16),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: 32, height: 32,
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              color: const Color(0xFFEFF8EC),
            ),
            alignment: Alignment.center,
            child: Text(comment.authorNickname[0].toUpperCase(),
              style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 13, color: Color(0xFF63B85E))),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Text(comment.authorNickname, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13)),
                    const SizedBox(width: 8),
                    Text(_formatCommentTime(comment.createdAt), style: Theme.of(context).textTheme.bodySmall),
                  ],
                ),
                const SizedBox(height: 4),
                Text(comment.content, style: const TextStyle(fontSize: 14, height: 1.5)),
                const SizedBox(height: 4),
                GestureDetector(
                  onTap: onLike,
                  child: Row(
                    children: [
                      Icon(comment.likedByCurrentUser ? Icons.favorite : Icons.favorite_border,
                        size: 14, color: comment.likedByCurrentUser ? const Color(0xFFD06A6A) : const Color(0xFF8B958E)),
                      const SizedBox(width: 4),
                      Text('${comment.likeCount}', style: TextStyle(fontSize: 12,
                        color: comment.likedByCurrentUser ? const Color(0xFFD06A6A) : const Color(0xFF8B958E))),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  String _formatCommentTime(DateTime t) {
    final diff = DateTime.now().difference(t);
    if (diff.inMinutes < 1) return '刚刚';
    if (diff.inMinutes < 60) return '${diff.inMinutes}分钟前';
    if (diff.inHours < 24) return '${diff.inHours}小时前';
    return '${t.month}/${t.day}';
  }
}
```

- [ ] **Step 2: 提交**

```bash
git add app/lib/presentation/community/post_detail_screen.dart
git commit -m "feat: add PostDetailScreen with comments"
```

---

### Task 12: 创建 CreatePostScreen

**Files:**
- Create: `app/lib/presentation/community/create_post_screen.dart`

- [ ] **Step 1: 创建 create_post_screen.dart**

```dart
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/di/providers.dart';
import '../../domain/model/community_models.dart';

class CreatePostScreen extends ConsumerStatefulWidget {
  const CreatePostScreen({super.key});

  @override
  ConsumerState<CreatePostScreen> createState() => _CreatePostScreenState();
}

class _CreatePostScreenState extends ConsumerState<CreatePostScreen> {
  CommunityCategory? _selectedCategory;
  final _titleCtrl = TextEditingController();
  final _contentCtrl = TextEditingController();
  List<CommunityCategory> _categories = [];
  bool _submitting = false;

  @override
  void initState() {
    super.initState();
    _loadCategories();
  }

  Future<void> _loadCategories() async {
    final service = ref.read(communityServiceProvider);
    try {
      final cats = await service.getCategories();
      if (!mounted) return;
      setState(() { _categories = cats.where((c) => c.todayPostCount < c.postLimit || c.postLimit == 0).toList(); });
    } catch (_) {}
  }

  Future<void> _publish() async {
    if (_selectedCategory == null || _titleCtrl.text.trim().isEmpty || _contentCtrl.text.trim().isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('请填写完整信息')));
      return;
    }

    setState(() => _submitting = true);
    try {
      await ref.read(communityServiceProvider).createPost(
        _selectedCategory!.id,
        _titleCtrl.text.trim(),
        _contentCtrl.text.trim(),
      );
      if (!mounted) return;
      Navigator.of(context).pop(true);
    } catch (e) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('发布失败: $e')));
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  @override
  void dispose() {
    _titleCtrl.dispose();
    _contentCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFFF3F7F1),
      appBar: AppBar(
        backgroundColor: Colors.transparent,
        surfaceTintColor: Colors.transparent,
        title: const Text('发帖'),
        actions: [
          TextButton(
            onPressed: _submitting ? null : _publish,
            child: const Text('发布', style: TextStyle(fontWeight: FontWeight.w800, color: Color(0xFF63B85E))),
          ),
        ],
      ),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            // 话题选择
            Text('选择话题', style: Theme.of(context).textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700)),
            const SizedBox(height: 8),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: _categories.map((c) {
                final selected = _selectedCategory?.id == c.id;
                return GestureDetector(
                  onTap: () => setState(() => _selectedCategory = c),
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
                    decoration: BoxDecoration(
                      color: selected ? const Color(0xFF63B85E) : const Color(0xFFF5F7F4),
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(c.name, style: TextStyle(
                      color: selected ? Colors.white : const Color(0xFF4D5850),
                      fontWeight: FontWeight.w700, fontSize: 13,
                    )),
                  ),
                );
              }).toList(),
            ),
            const SizedBox(height: 20),
            // 标题
            TextField(
              controller: _titleCtrl,
              maxLength: 128,
              decoration: const InputDecoration(labelText: '标题', hintText: '输入帖子标题'),
            ),
            const SizedBox(height: 14),
            // 内容（MVP 阶段用纯文本，后续升级 flutter_quill）
            TextField(
              controller: _contentCtrl,
              maxLines: 12,
              decoration: const InputDecoration(
                labelText: '内容',
                hintText: '输入帖子内容...',
                alignLabelWithHint: true,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
```

- [ ] **Step 2: 在 CommunityPage 中新增发帖按钮**

在 `_CommunityPageState.build()` 的 slivers 最前面添加一个 FAB 或顶部发帖按钮行：

```dart
SliverToBoxAdapter(
  child: Padding(
    padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
    child: Row(
      children: [
        const Expanded(
          child: _DiscoverSearchPill(label: '搜索帖子...'),
        ),
        const SizedBox(width: 10),
        FilledButton.icon(
          onPressed: () => Navigator.of(context).push(
            MaterialPageRoute(builder: (_) => const CreatePostScreen()),
          ).then((_) => ref.read(communityControllerProvider.notifier).refresh()),
          icon: const Icon(Icons.edit_rounded, size: 18),
          label: const Text('发帖'),
        ),
      ],
    ),
  ),
),
```

- [ ] **Step 3: 提交**

```bash
git add app/lib/presentation/community/create_post_screen.dart app/lib/presentation/home/seibox_shell.dart
git commit -m "feat: add CreatePostScreen and wire to CommunityPage"
```

---

### Task 13: 集成验证

- [ ] **Step 1: 编译后端**

```bash
cd box-backend && mvn compile
```

Expected: BUILD SUCCESS

- [ ] **Step 2: flutter analyze**

```bash
cd app && flutter analyze
```

Expected: No issues found

- [ ] **Step 3: 手动验证清单**

1. 社区页加载真实话题和帖子
2. 切换话题过滤帖子
3. 切换排序（热门/最新/回复）
4. 点击帖子进入详情页
5. 发表评论
6. 点赞帖子/评论（toggle）
7. 发帖（选话题 + 标题 + 内容 + 发布）
8. 未登录时点赞/评论跳转登录页
9. 社区页下拉刷新 + 上滑加载更多

---

### 文件变更总览

| 操作 | 文件 |
|------|------|
| 新增 | `box-backend/.../db/migration/V5__add_community_tables.sql` |
| 新增 | `box-backend/.../community/entity/CommunityCategory.java` |
| 新增 | `box-backend/.../community/entity/CommunityPost.java` |
| 新增 | `box-backend/.../community/entity/CommunityComment.java` |
| 新增 | `box-backend/.../community/entity/CommunityLike.java` |
| 新增 | `box-backend/.../community/entity/CommunityImage.java` |
| 新增 | `box-backend/.../community/dto/CreatePostRequest.java` |
| 新增 | `box-backend/.../community/dto/CreateCommentRequest.java` |
| 新增 | `box-backend/.../community/dto/PostListResponse.java` |
| 新增 | `box-backend/.../community/dto/PostDetailResponse.java` |
| 新增 | `box-backend/.../community/dto/CommentResponse.java` |
| 新增 | `box-backend/.../community/dto/CategoryResponse.java` |
| 新增 | `box-backend/.../community/repository/CommunityCategoryRepository.java` |
| 新增 | `box-backend/.../community/repository/CommunityPostRepository.java` |
| 新增 | `box-backend/.../community/repository/CommunityCommentRepository.java` |
| 新增 | `box-backend/.../community/repository/CommunityLikeRepository.java` |
| 新增 | `box-backend/.../community/repository/CommunityImageRepository.java` |
| 新增 | `box-backend/.../community/CommunityService.java` |
| 新增 | `box-backend/.../community/HotScoreScheduler.java` |
| 新增 | `box-backend/.../community/CommunityController.java` |
| 新增 | `app/lib/domain/model/community_models.dart` |
| 新增 | `app/lib/core/network/community_service.dart` |
| 新增 | `app/lib/presentation/community/community_controller.dart` |
| 新增 | `app/lib/presentation/community/post_detail_screen.dart` |
| 新增 | `app/lib/presentation/community/create_post_screen.dart` |
| 修改 | `box-backend/.../common/SecurityConfig.java` |
| 修改 | `box-backend/.../common/CurrentUser.java` |
| 修改 | `app/lib/core/di/providers.dart` |
| 修改 | `app/lib/presentation/home/seibox_shell.dart` |
| 修改 | `app/pubspec.yaml`（新增 flutter_quill） |
