class CommunityComment {
  const CommunityComment({
    required this.id,
    required this.authorName,
    required this.content,
    required this.createdAt,
  });

  factory CommunityComment.fromJson(Map<String, dynamic> json) {
    return CommunityComment(
      id: (json['id'] as num).toInt(),
      authorName: json['authorName'] as String? ?? '',
      content: json['content'] as String? ?? '',
      createdAt: json['createdAt'] as String? ?? '',
    );
  }

  final int id;
  final String authorName;
  final String content;
  final String createdAt;
}

class CommunityPostSummary {
  const CommunityPostSummary({
    required this.id,
    required this.authorName,
    required this.avatarUrl,
    required this.content,
    required this.imageUrls,
    required this.tags,
    required this.gameId,
    required this.gameName,
    required this.likeCount,
    required this.commentCount,
    required this.createdAt,
  });

  factory CommunityPostSummary.fromJson(Map<String, dynamic> json) {
    return CommunityPostSummary(
      id: (json['id'] as num).toInt(),
      authorName: json['authorName'] as String? ?? '',
      avatarUrl: json['avatarUrl'] as String? ?? '',
      content: json['content'] as String? ?? '',
      imageUrls: (json['imageUrls'] as List<dynamic>? ?? const []).map((item) => item.toString()).toList(),
      tags: (json['tags'] as List<dynamic>? ?? const []).map((item) => item.toString()).toList(),
      gameId: (json['gameId'] as num?)?.toInt(),
      gameName: json['gameName'] as String?,
      likeCount: (json['likeCount'] as num?)?.toInt() ?? 0,
      commentCount: (json['commentCount'] as num?)?.toInt() ?? 0,
      createdAt: json['createdAt'] as String? ?? '',
    );
  }

  final int id;
  final String authorName;
  final String avatarUrl;
  final String content;
  final List<String> imageUrls;
  final List<String> tags;
  final int? gameId;
  final String? gameName;
  final int likeCount;
  final int commentCount;
  final String createdAt;
}

class CommunityPostDetail extends CommunityPostSummary {
  const CommunityPostDetail({
    required super.id,
    required super.authorName,
    required super.avatarUrl,
    required super.content,
    required super.imageUrls,
    required super.tags,
    required super.gameId,
    required super.gameName,
    required super.likeCount,
    required super.commentCount,
    required super.createdAt,
    required this.comments,
  });

  factory CommunityPostDetail.fromJson(Map<String, dynamic> json) {
    return CommunityPostDetail(
      id: (json['id'] as num).toInt(),
      authorName: json['authorName'] as String? ?? '',
      avatarUrl: json['avatarUrl'] as String? ?? '',
      content: json['content'] as String? ?? '',
      imageUrls: (json['imageUrls'] as List<dynamic>? ?? const []).map((item) => item.toString()).toList(),
      tags: (json['tags'] as List<dynamic>? ?? const []).map((item) => item.toString()).toList(),
      gameId: (json['gameId'] as num?)?.toInt(),
      gameName: json['gameName'] as String?,
      likeCount: (json['likeCount'] as num?)?.toInt() ?? 0,
      commentCount: (json['commentCount'] as num?)?.toInt() ?? 0,
      createdAt: json['createdAt'] as String? ?? '',
      comments: (json['comments'] as List<dynamic>? ?? const [])
          .map((item) => CommunityComment.fromJson(Map<String, dynamic>.from(item as Map)))
          .toList(),
    );
  }

  final List<CommunityComment> comments;
}

class CommunityFeed {
  const CommunityFeed({required this.posts});

  factory CommunityFeed.fromJson(Map<String, dynamic> json) {
    return CommunityFeed(
      posts: (json['posts'] as List<dynamic>? ?? const [])
          .map((item) => CommunityPostSummary.fromJson(Map<String, dynamic>.from(item as Map)))
          .toList(),
    );
  }

  final List<CommunityPostSummary> posts;
}
