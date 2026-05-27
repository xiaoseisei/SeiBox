package com.seibox.seibox.community.dto;

public record CategoryResponse(
        int id,
        String name,
        String slug,
        String color,
        int sortOrder,
        String requiredRole,
        int postLimit,
        int todayPostCount
) {
}
