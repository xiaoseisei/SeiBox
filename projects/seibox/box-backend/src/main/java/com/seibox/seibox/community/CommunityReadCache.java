package com.seibox.seibox.community;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seibox.seibox.community.dto.CategoryResponse;
import com.seibox.seibox.community.dto.CommentPageResponse;
import com.seibox.seibox.community.dto.PostDetailResponse;
import com.seibox.seibox.community.dto.PostPageResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

@Component
public class CommunityReadCache {

    private static final Logger log = LoggerFactory.getLogger(CommunityReadCache.class);
    private static final String NULL_SENTINEL = "__NULL__";

    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final ObjectMapper objectMapper;
    private final CommunityCacheProperties properties;
    private final AtomicBoolean redisDegradedLogged = new AtomicBoolean(false);

    public CommunityReadCache(
            ObjectProvider<StringRedisTemplate> redisProvider,
            ObjectMapper objectMapper,
            CommunityCacheProperties properties
    ) {
        this.redisProvider = redisProvider;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public List<CategoryResponse> getCategories(Supplier<List<CategoryResponse>> loader) {
        String key = properties.getKeyPrefix() + "categories";
        return readThroughList(
                key,
                properties.getCategoriesTtl(),
                new TypeReference<List<CategoryResponse>>() { },
                loader
        );
    }

    public PostPageResponse getPosts(
            String categorySlug,
            String sort,
            int page,
            int size,
            Supplier<PostPageResponse> loader
    ) {
        String key = properties.getKeyPrefix()
                + "posts:lv=" + currentVersion("posts:list:version")
                + ":category=" + normalize(categorySlug)
                + ":sort=" + normalize(sort)
                + ":page=" + page
                + ":size=" + size;
        return readThrough(key, properties.getPostsTtl(), PostPageResponse.class, loader);
    }

    public PostDetailResponse getPostDetail(int postId, Supplier<PostDetailResponse> loader) {
        String missingKey = missingPostKey(postId);
        if (isMissing(missingKey)) {
            return null;
        }

        String key = properties.getKeyPrefix()
                + "post:id=" + postId
                + ":dv=" + currentVersion(detailVersionKey(postId));
        try {
            PostDetailResponse cached = readCached(key, PostDetailResponse.class);
            if (cached != null) {
                return cached;
            }

            PostDetailResponse loaded = loader.get();
            writeValue(key, loaded, properties.getPostDetailTtl());
            return loaded;
        } catch (RuntimeException error) {
            if (CommunityService.isPostNotFound(error)) {
                markMissing(missingKey);
                return null;
            }
            throw error;
        }
    }

    public CommentPageResponse getComments(int postId, int page, int size, Supplier<CommentPageResponse> loader) {
        String missingKey = missingPostKey(postId);
        if (isMissing(missingKey)) {
            return null;
        }

        String key = properties.getKeyPrefix()
                + "comments:post=" + postId
                + ":cv=" + currentVersion(commentVersionKey(postId))
                + ":page=" + page
                + ":size=" + size;
        try {
            CommentPageResponse cached = readCached(key, CommentPageResponse.class);
            if (cached != null) {
                return cached;
            }

            CommentPageResponse loaded = loader.get();
            writeValue(key, loaded, properties.getCommentsTtl());
            return loaded;
        } catch (RuntimeException error) {
            if (CommunityService.isPostNotFound(error)) {
                markMissing(missingKey);
                return null;
            }
            throw error;
        }
    }

    public PostDetailResponse incrementCachedViewCount(int postId, PostDetailResponse detail) {
        String key = properties.getKeyPrefix()
                + "post:id=" + postId
                + ":dv=" + currentVersion(detailVersionKey(postId));
        PostDetailResponse updated = new PostDetailResponse(
                detail.id(),
                detail.title(),
                detail.content(),
                detail.categoryId(),
                detail.categoryName(),
                detail.categoryColor(),
                detail.authorId(),
                detail.authorNickname(),
                detail.viewCount() + 1,
                detail.likeCount(),
                detail.commentCount(),
                detail.isPinned(),
                detail.isEssence(),
                detail.likedByCurrentUser(),
                detail.createdAt(),
                detail.updatedAt()
        );
        writeValue(key, updated, properties.getPostDetailTtl());
        return updated;
    }

    public void invalidatePostLists() {
        bumpVersion("posts:list:version");
    }

    public void invalidatePostDetail(int postId) {
        bumpVersion(detailVersionKey(postId));
    }

    public void invalidateComments(int postId) {
        bumpVersion(commentVersionKey(postId));
    }

    public void markPostMissing(int postId) {
        markMissing(missingPostKey(postId));
    }

    private List<CategoryResponse> readThroughList(
            String key,
            Duration ttl,
            TypeReference<List<CategoryResponse>> typeReference,
            Supplier<List<CategoryResponse>> loader
    ) {
        if (!isCacheEnabled()) {
            return loader.get();
        }

        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return loader.get();
        }

        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null && !cached.isBlank()) {
                return objectMapper.readValue(cached, typeReference);
            }

