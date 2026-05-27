import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/models/profile_models.dart';
import '../../core/repository/auth_session_notifier.dart';
import '../../core/repository/data_providers.dart';
import '../../core/repository/providers.dart';

class ProfileScreen extends ConsumerWidget {
  const ProfileScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profileAsync = ref.watch(profileProvider);
    final authState = ref.watch(authSessionProvider);

    return Scaffold(
      appBar: AppBar(title: const Text('我的')),
      body: profileAsync.when(
        data: (profile) => _ProfileView(
          profile: profile,
          authState: authState,
          onRefresh: () => unawaited(_refreshSession(ref)),
          onLogout: authState.token != null
              ? () => ref.read(authSessionProvider.notifier).logout()
              : null,
        ),
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, stackTrace) => _ProfileErrorView(
          authState: authState,
          error: error,
          onRefresh: () => unawaited(_refreshSession(ref)),
          onLogout: authState.token != null
              ? () => ref.read(authSessionProvider.notifier).logout()
              : null,
        ),
      ),
    );
  }
}

Future<void> _refreshSession(WidgetRef ref) async {
  try {
    await ref.read(authSessionProvider.notifier).bootstrap(force: true);
  } catch (_) {
    // 刷新失败时，状态层已经写入错误信息，这里只吞掉异常，避免页面再抛一层。
  } finally {
    ref.invalidate(profileProvider);
  }
}

class _ProfileView extends StatelessWidget {
  const _ProfileView({
    required this.profile,
    required this.authState,
    required this.onRefresh,
    required this.onLogout,
  });

  final ProfileSnapshot profile;
  final AuthSessionState authState;
  final VoidCallback onRefresh;
  final VoidCallback? onLogout;

  @override
  Widget build(BuildContext context) {
    final isGuest = profile.userId == 0;
    final hasError = authState.errorMessage != null;

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        _SessionPanel(
          profileNickname: profile.nickname,
          authState: authState,
          isGuest: isGuest,
          onRefresh: onRefresh,
          onLogout: onLogout,
        ),
        if (hasError) ...[
          const SizedBox(height: 12),
          _ErrorBanner(message: authState.errorMessage!),
        ],
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Row(
              children: [
                CircleAvatar(
                  radius: 30,
                  backgroundImage: profile.avatarUrl.isNotEmpty ? NetworkImage(profile.avatarUrl) : null,
                  child: Text(profile.nickname.isNotEmpty ? profile.nickname.substring(0, 1) : '?'),
                ),
                const SizedBox(width: 16),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(profile.nickname, style: Theme.of(context).textTheme.titleLarge),
                      const SizedBox(height: 4),
                      Text(
                        isGuest ? '游客态' : '用户 ${profile.userId} · ${profile.username}',
                        style: Theme.of(context).textTheme.bodySmall,
                      ),
                      const SizedBox(height: 4),
                      Text(profile.bio, style: Theme.of(context).textTheme.bodyMedium),
                      const SizedBox(height: 8),
                      Wrap(
                        spacing: 8,
                        runSpacing: 8,
                        children: [
                          _StatusChip(
                            label: authState.isAuthenticated ? '已登录' : '未登录',
                            icon: authState.isAuthenticated ? Icons.verified_user : Icons.person_off,
                          ),
                          _StatusChip(
                            label: authState.token == null ? '无 token' : 'token 可用',
                            icon: Icons.vpn_key_outlined,
                          ),
                          _StatusChip(
                            label: authState.isLoading ? '同步中' : '已同步',
                            icon: Icons.sync,
                          ),
                          if (authState.errorMessage != null)
                            const _StatusChip(
                              label: '状态异常',
                              icon: Icons.error_outline,
                            ),
                        ],
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        Row(
          children: [
            Expanded(child: _BalanceCard(amountFen: profile.walletBalanceFen)),
            const SizedBox(width: 12),
            Expanded(
              child: _AccountCard(
                userId: profile.userId,
                username: profile.username,
              ),
            ),
          ],
        ),
        const SizedBox(height: 12),
        Text('数据概览', style: Theme.of(context).textTheme.titleLarge),
        const SizedBox(height: 8),
        if (profile.stats.isEmpty)
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Text(
                isGuest ? '登录后这里会展示你的游戏、存档和订单概览。' : '当前还没有数据概览。',
                style: Theme.of(context).textTheme.bodyMedium,
              ),
            ),
          )
        else
          Wrap(
            spacing: 12,
            runSpacing: 12,
            children: profile.stats
                .map(
                  (stat) => SizedBox(
                    width: 104,
                    child: Card(
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(stat.label, style: Theme.of(context).textTheme.bodySmall),
                            const SizedBox(height: 8),
                            Text(stat.value, style: Theme.of(context).textTheme.headlineSmall),
                          ],
                        ),
                      ),
                    ),
                  ),
                )
                .toList(),
          ),
        const SizedBox(height: 16),
        Text('最近订单', style: Theme.of(context).textTheme.titleLarge),
        const SizedBox(height: 8),
        if (profile.recentOrders.isEmpty)
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Text(
                isGuest ? '登录后可以在这里看到最近下单和支付结果。' : '当前还没有最近订单。',
                style: Theme.of(context).textTheme.bodyMedium,
              ),
            ),
          )
        else
          for (final order in profile.recentOrders)
            Padding(
              padding: const EdgeInsets.only(bottom: 10),
              child: Card(
                child: ListTile(
                  leading: const Icon(Icons.receipt_long),
                  title: Text(order.title),
                  subtitle: Text(order.orderNo),
                  trailing: Text(order.status),
                ),
              ),
            ),
      ],
    );
  }
}

