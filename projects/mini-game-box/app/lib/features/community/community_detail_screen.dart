import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/repository/data_providers.dart';
import '../../core/repository/providers.dart';

class CommunityDetailScreen extends ConsumerStatefulWidget {
  const CommunityDetailScreen({super.key, required this.postId});

  final int postId;

  @override
  ConsumerState<CommunityDetailScreen> createState() => _CommunityDetailScreenState();
}

class _CommunityDetailScreenState extends ConsumerState<CommunityDetailScreen> {
  final TextEditingController _commentController = TextEditingController();

  @override
  void dispose() {
    _commentController.dispose();
    super.dispose();
  }

  Future<void> _submitComment(BuildContext context) async {
    final text = _commentController.text.trim();
    if (text.isEmpty) {
      return;
    }
    try {
      await ref.read(miniBoxRepositoryProvider).addComment(
            postId: widget.postId,
            authorName: 'SeiBox Player',
            content: text,
          );
      _commentController.clear();
      ref.invalidate(communityDetailProvider(widget.postId));
    } catch (error) {
      if (!context.mounted) {
        return;
      }
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('评论发送失败：$error')),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final postAsync = ref.watch(communityDetailProvider(widget.postId));

    return Scaffold(
      appBar: AppBar(title: const Text('帖子详情')),
      body: postAsync.when(
        data: (post) => ListView(
          padding: const EdgeInsets.all(16),
          children: [
            Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(post.authorName, style: Theme.of(context).textTheme.titleLarge),
                    const SizedBox(height: 8),
                    Text(post.content, style: Theme.of(context).textTheme.bodyMedium),
                    const SizedBox(height: 12),
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: post.tags.map((tag) => Chip(label: Text(tag))).toList(),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 16),
            Text('评论 ${post.commentCount}', style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 12),
            for (final comment in post.comments)
              Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: Card(
                  child: ListTile(
                    title: Text(comment.authorName),
                    subtitle: Text(comment.content),
                    trailing: Text(comment.createdAt),
                  ),
                ),
              ),
            const SizedBox(height: 8),
            TextField(
              controller: _commentController,
              minLines: 2,
              maxLines: 4,
              decoration: const InputDecoration(
                hintText: '写下你的评论',
              ),
            ),
            const SizedBox(height: 12),
            FilledButton.icon(
              onPressed: () {
                unawaited(_submitComment(context));
              },
              icon: const Icon(Icons.send),
              label: const Text('发送评论'),
            ),
          ],
        ),
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (error, stackTrace) => Center(child: Text('详情加载失败：$error')),
      ),
    );
  }
}