            List<CategoryResponse> loaded = loader.get();
            redis.opsForValue().set(key, objectMapper.writeValueAsString(loaded), ttl);
            return loaded;
        } catch (RedisConnectionFailureException | JsonProcessingException error) {
            logCacheDegraded("category cache", key, error);
            return loader.get();
        }
    }

    private <T> T readThrough(String key, Duration ttl, Class<T> type, Supplier<T> loader) {
        T cached = readCached(key, type);
        if (cached != null) {
            return cached;
        }

        T loaded = loader.get();
        writeValue(key, loaded, ttl);
        return loaded;
    }

    private <T> T readCached(String key, Class<T> type) {
        if (!isCacheEnabled()) {
            return null;
        }

        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return null;
        }

        try {
            String cached = redis.opsForValue().get(key);
            if (cached == null || cached.isBlank() || NULL_SENTINEL.equals(cached)) {
                return null;
            }
            return objectMapper.readValue(cached, type);
        } catch (RedisConnectionFailureException | JsonProcessingException error) {
            logCacheDegraded("cache read", key, error);
            return null;
        }
    }

    private void writeValue(String key, Object value, Duration ttl) {
        if (!isCacheEnabled()) {
            return;
        }

        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return;
        }

        try {
            redis.opsForValue().set(key, objectMapper.writeValueAsString(value), ttl);
        } catch (RedisConnectionFailureException | JsonProcessingException error) {
            logCacheDegraded("cache write", key, error);
        }
    }

    private boolean isMissing(String key) {
        if (!isCacheEnabled()) {
            return false;
        }

        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return false;
        }

        try {
            String cached = redis.opsForValue().get(key);
            return NULL_SENTINEL.equals(cached);
        } catch (RedisConnectionFailureException error) {
            logCacheDegraded("null cache read", key, error);
            return false;
        }
    }

    private void markMissing(String key) {
        if (!isCacheEnabled()) {
            return;
        }

        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return;
        }

        try {
            redis.opsForValue().set(key, NULL_SENTINEL, properties.getNullTtl());
        } catch (RedisConnectionFailureException error) {
            logCacheDegraded("null cache write", key, error);
        }
    }

    private long currentVersion(String versionKey) {
        if (!isCacheEnabled()) {
            return 0L;
        }

        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return 0L;
        }

        try {
            String key = properties.getKeyPrefix() + versionKey;
            String cached = redis.opsForValue().get(key);
            return cached == null ? 0L : Long.parseLong(cached);
        } catch (RedisConnectionFailureException | NumberFormatException error) {
            logCacheDegraded("version read", versionKey, error);
            return 0L;
        }
    }

    private void bumpVersion(String versionKey) {
        if (!isCacheEnabled()) {
            return;
        }

        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return;
        }

        try {
            redis.opsForValue().increment(properties.getKeyPrefix() + versionKey);
        } catch (RedisConnectionFailureException error) {
            logCacheDegraded("version bump", versionKey, error);
        }
    }

    private boolean isCacheEnabled() {
        return properties.isEnabled();
    }

    private String detailVersionKey(int postId) {
        return "post:" + postId + ":detail:version";
    }

    private String commentVersionKey(int postId) {
        return "post:" + postId + ":comments:version";
    }

    private String missingPostKey(int postId) {
        return properties.getKeyPrefix() + "post:" + postId + ":missing";
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return "_";
        }
        return value.trim().replace(":", "_");
    }

    private void logCacheDegraded(String action, String key, Exception error) {
        if (redisDegradedLogged.compareAndSet(false, true)) {
            log.warn("Community Redis cache unavailable, falling back to database. action={}, key={}, message={}",
                    action, key, error.getMessage());
            return;
        }
        log.debug("Community Redis cache fallback. action={}, key={}, message={}", action, key, error.getMessage());
    }
}
