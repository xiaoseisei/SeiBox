import '../config/app_config.dart';
import '../models/community_models.dart';
import '../models/commerce_models.dart';
import '../models/game_models.dart';
import '../models/launch_models.dart';
import '../models/profile_models.dart';
import 'mini_box_repository.dart';

class DemoMiniBoxRepository implements MiniBoxRepository {
  DemoMiniBoxRepository();

  final Map<int, SaveSnapshot> _saves = {};
  final Map<String, PurchaseOrder> _orders = {};

  @override
  Future<List<GameSection>> loadHomeSections() async {
    return const [
      GameSection(
        title: '自制小游戏',
        games: [
          GameSummary(
            id: 1,
            name: '像素冒险',
            description: '点击收集金币、升级关卡并测试存档与分享闭环的像素风 H5 游戏。',
            coverUrl: '',
            tags: ['像素', '点击', '存档', '分享'],
            score: 9.4,
          ),
          GameSummary(
            id: 2,
            name: '星际守望',
            description: '验证支付、发货、背包与存档恢复的星际题材 H5 游戏。',
            coverUrl: '',
            tags: ['内购', '背包', '支付', '发货'],
            score: 9.1,
          ),
        ],
      ),
    ];
  }

  @override
  Future<GameDetail> loadGameDetail(int gameId) async {
    if (gameId == 2) {
      return GameDetail(
        id: 2,
        name: '星际守望',
        description: '验证支付、发货、背包与存档恢复的星际题材 H5 游戏。',
        screenshots: const ['星际商店', '支付确认', '库存回看'],
        tags: const ['内购', '背包', '支付', '发货'],
        launchUrl: _launchUrl('/h5/shop-game/index.html'),
      );
    }

    return GameDetail(
      id: 1,
      name: '像素冒险',
      description: '点击收集金币、升级关卡并测试存档与分享闭环的像素风 H5 游戏。',
      screenshots: const ['开局准备', '像素收集', '升级提示'],
      tags: const ['像素', '点击', '存档', '分享'],
      launchUrl: _launchUrl('/h5/clicker-game/index.html'),
    );
  }

  @override
  Future<LaunchSession> prepareLaunch(int gameId) async {
    return LaunchSession(
      gameId: gameId,
      sessionId: 'demo-session-$gameId',
      launchUrl: _launchUrl(
        gameId == 2 ? '/h5/shop-game/index.html' : '/h5/clicker-game/index.html',
      ),
      version: gameId == 2 ? 'star-1.0.0' : 'pixel-1.0.0',
      startupMode: 'remote',
      resource: LaunchResource(
        resourceId: gameId == 2 ? 202 : 201,
        packageUrl: null,
        md5: null,
        sizeBytes: null,
      ),
    );
  }

  @override
  Future<CommunityFeed> loadCommunityFeed() async {
    return const CommunityFeed(
      posts: [
        CommunityPostSummary(
          id: 1,
          authorName: '小明',
          avatarUrl: '',
          content: '今天把像素冒险通关了，后面还有存档和分享验证，感觉挺完整。',
          imageUrls: ['cover-1'],
          tags: ['像素', '点击', '存档'],
          gameId: 1,
          gameName: '像素冒险',
          likeCount: 128,
          commentCount: 2,
          createdAt: '2026-05-18 08:45',
        ),
        CommunityPostSummary(
          id: 2,
          authorName: '盒子妞',
          avatarUrl: '',
          content: '星际守望的支付和背包链路已经能跑通，适合做闭环验证。',
          imageUrls: ['cover-2', 'cover-3'],
          tags: ['社区活动', '内购'],
          gameId: 2,
          gameName: '星际守望',
          likeCount: 76,
          commentCount: 1,
          createdAt: '2026-05-18 11:00',
        ),
      ],
    );
  }

