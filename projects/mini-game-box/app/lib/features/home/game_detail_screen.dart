import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/config/app_config.dart';
import '../../core/models/game_models.dart';
import '../../core/repository/data_providers.dart';
import '../launcher/launcher_screen.dart';

class GameDetailScreen extends ConsumerWidget {
  const GameDetailScreen({super.key, required this.gameId});

  final int gameId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final pageAsync = ref.watch(gameDetailPageProvider(gameId));

    return Scaffold(
      appBar: AppBar(
        title: const Text('游戏详情'),
        actions: [
          IconButton(
            tooltip: '刷新详情',
            onPressed: () => ref.invalidate(gameDetailPageProvider(gameId)),
            icon: const Icon(Icons.refresh),
          ),
        ],
      ),
      body: pageAsync.when(
        data: (page) => ListView(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
          children: [
            _HeroPanel(page: page),
            const SizedBox(height: 12),
            _LaunchPanel(
              page: page,
              onLaunch: () => _openLauncher(context, page.detail.id, page.detail.name),
              onContinue: page.recentGame == null
                  ? null
                  : () => _openLauncher(context, page.detail.id, page.detail.name),
            ),
            const SizedBox(height: 12),
            _LaunchFlowPanel(
              page: page,
              onLaunch: () => _openLauncher(context, page.detail.id, page.detail.name),
            ),
            const SizedBox(height: 12),
            _DetailsPanel(page: page),
            const SizedBox(height: 12),
            _RecentPlayPanel(page: page),
            const SizedBox(height: 12),
            _ScreenshotPanel(screenshots: page.detail.screenshots),
            const SizedBox(height: 12),
            _RecommendationPanel(
              recommendations: page.recommendations,
              onTapGame: (game) {
                Navigator.of(context).push(
                  MaterialPageRoute(
                    builder: (_) => GameDetailScreen(gameId: game.id),
                  ),
                );
              },
            ),
          ],
        ),
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, stackTrace) => Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                const Icon(Icons.error_outline, size: 40),
                const SizedBox(height: 12),
                Text('详情加载失败：$error', textAlign: TextAlign.center),
                const SizedBox(height: 12),
                FilledButton(
                  onPressed: () => ref.invalidate(gameDetailPageProvider(gameId)),
                  child: const Text('重试'),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  void _openLauncher(BuildContext context, int gameId, String gameName) {
    Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => LauncherScreen(
          gameId: gameId,
          gameName: gameName,
        ),
      ),
    );
  }
}

class _HeroPanel extends StatelessWidget {
  const _HeroPanel({required this.page});

  final GameDetailPageBundle page;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final summary = page.summary;
    final coverUrl = _resolveCoverUrl(summary?.coverUrl ?? '');

