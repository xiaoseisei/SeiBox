import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/repository/data_providers.dart';
import '../home/game_detail_screen.dart';

class LibraryScreen extends ConsumerWidget {
  const LibraryScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profileAsync = ref.watch(profileProvider);

    return Scaffold(
      appBar: AppBar(title: const Text('游戏库')),
      body: profileAsync.when(
        data: (profile) => ListView(
          padding: const EdgeInsets.all(16),
          children: [
            Card(
              child: ListTile(
                leading: const Icon(Icons.collections_bookmark),
                title: const Text('最近游玩'),
                subtitle: Text('你最近打开过 ${profile.recentGames.length} 款游戏'),
              ),
            ),
            const SizedBox(height: 12),
            Text('最近游玩', style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 12),
            for (final game in profile.recentGames)
              Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: Card(
                  child: InkWell(
                    borderRadius: BorderRadius.circular(8),
                    onTap: () {
                      Navigator.of(context).push(
                        MaterialPageRoute(
                          builder: (_) => GameDetailScreen(gameId: game.gameId),
                        ),
                      );
                    },
                    child: ListTile(
                      leading: const Icon(Icons.sports_esports),
                      title: Text(game.gameName),
                      subtitle: Text('上次游玩：${game.lastPlayedAt}'),
                      trailing: const Icon(Icons.play_arrow),
                    ),
                  ),
                ),
              ),
            const SizedBox(height: 12),
            Text('存档入口', style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 8),
            Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Text(
                  '后续这里会接入本地存档列表、继续游玩和设备切换记录。',
                  style: Theme.of(context).textTheme.bodyMedium,
                ),
              ),
            ),
          ],
        ),
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, stackTrace) => Center(child: Text('游戏库加载失败：$error')),
      ),
    );
  }
}