class _ProfileErrorView extends StatelessWidget {
  const _ProfileErrorView({
    required this.authState,
    required this.error,
    required this.onRefresh,
    required this.onLogout,
  });

  final AuthSessionState authState;
  final Object error;
  final VoidCallback onRefresh;
  final VoidCallback? onLogout;

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        _SessionPanel(
          profileNickname: authState.nickname,
          authState: authState,
          isGuest: !authState.isAuthenticated,
          onRefresh: onRefresh,
          onLogout: onLogout,
        ),
        const SizedBox(height: 12),
        _ErrorBanner(message: '个人页加载失败：$error'),
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('恢复建议', style: Theme.of(context).textTheme.titleLarge),
                const SizedBox(height: 8),
                Text(
                  authState.errorMessage != null
                      ? authState.errorMessage!
                      : '如果这是登录失效造成的失败，可以先重新登录，再刷新一次页面。',
                  style: Theme.of(context).textTheme.bodyMedium,
                ),
                const SizedBox(height: 12),
                SizedBox(
                  width: double.infinity,
                  child: FilledButton.icon(
                    onPressed: onRefresh,
                    icon: const Icon(Icons.login),
                    label: const Text('重新登录'),
                  ),
                ),
              ],
            ),
          ),
        ),
      ],
    );
  }
}

class _SessionPanel extends StatelessWidget {
  const _SessionPanel({
    required this.profileNickname,
    required this.authState,
    required this.isGuest,
    required this.onRefresh,
    required this.onLogout,
  });

  final String profileNickname;
  final AuthSessionState authState;
  final bool isGuest;
  final VoidCallback onRefresh;
  final VoidCallback? onLogout;

  @override
  Widget build(BuildContext context) {
    final displayName = authState.nickname.isNotEmpty ? authState.nickname : profileNickname;

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                CircleAvatar(
                  radius: 28,
                  child: Text(displayName.isNotEmpty ? displayName.substring(0, 1) : '?'),
                ),
                const SizedBox(width: 16),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text('登录态', style: Theme.of(context).textTheme.labelLarge),
                      const SizedBox(height: 4),
                      Text(displayName, style: Theme.of(context).textTheme.titleLarge),
                      const SizedBox(height: 4),
                      Text(
                        authState.isAuthenticated
                            ? '当前登录态已经生效，token 会自动注入到 HTTP 请求和 H5 Bridge。'
                            : authState.isLoading
                                ? '正在同步登录态。'
                                : isGuest
                                    ? '当前是游客态，可以点击重新登录。'
                                    : '当前未登录，可以重新登录。',
                        style: Theme.of(context).textTheme.bodyMedium,
                      ),
                    ],
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                _StatusChip(
                  label: authState.isAuthenticated ? '已登录' : '未登录',
                  icon: authState.isAuthenticated ? Icons.verified_user : Icons.person_off,
                ),
                _StatusChip(
                  label: authState.token == null ? '无 token' : 'token 可用',
                  icon: Icons.vpn_key_outlined,
                ),
                _StatusChip(
                  label: authState.userId == null ? '未绑定用户' : '用户 ${authState.userId}',
                  icon: Icons.badge_outlined,
                ),
              ],
            ),
            if (authState.errorMessage != null) ...[
              const SizedBox(height: 12),
              _ErrorBanner(message: authState.errorMessage!),
            ],
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: FilledButton.icon(
                    onPressed: onRefresh,
                    icon: const Icon(Icons.login),
                    label: const Text('重新登录'),
                  ),
                ),
                if (onLogout != null) ...[
                  const SizedBox(width: 12),
                  Expanded(
                    child: OutlinedButton.icon(
                      onPressed: onLogout,
                      icon: const Icon(Icons.logout),
                      label: const Text('退出登录'),
                    ),
                  ),
                ],
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _ErrorBanner extends StatelessWidget {
  const _ErrorBanner({required this.message});

  final String message;

  @override
  Widget build(BuildContext context) {
    return Card(
      color: Theme.of(context).colorScheme.errorContainer,
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(Icons.warning_amber_rounded, color: Theme.of(context).colorScheme.error),
            const SizedBox(width: 12),
            Expanded(
              child: Text(
                message,
                style: Theme.of(context).textTheme.bodyMedium,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _StatusChip extends StatelessWidget {
  const _StatusChip({
    required this.label,
    required this.icon,
  });

  final String label;
  final IconData icon;

  @override
  Widget build(BuildContext context) {
    return Chip(
      avatar: Icon(icon, size: 16),
      label: Text(label),
      visualDensity: VisualDensity.compact,
      side: BorderSide(color: Theme.of(context).colorScheme.outline),
      backgroundColor: Theme.of(context).colorScheme.surfaceContainerHighest,
    );
  }
}

class _BalanceCard extends StatelessWidget {
  const _BalanceCard({required this.amountFen});

  final int amountFen;

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('余额', style: Theme.of(context).textTheme.bodySmall),
            const SizedBox(height: 8),
            Text(
              '¥ ${(amountFen / 100).toStringAsFixed(2)}',
              style: Theme.of(context).textTheme.titleLarge,
            ),
          ],
        ),
      ),
    );
  }
}

class _AccountCard extends StatelessWidget {
  const _AccountCard({
    required this.userId,
    required this.username,
  });

  final int userId;
  final String username;

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('账号', style: Theme.of(context).textTheme.bodySmall),
            const SizedBox(height: 8),
            Text('ID #$userId', style: Theme.of(context).textTheme.bodyMedium),
            const SizedBox(height: 4),
            Text(username, style: Theme.of(context).textTheme.titleLarge),
          ],
        ),
      ),
    );
  }
}
