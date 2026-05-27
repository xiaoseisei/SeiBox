import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../models/community_models.dart';
import '../models/game_models.dart';
import '../models/launch_models.dart';
import '../models/profile_models.dart';
import 'providers.dart';

final homeSectionsProvider = FutureProvider<List<GameSection>>((ref) {
  return ref.watch(miniBoxRepositoryProvider).loadHomeSections();
});

final gameDetailProvider = FutureProvider.family<GameDetail, int>((ref, gameId) {
  return ref.watch(miniBoxRepositoryProvider).loadGameDetail(gameId);
});

final gameDetailPageProvider =
    FutureProvider.family<GameDetailPageBundle, int>((ref, gameId) async {
  final repository = ref.watch(miniBoxRepositoryProvider);
  final results = await Future.wait<Object?>([
    repository.loadGameDetail(gameId),
    _loadHomeSections(ref),
    _loadProfileSnapshot(ref),
  ]);

  final detail = results[0] as GameDetail;
  final sections = results[1] as List<GameSection>;
  final profile = results[2] as ProfileSnapshot?;

  GameSummary? summary;
  String? sectionTitle;
  for (final section in sections) {
    for (final game in section.games) {
      if (game.id == gameId) {
        summary = game;
        sectionTitle = section.title;
        break;
      }
    }
    if (summary != null) {
      break;
    }
  }

  final recentGame = profile == null
      ? null
      : _findRecentGame(profile.recentGames, gameId);

  final recommendations = _buildRecommendations(
    sections: sections,
    gameId: gameId,
    sectionTitle: sectionTitle,
    summary: summary,
  );

  return GameDetailPageBundle(
    detail: detail,
    summary: summary,
    sectionTitle: sectionTitle,
    recentGame: recentGame,
    recommendations: recommendations,
  );
});

final launchSessionProvider = FutureProvider.family<LaunchSession, int>((ref, gameId) {
  return ref.watch(miniBoxRepositoryProvider).prepareLaunch(gameId);
});

final launchManifestProvider = FutureProvider.family<LaunchManifest, int>((ref, gameId) {
  return ref.watch(miniBoxRepositoryProvider).loadLaunchManifest(gameId);
});

final gameResourceProvider = FutureProvider.family<LaunchManifest, int>((ref, gameId) {
  return ref.watch(launchManifestProvider(gameId).future);
});

final resourceWarmupProvider = FutureProvider.family<void, int>((ref, gameId) async {
  await ref.watch(gameResourceProvider(gameId).future);
});

final communityFeedProvider = FutureProvider<CommunityFeed>((ref) {
  return ref.watch(miniBoxRepositoryProvider).loadCommunityFeed();
});

final communityDetailProvider = FutureProvider.family<CommunityPostDetail, int>((ref, postId) {
  return ref.watch(miniBoxRepositoryProvider).loadCommunityDetail(postId);
});

final profileProvider = FutureProvider<ProfileSnapshot>((ref) {
  final authState = ref.watch(authSessionProvider);
  if (!authState.isAuthenticated || authState.token == null || authState.token!.isEmpty) {
    return ProfileSnapshot.guest();
  }
  return ref.watch(miniBoxRepositoryProvider).loadProfile();
});

Future<List<GameSection>> _loadHomeSections(Ref ref) async {
  try {
    return await ref.watch(homeSectionsProvider.future);
  } catch (_) {
    return const <GameSection>[];
  }
}

Future<ProfileSnapshot?> _loadProfileSnapshot(Ref ref) async {
  try {
    return await ref.watch(profileProvider.future);
  } catch (_) {
    return null;
  }
}

RecentGame? _findRecentGame(List<RecentGame> games, int gameId) {
  for (final game in games) {
    if (game.gameId == gameId) {
      return game;
    }
  }
  return null;
}

List<GameSummary> _buildRecommendations({
  required List<GameSection> sections,
  required int gameId,
  required String? sectionTitle,
  required GameSummary? summary,
}) {
  final collected = <GameSummary>[];
  final seen = <int>{gameId};
  final preferredTags = summary?.tags.toSet() ?? const <String>{};

  bool addGame(GameSummary game) {
    if (!seen.add(game.id)) {
      return false;
    }
    collected.add(game);
    return collected.length >= 4;
  }

  if (sectionTitle != null) {
    final section = sections.where((item) => item.title == sectionTitle).toList();
    if (section.isNotEmpty) {
      for (final game in section.first.games) {
        if (addGame(game)) {
          return collected;
        }
      }
    }
  }

  if (preferredTags.isNotEmpty) {
    for (final section in sections) {
      for (final game in section.games) {
        final hasSharedTag = game.tags.any(preferredTags.contains);
        if (hasSharedTag && addGame(game)) {
          return collected;
        }
      }
    }
  }

  for (final section in sections) {
    for (final game in section.games) {
      if (addGame(game)) {
        return collected;
      }
    }
  }

  return collected;
}
