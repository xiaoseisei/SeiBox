class ProfileStat {
  const ProfileStat({
    required this.key,
    required this.label,
    required this.value,
  });

  factory ProfileStat.fromJson(Map<String, dynamic> json) {
    return ProfileStat(
      key: json['key'] as String? ?? '',
      label: json['label'] as String? ?? '',
      value: json['value'] as String? ?? '',
    );
  }

  final String key;
  final String label;
  final String value;
}

class RecentGame {
  const RecentGame({
    required this.gameId,
    required this.gameName,
    required this.lastPlayedAt,
  });

  factory RecentGame.fromJson(Map<String, dynamic> json) {
    return RecentGame(
      gameId: (json['gameId'] as num).toInt(),
      gameName: json['gameName'] as String? ?? '',
      lastPlayedAt: json['lastPlayedAt'] as String? ?? '',
    );
  }

  final int gameId;
  final String gameName;
  final String lastPlayedAt;
}

class RecentOrder {
  const RecentOrder({
    required this.orderNo,
    required this.title,
    required this.status,
    required this.amountFen,
  });

  factory RecentOrder.fromJson(Map<String, dynamic> json) {
    return RecentOrder(
      orderNo: json['orderNo'] as String? ?? '',
      title: json['title'] as String? ?? '',
      status: json['status'] as String? ?? '',
      amountFen: (json['amountFen'] as num?)?.toInt() ?? 0,
    );
  }

  final String orderNo;
  final String title;
  final String status;
  final int amountFen;
}

class ProfileSnapshot {
  const ProfileSnapshot({
    required this.userId,
    required this.username,
    required this.nickname,
    required this.avatarUrl,
    required this.bio,
    required this.walletBalanceFen,
    required this.stats,
    required this.recentGames,
    required this.recentOrders,
  });

  factory ProfileSnapshot.guest() {
    return const ProfileSnapshot(
      userId: 0,
      username: 'guest',
      nickname: '未登录用户',
      avatarUrl: '',
      bio: '登录后可以查看账号资料、最近游戏和订单记录。',
      walletBalanceFen: 0,
      stats: [],
      recentGames: [],
      recentOrders: [],
    );
  }

  factory ProfileSnapshot.fromJson(Map<String, dynamic> json) {
    return ProfileSnapshot(
      userId: (json['userId'] as num).toInt(),
      username: json['username'] as String? ?? '',
      nickname: json['nickname'] as String? ?? '',
      avatarUrl: json['avatarUrl'] as String? ?? '',
      bio: json['bio'] as String? ?? '',
      walletBalanceFen: (json['walletBalanceFen'] as num?)?.toInt() ?? 0,
      stats: (json['stats'] as List<dynamic>? ?? const [])
          .map((item) => ProfileStat.fromJson(Map<String, dynamic>.from(item as Map)))
          .toList(),
      recentGames: (json['recentGames'] as List<dynamic>? ?? const [])
          .map((item) => RecentGame.fromJson(Map<String, dynamic>.from(item as Map)))
          .toList(),
      recentOrders: (json['recentOrders'] as List<dynamic>? ?? const [])
          .map((item) => RecentOrder.fromJson(Map<String, dynamic>.from(item as Map)))
          .toList(),
    );
  }

  final int userId;
  final String username;
  final String nickname;
  final String avatarUrl;
  final String bio;
  final int walletBalanceFen;
  final List<ProfileStat> stats;
  final List<RecentGame> recentGames;
  final List<RecentOrder> recentOrders;
}
