import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:webview_flutter/webview_flutter.dart';

import '../../core/models/commerce_models.dart';
import '../../core/models/launch_models.dart';
import '../../core/repository/providers.dart';
import '../launcher/payment_result_screen.dart';
import 'game_bridge_controller.dart';

class GameWebViewScreen extends ConsumerStatefulWidget {
  const GameWebViewScreen({super.key, required this.session});

  final LaunchSession session;

  @override
  ConsumerState<GameWebViewScreen> createState() => _GameWebViewScreenState();
}

class _GameWebViewScreenState extends ConsumerState<GameWebViewScreen> {
  late final WebViewController _controller;
  late final GameBridgeController _bridgeController;
  var _isLoading = true;

  @override
  void initState() {
    super.initState();
    _bridgeController = GameBridgeController(
      session: widget.session,
      repository: ref.read(miniBoxRepositoryProvider),
      tokenProvider: () => ref.read(authSessionProvider.notifier).ensureToken(),
      onStatus: _showStatus,
      onSaveConflict: _promptSaveConflict,
      onPaymentResult: _openPaymentResult,
    );
    _controller = WebViewController()
      ..setJavaScriptMode(JavaScriptMode.unrestricted)
      ..addJavaScriptChannel(
        'MiniBoxBridge',
        onMessageReceived: (message) {
          _bridgeController.handleMessage(message, _controller);
        },
      )
      ..setNavigationDelegate(
        NavigationDelegate(
          onPageStarted: (url) {
            if (mounted) {
              setState(() => _isLoading = true);
            }
          },
          onPageFinished: (url) {
            if (mounted) {
              setState(() => _isLoading = false);
            }
          },
          onWebResourceError: (error) {
            if (mounted) {
              setState(() => _isLoading = false);
            }
            _showStatus('游戏页面加载失败：${error.description}');
          },
        ),
      )
      ..loadRequest(Uri.parse(widget.session.launchUrl));
  }

  void _showStatus(String message) {
    if (!mounted) {
      return;
    }
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
  }

  Future<bool> _promptSaveConflict(
    SaveSnapshot latest,
    String pendingPayload,
  ) async {
    if (!mounted) {
      return false;
    }

    final shouldOverwrite =
        await showDialog<bool>(
          context: context,
          builder: (dialogContext) {
            return AlertDialog(
              title: const Text('检测到云存档更新'),
              content: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('服务器上已有更高版本的存档，版本 ${latest.saveVersion}。'),
                  const SizedBox(height: 8),
                  Text(
                    '如果继续保存，当前进度会覆盖云端最新版本。',
                    style: Theme.of(dialogContext).textTheme.bodyMedium,
                  ),
                  const SizedBox(height: 12),
                  Text(
                    '当前提交内容预览：',
                    style: Theme.of(dialogContext).textTheme.labelLarge,
                  ),
                  const SizedBox(height: 4),
                  Text(
                    pendingPayload.length > 180
                        ? '${pendingPayload.substring(0, 180)}...'
                        : pendingPayload,
                    style: Theme.of(dialogContext).textTheme.bodySmall,
                  ),
                ],
              ),
              actions: [
                TextButton(
                  onPressed: () => Navigator.of(dialogContext).pop(false),
                  child: const Text('保留云端'),
                ),
                FilledButton(
                  onPressed: () => Navigator.of(dialogContext).pop(true),
                  child: const Text('覆盖我的进度'),
                ),
              ],
            );
          },
        ) ??
        false;

    _showStatus(
      shouldOverwrite ? '已选择覆盖最新云存档。' : '已放弃本次覆盖，保留云端版本。',
    );

    return shouldOverwrite;
  }

  void _openPaymentResult(PaymentResult result) {
    if (!mounted) {
      return;
    }

    Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => PaymentResultScreen(
          result: result,
          gameName: widget.session.gameId == 2 ? '星际守望' : '像素冒险',
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: Text('游戏运行中 ${widget.session.gameId}'),
        actions: [
          IconButton(
            tooltip: '刷新',
            onPressed: () => _controller.reload(),
            icon: const Icon(Icons.refresh),
          ),
        ],
      ),
      body: Stack(
        children: [
          WebViewWidget(controller: _controller),
          if (_isLoading)
            const Align(
              alignment: Alignment.topCenter,
              child: LinearProgressIndicator(),
            ),
        ],
      ),
    );
  }
}
