package com.seibox.seibox.community;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.community.cache")
public class CommunityCacheProperties {

    private boolean enabled = true;
    private String keyPrefix = "seibox:community:";
    private Duration categoriesTtl = Duration.ofMinutes(10);
    private Duration postsTtl = Duration.ofMinutes(2);
    private Duration postDetailTtl = Duration.ofMinutes(2);
    private Duration commentsTtl = Duration.ofMinutes(1);
    private Duration nullTtl = Duration.ofSeconds(30);

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public void setKeyPrefix(String keyPrefix) {
        this.keyPrefix = keyPrefix;
    }

    public Duration getCategoriesTtl() {
        return categoriesTtl;
    }

    public void setCategoriesTtl(Duration categoriesTtl) {
        this.categoriesTtl = categoriesTtl;
    }

    public Duration getPostsTtl() {
        return postsTtl;
    }

    public void setPostsTtl(Duration postsTtl) {
        this.postsTtl = postsTtl;
    }

    public Duration getPostDetailTtl() {
        return postDetailTtl;
    }

    public void setPostDetailTtl(Duration postDetailTtl) {
        this.postDetailTtl = postDetailTtl;
    }

    public Duration getCommentsTtl() {
        return commentsTtl;
    }

    public void setCommentsTtl(Duration commentsTtl) {
        this.commentsTtl = commentsTtl;
    }

    public Duration getNullTtl() {
        return nullTtl;
    }

    public void setNullTtl(Duration nullTtl) {
        this.nullTtl = nullTtl;
    }
}
