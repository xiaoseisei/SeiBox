import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/config/app_config.dart';
import '../../core/models/launch_models.dart';
import '../../core/repository/data_providers.dart';
import '../webview/game_webview_screen.dart';

class LauncherScreen extends ConsumerWidget {
  const LauncherScreen({
    super.key,
    required this.gameId,
    required this.gameName,
  });

  final int gameId;
  final String gameName;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final launchAsync = ref.watch(launchSessionProvider(gameId));
    final manifestAsync = ref.watch(launchManifestProvider(gameId));
    ref.watch(resourceWarmupProvider(gameId));

    return Scaffold(
      appBar: AppBar(
        title: Text('准备启动 $gameName'),
        actions: [
          IconButton(
            tooltip: '刷新启动信息',
            onPressed: () {
              ref.invalidate(launchSessionProvider(gameId));
              ref.invalidate(launchManifestProvider(gameId));
            },
            icon: const Icon(Icons.refresh),
          ),
        ],
      ),
      body: launchAsync.when(
        data: (session) {
          final manifest = manifestAsync.valueOrNull;
          return _LaunchReadyView(
            session: session,
            manifest: manifest,
            gameName: gameName,
            onOpenGame: () {
              Navigator.of(context).push(
                MaterialPageRoute(
                  builder: (_) => GameWebViewScreen(session: session),
                ),
              );
            },
            onReload: () {
              ref.invalidate(launchSessionProvider(gameId));
              ref.invalidate(launchManifestProvider(gameId));
            },
          );
        },
        loading: () => const _LaunchLoadingView(),
        error: (error, stackTrace) => _LaunchErrorView(
          message: error.toString(),
          onRetry: () {
            ref.invalidate(launchSessionProvider(gameId));
            ref.invalidate(launchManifestProvider(gameId));
          },
        ),
      ),
    );
  }
}

class _LaunchLoadingView extends StatelessWidget {
  const _LaunchLoadingView();

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const CircularProgressIndicator(),
          const SizedBox(height: 16),
          Text(
            '正在拉取壳页会话和清单…',
            style: Theme.of(context).textTheme.bodyMedium,
          ),
        ],
      ),
    );
  }
}

class _LaunchErrorView extends StatelessWidget {
  const _LaunchErrorView({
    required this.message,
    required this.onRetry,
  });

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.cloud_off, size: 40),
            const SizedBox(height: 12),
            Text(
              '启动准备失败：$message',
              textAlign: TextAlign.center,
            ),
            const SizedBox(height: 12),
            FilledButton.icon(
              onPressed: onRetry,
              icon: const Icon(Icons.refresh),
              label: const Text('重新拉取壳页'),
            ),
          ],
        ),
      ),
    );
  }
}

class _LaunchReadyView extends StatelessWidget {
  const _LaunchReadyView({
    required this.session,
    required this.manifest,
    required this.gameName,
    required this.onOpenGame,
    required this.onReload,
  });

