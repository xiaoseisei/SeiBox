import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/models/community_models.dart';
import '../../core/repository/data_providers.dart';
import 'community_detail_screen.dart';

class CommunityScreen extends ConsumerWidget {
  const CommunityScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final feedAsync = ref.watch(communityFeedProvider);

    return Scaffold(
      appBar: AppBar(
        title: const Text('社区'),
        actions: [
          IconButton(
            tooltip: '发帖',
            onPressed: () {
              ScaffoldMessenger.of(context).showSnackBar(
                const SnackBar(content: Text('发帖入口后续开放，目前先完善浏览和评论闭环。')),
              );
            },
            icon: const Icon(Icons.add_comment_outlined),
          ),
        ],
      ),
      body: feedAsync.when(
        data: (feed) => ListView.separated(
          padding: const EdgeInsets.all(16),
          itemCount: feed.posts.length + 1,
          separatorBuilder: (_, __) => const SizedBox(height: 12),
          itemBuilder: (context, index) {
            if (index == 0) {
              return _CommunityBanner();
            }
            final post = feed.posts[index - 1];
            return _CommunityPostCard(
              post: post,
              onTap: () {
                Navigator.of(context).push(
                  MaterialPageRoute(
                    builder: (_) => CommunityDetailScreen(postId: post.id),
                  ),
                );
              },
            );
          },
        ),
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, stackTrace) => Center(child: Text('社区加载失败：$error')),
      ),
    );
  }
}

class _CommunityBanner extends StatelessWidget {
  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('小黑盒式信息流', style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 8),
            Text(
              '帖子可以带游戏标签，也可以是普通闲聊。这里先把刷帖感和评论闭环做出来。',
              style: Theme.of(context).textTheme.bodyMedium,
            ),
          ],
        ),
      ),
    );
  }
}

class _CommunityPostCard extends StatelessWidget {
  const _CommunityPostCard({
    required this.post,
    required this.onTap,
  });

  final CommunityPostSummary post;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;

    return InkWell(
      borderRadius: BorderRadius.circular(8),
      onTap: onTap,
      child: Card(
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  CircleAvatar(
                    radius: 18,
                    backgroundColor: scheme.surfaceContainerHighest,
                    child: Text(post.authorName.isNotEmpty ? post.authorName.substring(0, 1) : '?'),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(post.authorName, style: Theme.of(context).textTheme.titleMedium),
                        Text(post.createdAt, style: Theme.of(context).textTheme.bodySmall),
                      ],
                    ),
                  ),
                  if (post.gameName != null)
                    Chip(
                      label: Text(post.gameName!),
                      side: BorderSide(color: scheme.outline),
                    ),
                ],
              ),
              const SizedBox(height: 12),
              Text(post.content, style: Theme.of(context).textTheme.bodyMedium),
              const SizedBox(height: 12),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: post.tags
                    .map(
                      (tag) => Chip(
                        label: Text(tag),
                        visualDensity: VisualDensity.compact,
                        side: BorderSide(color: scheme.outline),
                        backgroundColor: scheme.surfaceContainerHighest,
                      ),
                    )
                    .toList(),
              ),
              const SizedBox(height: 10),
              Row(
                children: [
                  Icon(Icons.favorite_border, size: 18, color: scheme.onSurfaceVariant),
                  const SizedBox(width: 4),
                  Text('${post.likeCount}'),
                  const SizedBox(width: 16),
                  Icon(Icons.mode_comment_outlined, size: 18, color: scheme.onSurfaceVariant),
                  const SizedBox(width: 4),
                  Text('${post.commentCount}'),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}