    return Container(
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(28),
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [
            scheme.surfaceContainerHighest.withValues(alpha: 0.96),
            scheme.surface,
          ],
        ),
        border: Border.all(color: scheme.outlineVariant),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.18),
            blurRadius: 24,
            offset: const Offset(0, 10),
          ),
        ],
      ),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            ClipRRect(
              borderRadius: BorderRadius.circular(20),
              child: SizedBox(
                height: 180,
                width: double.infinity,
                child: Stack(
                  fit: StackFit.expand,
                  children: [
                    if (coverUrl != null)
                      Image.network(
                        coverUrl,
                        fit: BoxFit.cover,
                        errorBuilder: (_, __, ___) => _CoverFallback(title: page.detail.name),
                      )
                    else
                      _CoverFallback(title: page.detail.name),
                    Container(
                      decoration: BoxDecoration(
                        gradient: LinearGradient(
                          begin: Alignment.bottomCenter,
                          end: Alignment.topCenter,
                          colors: [
                            Colors.black.withValues(alpha: 0.7),
                            Colors.transparent,
                          ],
                        ),
                      ),
                    ),
                    Positioned(
                      left: 14,
                      right: 14,
                      bottom: 14,
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          if (page.sectionTitle != null)
                            Text(
                              page.sectionTitle!,
                              style: Theme.of(context).textTheme.labelLarge?.copyWith(
                                    color: scheme.primary,
                                  ),
                            ),
                          const SizedBox(height: 4),
                          Text(
                            page.detail.name,
                            style: Theme.of(context).textTheme.headlineSmall?.copyWith(
                                  color: Colors.white,
                                ),
                          ),
                          const SizedBox(height: 4),
                          Text(
                            summary?.description ?? page.detail.description,
                            maxLines: 2,
                            overflow: TextOverflow.ellipsis,
                            style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                                  color: Colors.white.withValues(alpha: 0.88),
                                ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 16),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                _InfoChip(
                  label: summary == null ? '暂无评分' : '评分 ${summary.score.toStringAsFixed(1)}',
                  icon: Icons.star_rounded,
                ),
                _InfoChip(
                  label: page.sectionTitle == null ? '默认推荐区' : page.sectionTitle!,
                  icon: Icons.sell_outlined,
                ),
                _InfoChip(
                  label: page.recentGame == null ? '暂无最近游玩' : '最近游玩 ${page.recentGame!.lastPlayedAt}',
                  icon: Icons.history,
                ),
                _InfoChip(
                  label: page.detail.supportsInstantLaunch ? '即开即玩' : '待下载启动',
                  icon: Icons.cloud_outlined,
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _LaunchPanel extends StatelessWidget {
  const _LaunchPanel({
    required this.page,
    required this.onLaunch,
    required this.onContinue,
  });

  final GameDetailPageBundle page;
  final VoidCallback onLaunch;
  final VoidCallback? onContinue;

  @override
  Widget build(BuildContext context) {
    final recentGame = page.recentGame;
    final hasRecentGame = recentGame != null;
    final scheme = Theme.of(context).colorScheme;

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
              decoration: BoxDecoration(
                color: scheme.primary.withValues(alpha: 0.12),
                borderRadius: BorderRadius.circular(999),
              ),
              child: Text(
                '启动入口',
                style: Theme.of(context).textTheme.labelLarge,
              ),
            ),
            const SizedBox(height: 10),
            Text('先看详情，再进入启动页', style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 8),
            Text(
              '启动页会把会话信息、资源状态和 WebView 入口交代清楚，用户点下去前就知道接下来会发生什么。',
              style: Theme.of(context).textTheme.bodyMedium,
            ),
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: FilledButton.icon(
                    onPressed: onLaunch,
                    icon: const Icon(Icons.play_arrow),
                    label: const Text('启动游戏'),
                  ),
                ),
                if (onContinue != null) ...[
                  const SizedBox(width: 12),
                  Expanded(
                    child: OutlinedButton.icon(
                      onPressed: onContinue,
                      icon: const Icon(Icons.history),
                      label: const Text('继续上次进度'),
                    ),
                  ),
                ],
              ],
            ),
            if (hasRecentGame) ...[
              const SizedBox(height: 12),
              Text(
                '最近一次打开：${recentGame.lastPlayedAt}',
                style: Theme.of(context).textTheme.bodySmall,
              ),
            ] else ...[
              const SizedBox(height: 12),
              Text(
                '当前还没有最近记录，启动后这里会变成继续入口。',
                style: Theme.of(context).textTheme.bodySmall,
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _LaunchFlowPanel extends StatelessWidget {
  const _LaunchFlowPanel({
    required this.page,
    required this.onLaunch,
  });

  final GameDetailPageBundle page;
  final VoidCallback onLaunch;

  @override
  Widget build(BuildContext context) {
    final launchUri = Uri.tryParse(page.detail.shellUrl);
    final hostText = launchUri?.host.isNotEmpty == true ? launchUri!.host : page.detail.shellUrl;
    final scheme = Theme.of(context).colorScheme;

    return Card(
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
                '启动链路',
                style: Theme.of(context).textTheme.labelLarge,
              ),
            ),
            const SizedBox(height: 10),
            Text('把“看见游戏 -> 进入游戏”讲清楚', style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 12),
            _FlowStep(
              index: '1',
              title: '查看详情',
              description: '先确认游戏介绍、标签和最近进度。',
            ),
            const SizedBox(height: 10),
            _FlowStep(
              index: '2',
              title: '准备会话',
              description: '启动器会向后端请求 shellUrl、manifestUrl、sessionId 和资源信息。',
            ),
            const SizedBox(height: 10),
            _FlowStep(
              index: '3',
              title: '打开 WebView',
              description: '进入 H5 游戏页后，Bridge 会接管登录、存档和内购回调。',
            ),
            const SizedBox(height: 12),
            Container(
              width: double.infinity,
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: scheme.surfaceContainerHighest.withValues(alpha: 0.92),
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: scheme.outlineVariant),
              ),
              child: Text('目标地址：$hostText'),
            ),
            const SizedBox(height: 12),
            SizedBox(
              width: double.infinity,
              child: OutlinedButton.icon(
                onPressed: onLaunch,
                icon: const Icon(Icons.launch),
                label: const Text('进入启动页'),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _DetailsPanel extends StatelessWidget {
  const _DetailsPanel({required this.page});

  final GameDetailPageBundle page;

  @override
  Widget build(BuildContext context) {
    final summary = page.summary;
    final tags = page.detail.tags.isNotEmpty ? page.detail.tags : summary?.tags ?? const <String>[];
    final scheme = Theme.of(context).colorScheme;

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
              decoration: BoxDecoration(
                color: scheme.primary.withValues(alpha: 0.09),
                borderRadius: BorderRadius.circular(999),
              ),
              child: Text(
                '游戏介绍',
                style: Theme.of(context).textTheme.labelLarge,
              ),
            ),
            const SizedBox(height: 10),
            Text('信息层级保持清楚，别只堆字段', style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 8),
            Text(page.detail.description, style: Theme.of(context).textTheme.bodyMedium),
            const SizedBox(height: 12),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: tags.map((tag) => Chip(label: Text(tag))).toList(),
            ),
            const SizedBox(height: 12),
            _DetailRow(
              icon: Icons.link_outlined,
              label: '启动地址',
              value: page.detail.shellUrl,
            ),
            const SizedBox(height: 8),
            _DetailRow(
              icon: Icons.description_outlined,
              label: 'manifest 地址',
              value: page.detail.manifestUrl,
            ),
            const SizedBox(height: 8),
            _DetailRow(
              icon: Icons.bolt_outlined,
              label: '入口模式',
              value: page.detail.startupStyle,
            ),
            const SizedBox(height: 8),
            _DetailRow(
              icon: Icons.category_outlined,
              label: '推荐来源',
              value: page.sectionTitle ?? '默认推荐区',
            ),
          ],
        ),
      ),
    );
  }
}

class _RecentPlayPanel extends StatelessWidget {
  const _RecentPlayPanel({required this.page});

  final GameDetailPageBundle page;

  @override
  Widget build(BuildContext context) {
    final recentGame = page.recentGame;
    if (recentGame == null) {
      return Card(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('最近玩过', style: Theme.of(context).textTheme.titleLarge),
              const SizedBox(height: 8),
              Text('当前账号还没有这款游戏的最近记录。', style: Theme.of(context).textTheme.bodyMedium),
            ],
          ),
        ),
      );
    }

    return Card(
      child: ListTile(
        leading: const CircleAvatar(child: Icon(Icons.history)),
        title: const Text('最近玩过'),
        subtitle: Text('上次打开时间：${recentGame.lastPlayedAt}'),
        trailing: const Icon(Icons.chevron_right),
      ),
    );
  }
}

