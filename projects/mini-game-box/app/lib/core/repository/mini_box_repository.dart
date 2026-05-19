import '../models/community_models.dart';
import '../models/commerce_models.dart';
import '../models/game_models.dart';
import '../models/launch_models.dart';
import '../models/profile_models.dart';

abstract class MiniBoxRepository {
  Future<List<GameSection>> loadHomeSections();
  Future<GameDetail> loadGameDetail(int gameId);
  Future<LaunchSession> prepareLaunch(int gameId);
  Future<LaunchManifest> loadLaunchManifest(int gameId);
  Future<CommunityFeed> loadCommunityFeed();
  Future<CommunityPostDetail> loadCommunityDetail(int postId);
  Future<CommunityPostDetail> addComment({
    required int postId,
    required String authorName,
    required String content,
  });
  Future<ProfileSnapshot> loadProfile();
  Future<SaveSnapshot?> loadSave(int gameId);
  Future<SaveSnapshot> saveProgress({
    required int gameId,
    required String payload,
    int? saveVersion,
  });
  Future<PurchaseOrder> createPurchaseOrder({
    required int gameId,
    required String skuId,
  });
  Future<PurchaseOrder> payPurchaseOrder(String orderNo);
}
