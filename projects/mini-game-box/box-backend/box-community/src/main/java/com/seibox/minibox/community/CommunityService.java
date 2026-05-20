package com.seibox.minibox.community;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CommunityService {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public CommunityService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = new NamedParameterJdbcTemplate(jdbcTemplate);
    }

    public CommunityFeedResponse feed() {
        List<CommunityPostSummary> posts = jdbcTemplate.query(
            """
                select
                    p.id,
                    u.nickname as author_name,
                    u.avatar_url,
                    p.content,
                    p.cover_url,
                    p.game_id,
                    coalesce(g.name, '') as game_name,
                    p.like_count,
                    p.created_at
                from mini_community_post p
                join mini_user u on u.id = p.user_id
                left join mini_game g on g.id = p.game_id
                order by p.created_at desc, p.id desc
                """,
            (rs, rowNum) -> toSummary(rs.getLong("id"))
        );
        return new CommunityFeedResponse(posts);
    }

    public CommunityPostDetail detail(Long postId) {
        getPostRow(postId);
        return loadDetail(postId);
    }

    @Transactional
    public CommunityPostDetail addComment(Long userId, Long postId, CreateCommentRequest request) {
        PostRow post = getPostRow(postId);

        jdbcTemplate.update(
            """
                insert into mini_community_comment (post_id, user_id, content, created_at)
                values (:postId, :userId, :content, now())
                """,
            new MapSqlParameterSource()
                .addValue("postId", postId)
                .addValue("userId", userId)
                .addValue("content", request.content())
        );

        Integer commentCount = jdbcTemplate.queryForObject(
            "select count(*) from mini_community_comment where post_id = :postId",
            new MapSqlParameterSource("postId", postId),
            Integer.class
        );
        return loadDetail(postId, commentCount == null ? post.commentCount + 1 : commentCount);
    }

    private CommunityPostSummary toSummary(Long postId) {
        PostRow post = getPostRow(postId);
        return new CommunityPostSummary(
            post.id,
            post.authorName,
            post.avatarUrl,
            post.content,
            post.imageUrls,
            post.tags,
            post.gameId,
            post.gameName,
            post.likeCount,
            post.commentCount,
            post.createdAt
        );
    }

    private CommunityPostDetail loadDetail(Long postId) {
        return loadDetail(postId, null);
    }

    private CommunityPostDetail loadDetail(Long postId, Integer overrideCommentCount) {
        PostRow post = getPostRow(postId);
        List<CommunityComment> comments = jdbcTemplate.query(
            """
                select c.id, u.nickname as author_name, c.content, c.created_at
                from mini_community_comment c
                join mini_user u on u.id = c.user_id
                where c.post_id = :postId
                order by c.created_at asc, c.id asc
                """,
            new MapSqlParameterSource("postId", postId),
            (rs, rowNum) -> new CommunityComment(
                rs.getLong("id"),
                rs.getString("author_name"),
                rs.getString("content"),
                TIME_FORMATTER.format(rs.getObject("created_at", OffsetDateTime.class))
            )
        );
        return new CommunityPostDetail(
            post.id,
            post.authorName,
            post.avatarUrl,
            post.content,
            post.imageUrls,
            post.tags,
            post.gameId,
            post.gameName,
            post.likeCount,
            overrideCommentCount != null ? overrideCommentCount : comments.size(),
            post.createdAt,
            comments
        );
    }

    private PostRow getPostRow(Long postId) {
        List<PostRow> rows = jdbcTemplate.query(
            """
                select
                    p.id,
                    u.nickname as author_name,
                    u.avatar_url,
                    p.content,
                    p.game_id,
                    coalesce(g.name, '') as game_name,
                    p.like_count,
                    p.created_at,
                    coalesce(to_char(p.created_at, 'YYYY-MM-DD HH24:MI'), '') as created_text
                from mini_community_post p
                join mini_user u on u.id = p.user_id
                left join mini_game g on g.id = p.game_id
                where p.id = :postId
                """,
            new MapSqlParameterSource("postId", postId),
            (rs, rowNum) -> new PostRow(
                rs.getLong("id"),
                rs.getString("author_name"),
                rs.getString("avatar_url"),
                rs.getString("content"),
                loadList("mini_community_post_image", "post_id", postId, "image_url"),
                loadList("mini_community_post_tag", "post_id", postId, "tag"),
                rs.getObject("game_id", Long.class),
                rs.getString("game_name"),
                rs.getInt("like_count"),
                countComments(postId),
                rs.getString("created_text")
            )
        );
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "post not found");
        }
        return rows.get(0);
    }

    private int countComments(Long postId) {
        Integer count = jdbcTemplate.queryForObject(
            "select count(*) from mini_community_comment where post_id = :postId",
            new MapSqlParameterSource("postId", postId),
            Integer.class
        );
        return count == null ? 0 : count;
    }

    private List<String> loadList(String tableName, String fkColumn, Long fkValue, String valueColumn) {
        return new ArrayList<>(
            jdbcTemplate.queryForList(
                "select " + valueColumn + " from " + tableName + " where " + fkColumn + " = :fkValue order by sort_order asc, id asc",
                new MapSqlParameterSource("fkValue", fkValue),
                String.class
            )
        );
    }

    private record PostRow(
        Long id,
        String authorName,
        String avatarUrl,
        String content,
        List<String> imageUrls,
        List<String> tags,
        Long gameId,
        String gameName,
        int likeCount,
        int commentCount,
        String createdAt
    ) {
    }
}