class _ScreenshotPanel extends StatelessWidget {
  const _ScreenshotPanel({required this.screenshots});

  final List<String> screenshots;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text('游戏截图', style: Theme.of(context).textTheme.titleLarge),
        const SizedBox(height: 12),
        SizedBox(
          height: 130,
          child: ListView.separated(
            scrollDirection: Axis.horizontal,
            itemCount: screenshots.isEmpty ? 3 : screenshots.length,
            separatorBuilder: (_, __) => const SizedBox(width: 12),
            itemBuilder: (context, index) {
              final label = screenshots.isEmpty ? '截图 ${index + 1}' : screenshots[index];
              return Container(
                width: 200,
                decoration: BoxDecoration(
                  color: Theme.of(context).colorScheme.surfaceContainerHighest,
                  borderRadius: BorderRadius.circular(16),
                  border: Border.all(color: Theme.of(context).colorScheme.outline),
                ),
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Align(
                        alignment: Alignment.topRight,
                        child: Chip(
                          label: Text('预览 ${index + 1}'),
                          visualDensity: VisualDensity.compact,
                        ),
                      ),
                      Text(label, style: Theme.of(context).textTheme.bodyMedium),
                    ],
                  ),
                ),
              );
            },
          ),
        ),
      ],
    );
  }
}

