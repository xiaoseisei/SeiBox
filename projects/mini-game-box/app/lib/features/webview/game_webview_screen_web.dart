// ignore_for_file: deprecated_member_use, avoid_web_libraries_in_flutter

import 'dart:html' as html;
import 'dart:ui_web' as ui_web;

import 'package:flutter/material.dart';
import '../../core/models/launch_models.dart';

class GameWebViewScreen extends StatefulWidget {
  const GameWebViewScreen({super.key, required this.session});

  final LaunchSession session;

  @override
  State<GameWebViewScreen> createState() => _GameWebViewScreenState();
}

class _GameWebViewScreenState extends State<GameWebViewScreen> {
  int _reloadToken = 0;

  String get _viewType =>
      'minibox-game-frame-${widget.session.sessionId}-$_reloadToken';

  @override
  void initState() {
    super.initState();
    _registerFrame();
  }

  void _registerFrame() {
    final viewType = _viewType;
    ui_web.platformViewRegistry.registerViewFactory(viewType, (int viewId) {
      final frame = html.IFrameElement()
        ..src = widget.session.launchUrl
        ..style.border = '0'
        ..style.width = '100%'
        ..style.height = '100%'
        ..setAttribute('allowfullscreen', 'true')
        ..setAttribute('allow', 'fullscreen')
        ..setAttribute('loading', 'eager');
      return frame;
    });
  }

  void _reloadGame() {
    setState(() {
      _reloadToken += 1;
      _registerFrame();
    });
  }

  void _openInNewTab() {
    html.window.open(widget.session.launchUrl, '_blank');
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;

    return Scaffold(
      appBar: AppBar(
        title: Text('网页启动 ${widget.session.gameId}'),
        actions: [
          IconButton(
            tooltip: '刷新页面',
            onPressed: _reloadGame,
            icon: const Icon(Icons.refresh),
          ),
          IconButton(
            tooltip: '新标签页打开',
            onPressed: _openInNewTab,
            icon: const Icon(Icons.open_in_new),
          ),
        ],
      ),
      body: Column(
        children: [
          Container(
            width: double.infinity,
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
            decoration: BoxDecoration(
              color: scheme.surfaceContainerHighest,
              border: Border(
                bottom: BorderSide(color: scheme.outlineVariant),
              ),
            ),
            child: Text(
              '当前是网页模式，游戏将以嵌入式 H5 的方式启动；H5 页面会自动走浏览器 mock bridge，保存、分享和背包功能仍可使用。',
              style: Theme.of(context).textTheme.bodyMedium,
            ),
          ),
          Expanded(
            child: HtmlElementView(viewType: _viewType),
          ),
        ],
      ),
    );
  }
}
