import 'profile_models.dart';

class GameSection {
  const GameSection({
    required this.title,
    required this.games,
  });

  factory GameSection.fromJson(Map<String, dynamic> json) {
    return GameSection(
      title: json['title'] as String? ?? '',
      games: (json['games'] as List<dynamic>? ?? const [])
          .map((item) => GameSummary.fromJson(Map<String, dynamic>.from(item as Map)))
          .toList(),
    );
  }

  final String title;
  final List<GameSummary> games;
}

class GameSummary {
  const GameSummary({
    required this.id,
    required this.name,
    required this.description,
    required this.coverUrl,
    required this.tags,
    required this.score,
  });

  factory GameSummary.fromJson(Map<String, dynamic> json) {
    return GameSummary(
      id: (json['id'] as num).toInt(),
      name: json['name'] as String? ?? '',
      description: json['description'] as String? ?? '',
      coverUrl: json['coverUrl'] as String? ?? '',
      tags: (json['tags'] as List<dynamic>? ?? const []).map((item) => item.toString()).toList(),
      score: (json['score'] as num?)?.toDouble() ?? 0,
    );
  }

  final int id;
  final String name;
  final String description;
  final String coverUrl;
  final List<String> tags;
  final double score;
}

class GameDetail {
  const GameDetail({
    required this.id,
    required this.name,
    required this.description,
    required this.screenshots,
    required this.tags,
    required this.startupStyle,
    required this.shellUrl,
    required this.manifestUrl,
    required this.supportsInstantLaunch,
    required this.launchUrl,
  });

  factory GameDetail.fromJson(Map<String, dynamic> json) {
    return GameDetail(
      id: (json['id'] as num).toInt(),
      name: json['name'] as String? ?? '',
      description: json['description'] as String? ?? '',
      screenshots: (json['screenshots'] as List<dynamic>? ?? const []).map((item) => item.toString()).toList(),
      tags: (json['tags'] as List<dynamic>? ?? const []).map((item) => item.toString()).toList(),
      startupStyle: json['startupStyle'] as String? ?? '',
      shellUrl: json['shellUrl'] as String? ?? json['launchUrl'] as String? ?? '',
      manifestUrl: json['manifestUrl'] as String? ?? '',
      supportsInstantLaunch: json['supportsInstantLaunch'] as bool? ?? false,
      launchUrl: json['launchUrl'] as String? ?? json['shellUrl'] as String? ?? '',
    );
  }

  final int id;
  final String name;
  final String description;
  final List<String> screenshots;
  final List<String> tags;
  final String startupStyle;
  final String shellUrl;
  final String manifestUrl;
  final bool supportsInstantLaunch;
  final String launchUrl;
}

class GameDetailPageBundle {
  const GameDetailPageBundle({
    required this.detail,
    required this.summary,
    required this.sectionTitle,
    required this.recentGame,
    required this.recommendations,
  });

  final GameDetail detail;
  final GameSummary? summary;
  final String? sectionTitle;
  final RecentGame? recentGame;
  final List<GameSummary> recommendations;
}