  final LaunchSession session;
  final LaunchManifest? manifest;
  final String gameName;
  final VoidCallback onOpenGame;
  final VoidCallback onReload;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final launchUri = Uri.tryParse(session.shellUrl);
    final launchHost = launchUri?.host.isNotEmpty == true ? launchUri!.host : session.shellUrl;

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                  decoration: BoxDecoration(
                    color: scheme.primary.withValues(alpha: 0.14),
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    '壳页会话已准备好',
                    style: Theme.of(context).textTheme.labelLarge,
                  ),
                ),
                const SizedBox(height: 12),
                Text(gameName, style: Theme.of(context).textTheme.headlineSmall),
                const SizedBox(height: 6),
                Text(
                  '启动器现在只负责把你尽快送到壳页，后续的资源判断和按需加载交给游戏内部的 manifest 来处理。',
                  style: Theme.of(context).textTheme.bodyMedium,
                ),
                const SizedBox(height: 10),
                Text(
                  '当前后端地址：${AppConfig.apiBaseUrl}',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
                if (_isLoopbackAddress(AppConfig.apiBaseUrl)) ...[
                  const SizedBox(height: 8),
                  Text(
                    '提示：如果这是实机测试，127.0.0.1 指向手机自己；请改用电脑局域网 IP，或先执行 adb reverse tcp:8080 tcp:8080。',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                          color: scheme.error,
                        ),
                  ),
                ],
                const SizedBox(height: 16),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    _LaunchPill(label: '入口 ${session.entryMode}', icon: Icons.bolt_outlined),
                    _LaunchPill(label: '缓存 ${session.cachePolicy}', icon: Icons.layers_outlined),
                    _LaunchPill(label: '版本 ${session.version}', icon: Icons.sell_outlined),
                    _LaunchPill(label: '会话 ${session.sessionId}', icon: Icons.confirmation_number_outlined),
                  ],
                ),
                const SizedBox(height: 16),
                SizedBox(
                  width: double.infinity,
                  child: FilledButton.icon(
                    onPressed: onOpenGame,
                    icon: const Icon(Icons.open_in_browser),
                    label: const Text('打开壳页'),
                  ),
                ),
                const SizedBox(height: 10),
                SizedBox(
                  width: double.infinity,
                  child: OutlinedButton.icon(
                    onPressed: onReload,
                    icon: const Icon(Icons.refresh),
                    label: const Text('重新准备会话'),
                  ),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                  decoration: BoxDecoration(
                    color: scheme.secondary.withValues(alpha: 0.1),
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    '会话细节',
                    style: Theme.of(context).textTheme.labelLarge,
                  ),
                ),
                const SizedBox(height: 10),
                Text('让“我现在在哪一步”更明确', style: Theme.of(context).textTheme.titleLarge),
                const SizedBox(height: 12),
                _LaunchLine(label: '当前阶段', value: '准备会话 / 壳页先行'),
                const SizedBox(height: 8),
                _LaunchLine(label: '壳页地址', value: launchHost),
                const SizedBox(height: 8),
                _LaunchLine(label: 'manifest 地址', value: session.manifestUrl),
                const SizedBox(height: 8),
                _LaunchLine(label: '入口模式', value: session.entryMode),
                const SizedBox(height: 8),
                _LaunchLine(label: '缓存策略', value: session.cachePolicy),
                const SizedBox(height: 8),
                _LaunchLine(label: '主包版本', value: session.mainPackageVersion),
                const SizedBox(height: 8),
                _LaunchLine(label: '主包哈希', value: session.mainPackageHash),
                if (session.preloadAssets.isNotEmpty) ...[
                  const SizedBox(height: 8),
                  _LaunchLine(label: '预热资源', value: session.preloadAssets.join('、')),
                ],
                if (session.resource != null) ...[
                  const SizedBox(height: 8),
                  _LaunchLine(
                    label: '资源编号',
                    value: session.resource!.resourceId?.toString() ?? '未提供',
                  ),
                ],
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                  decoration: BoxDecoration(
                    color: scheme.tertiary.withValues(alpha: 0.1),
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    '资源清单',
                    style: Theme.of(context).textTheme.labelLarge,
                  ),
                ),
                const SizedBox(height: 10),
                Text('让资源状态有可见性', style: Theme.of(context).textTheme.titleLarge),
                const SizedBox(height: 12),
                if (manifest == null)
                  const Text('资源清单还在加载，壳页会先打开会话。')
                else ...[
                  _LaunchLine(label: '清单版本', value: manifest!.version),
                  const SizedBox(height: 8),
                  _LaunchLine(label: '清单地址', value: manifest!.manifestUrl),
                  const SizedBox(height: 8),
                  _LaunchLine(label: '壳页文件', value: manifest!.shell),
                  const SizedBox(height: 8),
                  _LaunchLine(label: '主包地址', value: manifest!.mainBundle.url),
                  const SizedBox(height: 8),
                  _LaunchLine(label: '主包哈希', value: manifest!.mainBundle.hash),
                  if (manifest!.preload.isNotEmpty) ...[
                    const SizedBox(height: 8),
                    _LaunchLine(label: '预加载', value: manifest!.preload.join('、')),
                  ],
                  if (manifest!.chunks.isNotEmpty) ...[
                    const SizedBox(height: 8),
                    _LaunchLine(
                      label: '分包',
                      value: manifest!.chunks
                          .map((chunk) => '${chunk.name}${chunk.critical ? "(主)" : ""}')
                          .join('、'),
                    ),
                  ],
                ],
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                  decoration: BoxDecoration(
                    color: scheme.primary.withValues(alpha: 0.1),
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    '启动顺序',
                    style: Theme.of(context).textTheme.labelLarge,
                  ),
                ),
                const SizedBox(height: 10),
                Text('把“先壳页后内容”讲清楚', style: Theme.of(context).textTheme.titleLarge),
                const SizedBox(height: 12),
                const _FlowRow(
                  index: '1',
                  title: '先进入壳页',
                  description: '壳页会先展示加载状态、版本和资源线索。',
                ),
                const SizedBox(height: 10),
                const _FlowRow(
                  index: '2',
                  title: '壳页拉取 manifest',
                  description: '游戏内部再决定主包、分包和预热资源。',
                ),
                const SizedBox(height: 10),
                const _FlowRow(
                  index: '3',
                  title: '进入运行态',
                  description: '在壳页里继续完成登录态、存档、支付和分享闭环。',
                ),
              ],
            ),
          ),
        ),
      ],
    );
  }
}

bool _isLoopbackAddress(String baseUrl) {
  return baseUrl.contains('127.0.0.1') || baseUrl.contains('localhost');
}

class _LaunchPill extends StatelessWidget {
  const _LaunchPill({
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
      side: BorderSide(color: Theme.of(context).colorScheme.outline),
      backgroundColor: Theme.of(context).colorScheme.surfaceContainerHighest,
      visualDensity: VisualDensity.compact,
    );
  }
}

class _LaunchLine extends StatelessWidget {
  const _LaunchLine({
    required this.label,
    required this.value,
  });

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        SizedBox(
          width: 96,
          child: Text(label, style: Theme.of(context).textTheme.labelLarge),
        ),
        Expanded(
          child: Text(value, style: Theme.of(context).textTheme.bodyMedium),
        ),
      ],
    );
  }
}

class _FlowRow extends StatelessWidget {
  const _FlowRow({
    required this.index,
    required this.title,
    required this.description,
  });

  final String index;
  final String title;
  final String description;

  @override
  Widget build(BuildContext context) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Container(
          width: 28,
          height: 28,
          decoration: BoxDecoration(
            color: Theme.of(context).colorScheme.primary.withValues(alpha: 0.16),
            shape: BoxShape.circle,
          ),
          alignment: Alignment.center,
          child: Text(index, style: Theme.of(context).textTheme.labelLarge),
        ),
        const SizedBox(width: 12),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(title, style: Theme.of(context).textTheme.titleMedium),
              const SizedBox(height: 4),
              Text(description, style: Theme.of(context).textTheme.bodyMedium),
            ],
          ),
        ),
      ],
    );
  }
}