  @override
  Future<CommunityPostDetail> loadCommunityDetail(int postId) async {
    final feed = await loadCommunityFeed();
    final selected = feed.posts.firstWhere((post) => post.id == postId);
    return CommunityPostDetail(
      id: selected.id,
      authorName: selected.authorName,
      avatarUrl: selected.avatarUrl,
      content: selected.content,
      imageUrls: selected.imageUrls,
      tags: selected.tags,
      gameId: selected.gameId,
      gameName: selected.gameName,
      likeCount: selected.likeCount,
      commentCount: selected.commentCount,
      createdAt: selected.createdAt,
      comments: const [
        CommunityComment(
          id: 201,
          authorName: 'A Ran',
          content: '这个我也在刷。',
          createdAt: '2026-05-18 09:10',
        ),
        CommunityComment(
          id: 202,
          authorName: 'Mo Bai',
          content: '很适合午休来一局。',
          createdAt: '2026-05-18 10:05',
        ),
      ],
    );
  }

  @override
  Future<CommunityPostDetail> addComment({
    required int postId,
    required String authorName,
    required String content,
  }) async {
    final detail = await loadCommunityDetail(postId);
    return CommunityPostDetail(
      id: detail.id,
      authorName: detail.authorName,
      avatarUrl: detail.avatarUrl,
      content: detail.content,
      imageUrls: detail.imageUrls,
      tags: detail.tags,
      gameId: detail.gameId,
      gameName: detail.gameName,
      likeCount: detail.likeCount,
      commentCount: detail.commentCount + 1,
      createdAt: detail.createdAt,
      comments: [
        ...detail.comments,
        CommunityComment(
          id: detail.comments.length + 300,
          authorName: authorName,
          content: content,
          createdAt: '刚刚',
        ),
      ],
    );
  }

  @override
  Future<ProfileSnapshot> loadProfile() async {
    return const ProfileSnapshot(
      userId: 1,
      username: 'demo',
      nickname: 'SeiBox 玩家',
      avatarUrl: '',
      bio: '专注小游戏验证、支付闭环和 H5 启动链路的测试账号。',
      walletBalanceFen: 8600,
      stats: [
        ProfileStat(key: 'games', label: '游戏数', value: '12'),
        ProfileStat(key: 'saves', label: '存档', value: '8'),
        ProfileStat(key: 'orders', label: '内购订单', value: '3'),
      ],
      recentGames: [
        RecentGame(
          gameId: 1,
          gameName: '像素冒险',
          lastPlayedAt: '2026-05-18 19:20',
        ),
        RecentGame(
          gameId: 2,
          gameName: '星际守望',
          lastPlayedAt: '2026-05-18 18:05',
        ),
      ],
      recentOrders: [
        RecentOrder(
          orderNo: 'IAP-20260518-0001',
          title: '新手金币包',
          status: 'PAID',
          amountFen: 600,
        ),
        RecentOrder(
          orderNo: 'IAP-20260518-0002',
          title: '体力补给包',
          status: 'CREATED',
          amountFen: 300,
        ),
      ],
    );
  }

  @override
  Future<SaveSnapshot?> loadSave(int gameId) async {
    return _saves[gameId];
  }

  @override
  Future<SaveSnapshot> saveProgress({
    required int gameId,
    required String payload,
    int? saveVersion,
  }) async {
    final nextVersion = saveVersion ?? (_saves[gameId]?.saveVersion ?? 0) + 1;
    final snapshot = SaveSnapshot(
      gameId: gameId,
      saveVersion: nextVersion,
      payload: payload,
    );
    _saves[gameId] = snapshot;
    return snapshot;
  }

  @override
  Future<PurchaseOrder> createPurchaseOrder({
    required int gameId,
    required String skuId,
  }) async {
    final orderNo =
        'DEMO-$gameId-$skuId-${DateTime.now().millisecondsSinceEpoch}';
    final order = PurchaseOrder(
      orderNo: orderNo,
      status: 'CREATED',
      amountFen: 600,
    );
    _orders[orderNo] = order;
    return order;
  }

  @override
  Future<PurchaseOrder> payPurchaseOrder(String orderNo) async {
    final current =
        _orders[orderNo] ??
        PurchaseOrder(orderNo: orderNo, status: 'CREATED', amountFen: 600);
    final paid = PurchaseOrder(
      orderNo: current.orderNo,
      status: 'PAID',
      amountFen: current.amountFen,
    );
    _orders[orderNo] = paid;
    return paid;
  }

  String _launchUrl(String path) {
    return Uri.parse(AppConfig.apiBaseUrl).replace(path: path).toString();
  }
}
