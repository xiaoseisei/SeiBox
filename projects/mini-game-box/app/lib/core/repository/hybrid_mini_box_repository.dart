import '../models/community_models.dart';
import '../models/commerce_models.dart';
import '../models/game_models.dart';
import '../models/launch_models.dart';
import '../models/profile_models.dart';
import '../network/api_client.dart';
import 'mini_box_repository.dart';

class HybridMiniBoxRepository implements MiniBoxRepository {
  HybridMiniBoxRepository({required this.remote, required this.fallback});

  final MiniBoxRepository remote;
  final MiniBoxRepository fallback;

  @override
  Future<List<GameSection>> loadHomeSections() async {
    try {
      return await remote.loadHomeSections();
    } on UnauthorizedException {
      rethrow;
    } catch (_) {
      return fallback.loadHomeSections();
    }
  }

  @override
  Future<GameDetail> loadGameDetail(int gameId) async {
    try {
      return await remote.loadGameDetail(gameId);
    } on UnauthorizedException {
      rethrow;
    } catch (_) {
      return fallback.loadGameDetail(gameId);
    }
  }

  @override
  Future<LaunchSession> prepareLaunch(int gameId) async {
    try {
      return await remote.prepareLaunch(gameId);
    } on UnauthorizedException {
      rethrow;
    } catch (_) {
      return fallback.prepareLaunch(gameId);
    }
  }

  @override
  Future<LaunchManifest> loadLaunchManifest(int gameId) async {
    try {
      return await remote.loadLaunchManifest(gameId);
    } on UnauthorizedException {
      rethrow;
    } catch (_) {
      return fallback.loadLaunchManifest(gameId);
    }
  }

  @override
  Future<CommunityFeed> loadCommunityFeed() async {
    try {
      return await remote.loadCommunityFeed();
    } on UnauthorizedException {
      rethrow;
    } catch (_) {
      return fallback.loadCommunityFeed();
    }
  }

  @override
  Future<CommunityPostDetail> loadCommunityDetail(int postId) async {
    try {
      return await remote.loadCommunityDetail(postId);
    } on UnauthorizedException {
      rethrow;
    } catch (_) {
      return fallback.loadCommunityDetail(postId);
    }
  }

  @override
  Future<CommunityPostDetail> addComment({
    required int postId,
    required String authorName,
    required String content,
  }) async {
    try {
      return await remote.addComment(
        postId: postId,
        authorName: authorName,
        content: content,
      );
    } on UnauthorizedException {
      rethrow;
    } catch (_) {
      return fallback.addComment(
        postId: postId,
        authorName: authorName,
        content: content,
      );
    }
  }

  @override
  Future<ProfileSnapshot> loadProfile() async {
    try {
      return await remote.loadProfile();
    } on UnauthorizedException {
      rethrow;
    } catch (_) {
      return fallback.loadProfile();
    }
  }

  @override
  Future<SaveSnapshot?> loadSave(int gameId) async {
    try {
      return await remote.loadSave(gameId);
    } on UnauthorizedException {
      rethrow;
    } catch (_) {
      return fallback.loadSave(gameId);
    }
  }

  @override
  Future<SaveSnapshot> saveProgress({
    required int gameId,
    required String payload,
    int? saveVersion,
  }) async {
    try {
      return await remote.saveProgress(
        gameId: gameId,
        payload: payload,
        saveVersion: saveVersion,
      );
    } on UnauthorizedException {
      rethrow;
    } catch (_) {
      return fallback.saveProgress(
        gameId: gameId,
        payload: payload,
        saveVersion: saveVersion,
      );
    }
  }

  @override
  Future<PurchaseOrder> createPurchaseOrder({
    required int gameId,
    required String skuId,
  }) async {
    try {
      return await remote.createPurchaseOrder(gameId: gameId, skuId: skuId);
    } on UnauthorizedException {
      rethrow;
    } catch (_) {
      return fallback.createPurchaseOrder(gameId: gameId, skuId: skuId);
    }
  }

  @override
  Future<PurchaseOrder> payPurchaseOrder(String orderNo) async {
    try {
      return await remote.payPurchaseOrder(orderNo);
    } on UnauthorizedException {
      rethrow;
    } catch (_) {
      return fallback.payPurchaseOrder(orderNo);
    }
  }
}
