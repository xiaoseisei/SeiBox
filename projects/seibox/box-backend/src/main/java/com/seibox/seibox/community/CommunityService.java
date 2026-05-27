package com.seibox.seibox.community;

import com.seibox.seibox.auth.JwtAuthenticationFilter;
import com.seibox.seibox.common.CurrentUser;
import com.seibox.seibox.community.dto.CategoryResponse;
import com.seibox.seibox.community.dto.CommentPageResponse;
import com.seibox.seibox.community.dto.CommentResponse;
import com.seibox.seibox.community.dto.CreateCommentRequest;
import com.seibox.seibox.community.dto.CreatePostRequest;
import com.seibox.seibox.community.dto.PostDetailResponse;
import com.seibox.seibox.community.dto.PostListResponse;
import com.seibox.seibox.community.dto.PostPageResponse;
import com.seibox.seibox.store.PackageValidationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class CommunityService {

    private final JdbcTemplate jdbc;
    private final CommunityReadCache cache;

    public CommunityService(JdbcTemplate jdbc, CommunityReadCache cache) {
        this.jdbc = jdbc;
        this.cache = cache;
    }

    public List<CategoryResponse> listCategories() {
        List<CategoryResponse> baseCategories = cache.getCategories(this::loadCategoryBaseRows);
        Long currentUserId = CurrentUser.getUserIdOrNull();
        if (currentUserId == null || baseCategories.isEmpty()) {
            return baseCategories;
        }

        Map<Long, Integer> todayCountMap = loadTodayCountMap(currentUserId);
        List<CategoryResponse> merged = new ArrayList<>(baseCategories.size());
        for (CategoryResponse item : baseCategories) {
            merged.add(new CategoryResponse(
                    item.id(),
                    item.name(),
                    item.slug(),
                    item.color(),
                    item.sortOrder(),
                    item.requiredRole(),
                    item.postLimit(),
                    todayCountMap.getOrDefault((long) item.id(), 0)
            ));
        }
        return merged;
    }

    public PostPageResponse listPosts(String categorySlug, String sort, int page, int size) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 50);
        String normalizedSort = normalizeSort(sort);
        Long currentUserId = CurrentUser.getUserIdOrNull();

        PostPageResponse publicPage = cache.getPosts(
                categorySlug,
                normalizedSort,
                normalizedPage,
                normalizedSize,
                () -> loadPostPage(categorySlug, normalizedSort, normalizedPage, normalizedSize, null)
        );

        if (currentUserId == null || publicPage.items().isEmpty()) {
            return publicPage;
        }

        Set<Long> likedPostIds = loadLikedTargetIds(
                currentUserId,
                "post",
                publicPage.items().stream().map(PostListResponse::id).toList()
        );

        List<PostListResponse> mergedItems = new ArrayList<>(publicPage.items().size());
        for (PostListResponse item : publicPage.items()) {
            mergedItems.add(new PostListResponse(
                    item.id(),
                    item.title(),
                    item.contentPreview(),
                    item.categoryId(),
                    item.categoryName(),
                    item.categoryColor(),
                    item.authorId(),
                    item.authorNickname(),
                    item.viewCount(),
                    item.likeCount(),
                    item.commentCount(),
                    item.isPinned(),
                    item.isEssence(),
                    likedPostIds.contains((long) item.id()),
                    item.hotScore(),
                    item.createdAt(),
                    item.lastCommentAt()
            ));
        }

        return new PostPageResponse(mergedItems, publicPage.page(), publicPage.size(), publicPage.hasMore());
    }

    @Transactional
    public PostDetailResponse getPostDetail(int postId) {
        PostDetailResponse publicDetail = cache.getPostDetail(postId, () -> loadPostDetail(postId, null));
        if (publicDetail == null) {
            throw new PackageValidationException("POST_NOT_FOUND", "Post not found.");
        }

        jdbc.update("UPDATE community_post SET view_count = view_count + 1 WHERE id = ?", postId);
        PostDetailResponse incremented = cache.incrementCachedViewCount(postId, publicDetail);

        Long currentUserId = CurrentUser.getUserIdOrNull();
        boolean likedByCurrentUser = currentUserId != null && isTargetLiked(currentUserId, "post", postId);
        return new PostDetailResponse(
                incremented.id(),
                incremented.title(),
                incremented.content(),
                incremented.categoryId(),
                incremented.categoryName(),
                incremented.categoryColor(),
                incremented.authorId(),
                incremented.authorNickname(),
                incremented.viewCount(),
                incremented.likeCount(),
                incremented.commentCount(),
                incremented.isPinned(),
                incremented.isEssence(),
                likedByCurrentUser,
                incremented.createdAt(),
                incremented.updatedAt()
        );
    }

    public CommentPageResponse listComments(int postId, int page, int size) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        Long currentUserId = CurrentUser.getUserIdOrNull();

        CommentPageResponse publicPage = cache.getComments(
                postId,
                normalizedPage,
                normalizedSize,
                () -> loadCommentPage(postId, normalizedPage, normalizedSize, null)
        );
        if (publicPage == null) {
            throw new PackageValidationException("POST_NOT_FOUND", "Post not found.");
        }

        if (currentUserId == null || publicPage.items().isEmpty()) {
            return publicPage;
        }

        Set<Long> likedCommentIds = loadLikedTargetIds(
                currentUserId,
                "comment",
                publicPage.items().stream().map(CommentResponse::id).toList()
        );

        List<CommentResponse> mergedItems = new ArrayList<>(publicPage.items().size());
        for (CommentResponse item : publicPage.items()) {
            mergedItems.add(new CommentResponse(
                    item.id(),
                    item.postId(),
                    item.authorId(),
                    item.authorNickname(),
                    item.content(),
                    item.likeCount(),
                    likedCommentIds.contains((long) item.id()),
                    item.createdAt()
            ));
        }
        return new CommentPageResponse(mergedItems, publicPage.page(), publicPage.size(), publicPage.hasMore());
    }

    @Transactional
    public void createPost(CreatePostRequest request) {
        long userId = requireAuthenticatedUser();
        String title = normalize(request.title());
        String content = normalizeContent(request.content());

        if (title.isBlank() || content.isBlank()) {
            throw new PackageValidationException("COMMUNITY_INVALID_INPUT", "Title and content are required.");
        }

        var category = fetchCategoryById(request.categoryId());
        enforceCategoryPermission(category);
        enforcePostLimit(category.get("id"), userId, asInt(category.get("post_limit")));

        jdbc.update(
                """
                INSERT INTO community_post
                    (category_id, author_id, title, content, view_count, like_count,
                     comment_count, is_pinned, is_essence, hot_score, created_at, updated_at, last_comment_at)
                VALUES (?, ?, ?, ?, 0, 0, 0, false, false, 0, now(), now(), NULL)
                """,
                request.categoryId(),
                userId,
                title,
                content
        );

        cache.invalidatePostLists();
    }

    @Transactional
    public void deletePost(int postId) {
        long userId = requireAuthenticatedUser();
        String role = currentRole();
        var post = fetchPostRow(postId, null);
        long authorId = asLong(post.get("author_id"));
        if (authorId != userId && !"admin".equalsIgnoreCase(role)) {
            throw new PackageValidationException("COMMUNITY_FORBIDDEN", "You do not have permission to delete this post.");
        }

        jdbc.update(
                """
                DELETE FROM community_like
                WHERE (target_type = 'post' AND target_id = ?)
                   OR (target_type = 'comment' AND target_id IN (
                        SELECT id FROM community_comment WHERE post_id = ?
                   ))
                """,
                postId,
                postId
        );
        jdbc.update("DELETE FROM community_post WHERE id = ?", postId);

        cache.invalidatePostLists();
        cache.invalidatePostDetail(postId);
        cache.invalidateComments(postId);
        cache.markPostMissing(postId);
    }

    @Transactional
    public void toggleLikePost(int postId) {
        long userId = requireAuthenticatedUser();
        ensurePostExists(postId);
        toggleLike(userId, "post", postId);
        cache.invalidatePostLists();
        cache.invalidatePostDetail(postId);
    }

    @Transactional
    public void createComment(int postId, CreateCommentRequest request) {
        long userId = requireAuthenticatedUser();
        String content = normalizeContent(request.content());
        if (content.isBlank()) {
            throw new PackageValidationException("COMMUNITY_INVALID_INPUT", "Comment content is required.");
        }

        ensurePostExists(postId);
        jdbc.update(
                "INSERT INTO community_comment (post_id, author_id, content, like_count, created_at) VALUES (?, ?, ?, 0, now())",
                postId,
                userId,
                content
        );
        jdbc.update(
                """
                UPDATE community_post
                SET comment_count = comment_count + 1,
                    last_comment_at = now(),
                    updated_at = now()
                WHERE id = ?
                """,
                postId
        );

        cache.invalidatePostLists();
        cache.invalidatePostDetail(postId);
        cache.invalidateComments(postId);
    }

    @Transactional
    public void deleteComment(int commentId) {
        long userId = requireAuthenticatedUser();
        String role = currentRole();

        var comment = fetchCommentRow(commentId);
        long authorId = asLong(comment.get("author_id"));
        int postId = asInt(comment.get("post_id"));
        if (authorId != userId && !"admin".equalsIgnoreCase(role)) {
            throw new PackageValidationException("COMMUNITY_FORBIDDEN", "You do not have permission to delete this comment.");
        }

        jdbc.update("DELETE FROM community_like WHERE target_type = 'comment' AND target_id = ?", commentId);
        jdbc.update("DELETE FROM community_comment WHERE id = ?", commentId);
        jdbc.update(
                """
                UPDATE community_post
                SET comment_count = GREATEST(comment_count - 1, 0),
                    updated_at = now()
                WHERE id = ?
                """,
                postId
        );

        cache.invalidatePostLists();
        cache.invalidatePostDetail(postId);
        cache.invalidateComments(postId);
    }

    @Transactional
    public void toggleLikeComment(int commentId) {
        long userId = requireAuthenticatedUser();
        var comment = fetchCommentRow(commentId);
        toggleLike(userId, "comment", commentId);
        cache.invalidateComments(asInt(comment.get("post_id")));
    }

    public void refreshHotScores() {
        jdbc.update(
                """
                UPDATE community_post
                SET hot_score = CASE
                    WHEN created_at < now() - interval '7 days' THEN 0
                    ELSE (
                        (like_count * 2 + comment_count * 3 + view_count * 0.5)
                        / power(EXTRACT(EPOCH FROM (now() - created_at)) / 3600.0 + 2, 1.5)
                    )
                END
                """
        );
        cache.invalidatePostLists();
    }

    static boolean isPostNotFound(RuntimeException error) {
        return error instanceof PackageValidationException validationException
                && "POST_NOT_FOUND".equalsIgnoreCase(validationException.getCode());
    }

    private List<CategoryResponse> loadCategoryBaseRows() {
        var rows = jdbc.queryForList(
                "SELECT id, name, slug, color, sort_order, required_role, post_limit FROM community_category ORDER BY sort_order, id"
        );

        List<CategoryResponse> result = new ArrayList<>(rows.size());
        for (var row : rows) {
            Long id = asNullableLong(row.get("id"));
            if (id == null) {
                continue;
            }
            result.add(new CategoryResponse(
                    id.intValue(),
                    stringValue(row.get("name")),
                    stringValue(row.get("slug")),
                    stringValue(row.get("color")),
                    asInt(row.get("sort_order")),
                    stringOrNull(row.get("required_role")),
                    asInt(row.get("post_limit")),
                    0
            ));
        }
        return result;
    }

    private Map<Long, Integer> loadTodayCountMap(long currentUserId) {
        Map<Long, Integer> todayCountMap = new HashMap<>();
        var rows = jdbc.queryForList(
                """
                SELECT category_id, COUNT(*) AS today_post_count
                FROM community_post
                WHERE author_id = ? AND created_at >= date_trunc('day', now())
                GROUP BY category_id
                """,
                currentUserId
        );
        for (var row : rows) {
            Long categoryId = asNullableLong(row.get("category_id"));
            if (categoryId != null) {
                todayCountMap.put(categoryId, asInt(row.get("today_post_count")));
            }
        }
        return todayCountMap;
    }

    private PostPageResponse loadPostPage(
            String categorySlug,
            String sort,
            int page,
            int size,
            Long currentUserId
    ) {
        int offset = (page - 1) * size;
        String orderBy = switch (sort) {
            case "new" -> "p.is_pinned DESC, p.created_at DESC";
            case "reply" -> "p.is_pinned DESC, COALESCE(p.last_comment_at, p.created_at) DESC";
            default -> "p.is_pinned DESC, p.hot_score DESC, p.created_at DESC";
        };

        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                """
                SELECT
                    p.id, p.title, p.content, p.category_id,
                    c.name AS category_name, c.color AS category_color,
                    p.author_id, u.nickname AS author_nickname,
                    p.view_count, p.like_count, p.comment_count,
                    p.is_pinned, p.is_essence, p.hot_score,
                    p.created_at, p.last_comment_at,
                    EXISTS (
                        SELECT 1 FROM community_like l
                        WHERE l.user_id = ? AND l.target_type = 'post' AND l.target_id = p.id
                    ) AS liked_by_current_user
                FROM community_post p
                JOIN community_category c ON c.id = p.category_id
                JOIN mini_user u ON u.id = p.author_id
                WHERE 1 = 1
                """
        );
        params.add(currentUserId == null ? -1L : currentUserId);

        if (categorySlug != null && !categorySlug.isBlank()) {
            sql.append(" AND c.slug = ? ");
            params.add(categorySlug.trim());
        }

        sql.append(" ORDER BY ").append(orderBy).append(" LIMIT ? OFFSET ? ");
        params.add(size + 1);
        params.add(offset);

        var rows = jdbc.queryForList(sql.toString(), params.toArray());
        boolean hasMore = rows.size() > size;
        if (hasMore) {
            rows = rows.subList(0, size);
        }

        List<PostListResponse> items = new ArrayList<>(rows.size());
        for (var row : rows) {
            items.add(mapPostList(row));
        }
        return new PostPageResponse(items, page, size, hasMore);
    }

    private PostDetailResponse loadPostDetail(int postId, Long currentUserId) {
        return mapPostDetail(fetchPostRow(postId, currentUserId));
    }

    private CommentPageResponse loadCommentPage(int postId, int page, int size, Long currentUserId) {
        ensurePostExists(postId);
        int offset = (page - 1) * size;

        var rows = jdbc.queryForList(
                """
                SELECT
                    c.id, c.post_id, c.author_id,
                    u.nickname AS author_nickname,
                    c.content, c.like_count, c.created_at,
                    EXISTS (
                        SELECT 1 FROM community_like l
                        WHERE l.user_id = ? AND l.target_type = 'comment' AND l.target_id = c.id
                    ) AS liked_by_current_user
                FROM community_comment c
                JOIN mini_user u ON u.id = c.author_id
                WHERE c.post_id = ?
                ORDER BY c.created_at ASC
                LIMIT ? OFFSET ?
                """,
                currentUserId == null ? -1L : currentUserId,
                postId,
                size + 1,
                offset
        );

        boolean hasMore = rows.size() > size;
        if (hasMore) {
            rows = rows.subList(0, size);
        }

        List<CommentResponse> items = new ArrayList<>(rows.size());
        for (var row : rows) {
            items.add(mapComment(row));
        }
        return new CommentPageResponse(items, page, size, hasMore);
    }

    private Set<Long> loadLikedTargetIds(long userId, String targetType, List<Integer> targetIds) {
        if (targetIds.isEmpty()) {
            return Set.of();
        }

        StringBuilder sql = new StringBuilder(
                "SELECT target_id FROM community_like WHERE user_id = ? AND target_type = ? AND target_id IN ("
        );
        List<Object> args = new ArrayList<>();
        args.add(userId);
        args.add(targetType);
        for (int i = 0; i < targetIds.size(); i++) {
            if (i > 0) {
                sql.append(", ");
            }
            sql.append("?");
            args.add(targetIds.get(i));
        }
        sql.append(")");

        var rows = jdbc.queryForList(sql.toString(), args.toArray());
        Set<Long> result = new HashSet<>(rows.size());
        for (var row : rows) {
            Long targetId = asNullableLong(row.get("target_id"));
            if (targetId != null) {
                result.add(targetId);
            }
        }
        return result;
    }

    private boolean isTargetLiked(long userId, String targetType, long targetId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM community_like WHERE user_id = ? AND target_type = ? AND target_id = ?",
                Integer.class,
                userId,
                targetType,
                targetId
        );
        return count != null && count > 0;
    }

    private Map<String, Object> fetchCategoryById(int categoryId) {
        var rows = jdbc.queryForList(
                "SELECT id, name, slug, color, sort_order, required_role, post_limit FROM community_category WHERE id = ?",
                categoryId
        );
        if (rows.isEmpty()) {
            throw new PackageValidationException("COMMUNITY_CATEGORY_NOT_FOUND", "Category not found.");
        }
        return rows.get(0);
    }

    private void enforceCategoryPermission(Map<String, Object> category) {
        String requiredRole = stringOrNull(category.get("required_role"));
        if (requiredRole == null || requiredRole.isBlank()) {
            return;
        }
        String currentRole = currentRole();
        if (!requiredRole.equalsIgnoreCase(currentRole)) {
            throw new PackageValidationException("COMMUNITY_FORBIDDEN", "Your role does not match this category.");
        }
    }

    private void enforcePostLimit(Object categoryIdObj, long userId, int postLimit) {
        if (postLimit <= 0) {
            return;
        }
        Long categoryId = asNullableLong(categoryIdObj);
        if (categoryId == null) {
            return;
        }

        Integer todayCount = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM community_post
                WHERE category_id = ? AND author_id = ? AND created_at >= date_trunc('day', now())
                """,
                Integer.class,
                categoryId,
                userId
        );
        if (todayCount != null && todayCount >= postLimit) {
            throw new PackageValidationException("COMMUNITY_POST_LIMIT", "Post limit reached for today.");
        }
    }

    private Map<String, Object> fetchPostRow(int postId, Long currentUserId) {
        var rows = jdbc.queryForList(
                """
                SELECT
                    p.id, p.title, p.content, p.category_id,
                    c.name AS category_name, c.color AS category_color,
                    p.author_id, u.nickname AS author_nickname,
                    p.view_count, p.like_count, p.comment_count,
                    p.is_pinned, p.is_essence, p.hot_score,
                    p.created_at, p.updated_at, p.last_comment_at,
                    EXISTS (
                        SELECT 1 FROM community_like l
                        WHERE l.user_id = ? AND l.target_type = 'post' AND l.target_id = p.id
                    ) AS liked_by_current_user
                FROM community_post p
                JOIN community_category c ON c.id = p.category_id
                JOIN mini_user u ON u.id = p.author_id
                WHERE p.id = ?
                """,
                currentUserId == null ? -1L : currentUserId,
                postId
        );
        if (rows.isEmpty()) {
            throw new PackageValidationException("POST_NOT_FOUND", "Post not found.");
        }
        return rows.get(0);
    }

    private Map<String, Object> fetchCommentRow(int commentId) {
        var rows = jdbc.queryForList(
                "SELECT id, post_id, author_id FROM community_comment WHERE id = ?",
                commentId
        );
        if (rows.isEmpty()) {
            throw new PackageValidationException("COMMENT_NOT_FOUND", "Comment not found.");
        }
        return rows.get(0);
    }

    private void ensurePostExists(int postId) {
        Long count = jdbc.queryForObject("SELECT COUNT(1) FROM community_post WHERE id = ?", Long.class, postId);
        if (count == null || count == 0L) {
            throw new PackageValidationException("POST_NOT_FOUND", "Post not found.");
        }
    }

    private void toggleLike(long userId, String targetType, long targetId) {
        var rows = jdbc.queryForList(
                "SELECT id FROM community_like WHERE user_id = ? AND target_type = ? AND target_id = ?",
                userId,
                targetType,
                targetId
        );

        boolean liked = !rows.isEmpty();
        if (liked) {
            jdbc.update(
                "DELETE FROM community_like WHERE user_id = ? AND target_type = ? AND target_id = ?",
                userId,
                targetType,
                targetId
            );
            if ("post".equals(targetType)) {
                jdbc.update(
                        "UPDATE community_post SET like_count = GREATEST(like_count - 1, 0), updated_at = now() WHERE id = ?",
                        targetId
                );
            } else {
                jdbc.update(
                        "UPDATE community_comment SET like_count = GREATEST(like_count - 1, 0) WHERE id = ?",
                        targetId
                );
            }
            return;
        }

        jdbc.update(
                "INSERT INTO community_like (user_id, target_type, target_id, created_at) VALUES (?, ?, ?, now())",
                userId,
                targetType,
                targetId
        );
        if ("post".equals(targetType)) {
            jdbc.update(
                    "UPDATE community_post SET like_count = like_count + 1, updated_at = now() WHERE id = ?",
                    targetId
            );
        } else {
            jdbc.update(
                    "UPDATE community_comment SET like_count = like_count + 1 WHERE id = ?",
                    targetId
            );
        }
    }

    private PostListResponse mapPostList(Map<String, Object> row) {
        String content = normalizeContent(stringValue(row.get("content")));
        return new PostListResponse(
                asInt(row.get("id")),
                stringValue(row.get("title")),
                previewContent(content),
                asInt(row.get("category_id")),
                stringValue(row.get("category_name")),
                stringValue(row.get("category_color")),
                asLong(row.get("author_id")),
                stringValue(row.get("author_nickname")),
                asInt(row.get("view_count")),
                asInt(row.get("like_count")),
                asInt(row.get("comment_count")),
                asBoolean(row.get("is_pinned")),
                asBoolean(row.get("is_essence")),
                asBoolean(row.get("liked_by_current_user")),
                asDouble(row.get("hot_score")),
                toInstant(row.get("created_at")),
                toInstant(row.get("last_comment_at"))
        );
    }

    private PostDetailResponse mapPostDetail(Map<String, Object> row) {
        return new PostDetailResponse(
                asInt(row.get("id")),
                stringValue(row.get("title")),
                stringValue(row.get("content")),
                asInt(row.get("category_id")),
                stringValue(row.get("category_name")),
                stringValue(row.get("category_color")),
                asLong(row.get("author_id")),
                stringValue(row.get("author_nickname")),
                asInt(row.get("view_count")),
                asInt(row.get("like_count")),
                asInt(row.get("comment_count")),
                asBoolean(row.get("is_pinned")),
                asBoolean(row.get("is_essence")),
                asBoolean(row.get("liked_by_current_user")),
                toInstant(row.get("created_at")),
                toInstant(row.get("updated_at"))
        );
    }

    private CommentResponse mapComment(Map<String, Object> row) {
        return new CommentResponse(
                asInt(row.get("id")),
                asInt(row.get("post_id")),
                asLong(row.get("author_id")),
                stringValue(row.get("author_nickname")),
                stringValue(row.get("content")),
                asInt(row.get("like_count")),
                asBoolean(row.get("liked_by_current_user")),
                toInstant(row.get("created_at"))
        );
    }

    private long requireAuthenticatedUser() {
        Long userId = CurrentUser.getUserIdOrNull();
        if (userId == null) {
            throw new IllegalStateException("Authentication required.");
        }
        return userId;
    }

    private String currentRole() {
        JwtAuthenticationFilter.TokenUser tokenUser = CurrentUser.getUserOrNull();
        return tokenUser != null ? tokenUser.role() : "guest";
    }

    private String normalizeSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return "hot";
        }
        String normalized = sort.trim().toLowerCase();
        if ("new".equals(normalized) || "reply".equals(normalized)) {
            return normalized;
        }
        return "hot";
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private static String normalizeContent(String value) {
        return value == null ? "" : value.trim();
    }

    private static String previewContent(String content) {
        if (content == null || content.isBlank()) {
            return "";
        }
        String stripped = content.replaceAll("<[^>]+>", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (stripped.length() <= 120) {
            return stripped;
        }
        return stripped.substring(0, 120) + "...";
    }

    private static String stringValue(Object value) {
        return value == null ? "" : value.toString();
    }

    private static String stringOrNull(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    private static int asInt(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            return Integer.parseInt(text);
        }
        return 0;
    }

    private static long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            return Long.parseLong(text);
        }
        return 0L;
    }

    private static Long asNullableLong(Object value) {
        if (value == null) {
            return null;
        }
        return asLong(value);
    }

    private static double asDouble(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            return Double.parseDouble(text);
        }
        return 0.0;
    }

    private static boolean asBoolean(Object value) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        if (value instanceof String text) {
            return Boolean.parseBoolean(text);
        }
        return false;
    }

    private static Instant toInstant(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        return null;
    }
}