class _RecommendationPanel extends StatelessWidget {
  const _RecommendationPanel({
    required this.recommendations,
    required this.onTapGame,
  });

  final List<GameSummary> recommendations;
  final ValueChanged<GameSummary> onTapGame;

  @override
  Widget build(BuildContext context) {
    if (recommendations.isEmpty) {
      return const SizedBox.shrink();
    }
    final scheme = Theme.of(context).colorScheme;

    return Card(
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
                '同类推荐',
                style: Theme.of(context).textTheme.labelLarge,
              ),
            ),
            const SizedBox(height: 10),
            Text('让详情页不只是说明页', style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 12),
            SizedBox(
              height: 156,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                itemCount: recommendations.length,
                separatorBuilder: (_, __) => const SizedBox(width: 12),
                itemBuilder: (context, index) {
                  final game = recommendations[index];
                  return SizedBox(
                    width: 200,
                    child: InkWell(
                      borderRadius: BorderRadius.circular(16),
                      onTap: () => onTapGame(game),
                      child: Card(
                        margin: EdgeInsets.zero,
                        child: Padding(
                          padding: const EdgeInsets.all(12),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                game.name,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: Theme.of(context).textTheme.titleMedium,
                              ),
                              const SizedBox(height: 6),
                              Text(
                                game.description,
                                maxLines: 2,
                                overflow: TextOverflow.ellipsis,
                                style: Theme.of(context).textTheme.bodySmall,
                              ),
                              const Spacer(),
                              Text(
                                '评分 ${game.score.toStringAsFixed(1)}',
                                style: Theme.of(context).textTheme.labelMedium,
                              ),
                              const SizedBox(height: 8),
                              Wrap(
                                spacing: 6,
                                runSpacing: 6,
                                children: game.tags
                                    .take(2)
                                    .map((tag) => Chip(
                                          label: Text(tag),
                                          visualDensity: VisualDensity.compact,
                                        ))
                                    .toList(),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  );
                },
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _FlowStep extends StatelessWidget {
  const _FlowStep({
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
            color: Theme.of(context).colorScheme.primary.withValues(alpha: 0.18),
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

class _DetailRow extends StatelessWidget {
  const _DetailRow({
    required this.icon,
    required this.label,
    required this.value,
  });

  final IconData icon;
  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(icon, size: 18),
        const SizedBox(width: 8),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(label, style: textTheme.labelLarge),
              const SizedBox(height: 2),
              Text(value, style: textTheme.bodyMedium),
            ],
          ),
        ),
      ],
    );
  }
}

class _InfoChip extends StatelessWidget {
  const _InfoChip({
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

class _CoverFallback extends StatelessWidget {
  const _CoverFallback({required this.title});

  final String title;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      color: scheme.surfaceContainerHighest,
      alignment: Alignment.center,
      child: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          Icon(Icons.sports_esports, size: 50, color: scheme.primary),
          const SizedBox(height: 8),
          Text(
            title,
            style: Theme.of(context).textTheme.titleMedium,
            textAlign: TextAlign.center,
          ),
        ],
      ),
    );
  }
}

String? _resolveCoverUrl(String? coverUrl) {
  if (coverUrl == null || coverUrl.isEmpty) {
    return null;
  }
  final uri = Uri.parse(coverUrl);
  if (uri.hasScheme) {
    return coverUrl;
  }
  return Uri.parse(AppConfig.apiBaseUrl).resolve(coverUrl).toString();
}
