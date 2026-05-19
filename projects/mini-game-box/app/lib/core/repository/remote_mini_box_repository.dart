import '../models/community_models.dart';
import '../models/commerce_models.dart';
import '../models/game_models.dart';
import '../models/launch_models.dart';
import '../models/profile_models.dart';
import '../network/api_client.dart';
import 'mini_box_repository.dart';
import 'package:dio/dio.dart';

class RemoteMiniBoxRepository implements MiniBoxRepository {
  RemoteMiniBoxRepository(this._client);

  final ApiClient _client;

  Map<String, dynamic> _unwrap(Map<String, dynamic> response) {
    final data = response['data'];
    if (data is Map<String, dynamic>) {
      return data;
    }
    if (data is Map) {
      return data.map((key, value) => MapEntry(key.toString(), value));
    }
    throw StateError('Unexpected api envelope: $response');
  }

  Map<String, dynamic>? _unwrapNullable(Map<String, dynamic> response) {
    final data = response['data'];
    if (data == null) {
      return null;
    }
    if (data is Map<String, dynamic>) {
      return data;
    }
    if (data is Map) {
      return data.map((key, value) => MapEntry(key.toString(), value));
    }
    throw StateError('Unexpected nullable api envelope: $response');
  }

  @override
  Future<List<GameSection>> loadHomeSections() async {
    final response = await _client.getJson('/api/games/home');
    final data = _unwrap(response);
    return (data['sections'] as List<dynamic>? ?? const [])
        .map(
          (item) =>
              GameSection.fromJson(Map<String, dynamic>.from(item as Map)),
        )
        .toList();
  }

  @override
  Future<GameDetail> loadGameDetail(int gameId) async {
    final response = await _client.getJson('/api/games/$gameId');
    return GameDetail.fromJson(_unwrap(response));
  }

  @override
  Future<LaunchSession> prepareLaunch(int gameId) async {
    final response = await _client.postJson(
      '/api/launcher/prepare',
      data: {'gameId': gameId},
    );
    return LaunchSession.fromJson(_unwrap(response));
  }

  @override
  Future<LaunchManifest> loadLaunchManifest(int gameId) async {
    final response = await _client.getJson('/api/files/games/$gameId/manifest');
    return LaunchManifest.fromJson(_unwrap(response));
  }

  @override
  Future<CommunityFeed> loadCommunityFeed() async {
    final response = await _client.getJson('/api/posts');
    return CommunityFeed.fromJson(_unwrap(response));
  }

  @override
  Future<CommunityPostDetail> loadCommunityDetail(int postId) async {
    final response = await _client.getJson('/api/posts/$postId');
    return CommunityPostDetail.fromJson(_unwrap(response));
  }

  @override
  Future<CommunityPostDetail> addComment({
    required int postId,
    required String authorName,
    required String content,
  }) async {
    final response = await _client.postJson(
      '/api/posts/$postId/comments',
      data: {'authorName': authorName, 'content': content},
    );
    return CommunityPostDetail.fromJson(_unwrap(response));
  }

  @override
  Future<ProfileSnapshot> loadProfile() async {
    final response = await _client.getJson('/api/profile/me');
    return ProfileSnapshot.fromJson(_unwrap(response));
  }

  @override
  Future<SaveSnapshot?> loadSave(int gameId) async {
    final response = await _client.getJson('/api/saves/$gameId');
    final data = _unwrapNullable(response);
    return data == null ? null : SaveSnapshot.fromJson(data);
  }

  @override
  Future<SaveSnapshot> saveProgress({
    required int gameId,
    required String payload,
    int? saveVersion,
  }) async {
    final currentVersion =
        saveVersion ?? ((await loadSave(gameId))?.saveVersion ?? 0) + 1;
    try {
      final response = await _client.postJson(
        '/api/saves/$gameId',
        data: {
          'saveVersion': currentVersion,
          'deviceId': 'flutter-android-demo',
          'payload': payload,
        },
      );
      return SaveSnapshot.fromJson(_unwrap(response));
    } on DioException catch (error) {
      final responseData = error.response?.data;
      final responseMap = responseData is Map
          ? responseData.map((key, value) => MapEntry(key.toString(), value))
          : <String, dynamic>{};
      final errorMap = responseMap['error'];
      if (error.response?.statusCode == 409 &&
          errorMap is Map &&
          errorMap['code']?.toString() == 'SAVE_VERSION_CONFLICT') {
        final latestMap = responseMap['latest'];
        final latest = latestMap is Map
            ? SaveSnapshot.fromJson(
                latestMap.map((key, value) => MapEntry(key.toString(), value)),
              )
            : SaveSnapshot(
                gameId: gameId,
                saveVersion: currentVersion,
                payload: payload,
              );
        throw SaveConflictException(latest: latest, pendingPayload: payload);
      }
      rethrow;
    }
  }

  @override
  Future<PurchaseOrder> createPurchaseOrder({
    required int gameId,
    required String skuId,
  }) async {
    final response = await _client.postJson(
      '/api/iap/order',
      data: {'gameId': gameId, 'skuId': skuId},
    );
    return PurchaseOrder.fromJson(_unwrap(response));
  }

  @override
  Future<PurchaseOrder> payPurchaseOrder(String orderNo) async {
    try {
      final response = await _client.postJson('/api/iap/order/$orderNo/pay');
      return PurchaseOrder.fromJson(_unwrap(response));
    } on DioException catch (error) {
      final responseData = error.response?.data;
      final responseMap = responseData is Map
          ? responseData.map((key, value) => MapEntry(key.toString(), value))
          : <String, dynamic>{};
      final errorMap = responseMap['error'];
      throw PurchasePaymentException(
        code: errorMap is Map
            ? errorMap['code']?.toString() ?? 'ORDER_PAYMENT_FAILED'
            : 'ORDER_PAYMENT_FAILED',
        message: errorMap is Map
            ? errorMap['message']?.toString() ?? '支付失败'
            : '支付失败',
        orderNo: orderNo,
      );
    }
  }
}
