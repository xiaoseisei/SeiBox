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
  bool _isLoading = true;
  String? _errorMessage;

  String get _viewType => 'minibox-game-frame-${widget.session.sessionId}-$_reloadToken';

  @override
  void initState() {
    super.initState();
    _registerFrame();
  }

  void _registerFrame() {
    final viewType = _viewType;
    ui_web.platformViewRegistry.registerViewFactory(viewType, (int viewId) {
      final frame = html.IFrameElement()
        ..src = widget.session.shellUrl
        ..style.border = '0'
        ..style.width = '100%'
        ..style.height = '100%'
        ..setAttribute('allowfullscreen', 'true')
        ..setAttribute('allow', 'fullscreen')
        ..setAttribute('loading', 'eager');

      frame.onLoad.listen((event) {
        if (!mounted) {
          return;
        }
        setState(() {
          _isLoading = false;
          _errorMessage = null;
        });
      });

      frame.onError.listen((event) {
        if (!mounted) {
          return;
        }
        setState(() {
          _isLoading = false;
          _errorMessage = '壳页加载失败，请稍后重试。';
        });
      });

      return frame;
    });
  }

  void _reloadShell() {
    setState(() {
      _reloadToken += 1;
      _isLoading = true;
      _errorMessage = null;
    });
    _registerFrame();
  }

  void _openInNewTab() {
    html.window.open(widget.session.shellUrl, '_blank');
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;

    return Scaffold(
      appBar: AppBar(
        title: Text('壳页运行 ${widget.session.gameId}'),
        actions: [
          IconButton(
            tooltip: '重载壳页',
            onPressed: _reloadShell,
            icon: const Icon(Icons.refresh),
          ),
          IconButton(
            tooltip: '浏览器打开',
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
              '当前先加载壳页，再由壳页去拉 manifest。浏览器环境下会自动退化成 iframe 容器，不依赖原生 WebView。',
              style: Theme.of(context).textTheme.bodyMedium,
            ),
          ),
          Expanded(
            child: Stack(
              children: [
                HtmlElementView(viewType: _viewType),
                if (_isLoading)
                  const Align(
                    alignment: Alignment.topCenter,
                    child: LinearProgressIndicator(),
                  ),
                if (_errorMessage != null)
                  Positioned.fill(
                    child: Container(
                      color: scheme.surface.withValues(alpha: 0.94),
                      alignment: Alignment.center,
                      child: Padding(
                        padding: const EdgeInsets.all(24),
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            const Icon(Icons.broken_image_outlined, size: 44),
                            const SizedBox(height: 12),
                            Text(_errorMessage!, textAlign: TextAlign.center),
                            const SizedBox(height: 16),
                            FilledButton.icon(
                              onPressed: _reloadShell,
                              icon: const Icon(Icons.refresh),
                              label: const Text('重试加载'),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
