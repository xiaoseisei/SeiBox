import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:webview_flutter/webview_flutter.dart';

import '../../core/models/commerce_models.dart';
import '../../core/models/launch_models.dart';
import '../../core/repository/mini_box_repository.dart';

class GameBridgeController {
  GameBridgeController({
    required this.session,
    required this.repository,
    required this.tokenProvider,
    required this.onStatus,
    required this.onSaveConflict,
    required this.onPaymentResult,
  });

  final LaunchSession session;
  final MiniBoxRepository repository;
  final Future<String> Function() tokenProvider;
  final void Function(String message) onStatus;
  final Future<bool> Function(SaveSnapshot latest, String pendingPayload)
  onSaveConflict;
  final void Function(PaymentResult result) onPaymentResult;

  final Map<int, List<Map<String, dynamic>>> _inventoryByGame = {};

  Future<void> handleMessage(
    JavaScriptMessage message,
    WebViewController webViewController,
  ) async {
    final request = _decodeRequest(message.message);
    if (request == null) {
      return;
    }

    try {
      final data = await _dispatch(request);
      await _complete(
        webViewController,
        requestId: request.requestId,
        success: true,
        data: data,
      );
    } catch (error) {
      await _complete(
        webViewController,
        requestId: request.requestId,
        success: false,
        error: _normalizeError(error),
      );
    }
  }

  _BridgeRequest? _decodeRequest(String rawMessage) {
    try {
      final json = jsonDecode(rawMessage);
      if (json is! Map<String, dynamic>) {
        return null;
      }
      return _BridgeRequest.fromJson(json);
    } catch (_) {
      onStatus('收到无法解析的 Bridge 消息');
      return null;
    }
  }

  Future<Object?> _dispatch(_BridgeRequest request) async {
    final args = request.args;
    switch (request.method) {
      case 'getToken':
        final token = await tokenProvider();
        return token.isNotEmpty ? token : 'demo-token-${session.sessionId}';
      case 'loadProgress':
        return _loadProgress(_readGameId(args));
      case 'saveProgress':
        return _saveProgress(
          gameId: _readGameId(args),
          payload: args.length > 1 ? args[1] : null,
        );
      case 'createPurchaseOrder':
        return _createPurchaseOrder(
          gameId: _readGameId(args),
          skuId: args.length > 1 ? args[1].toString() : 'default',
        );
      case 'pay':
        return _pay(args.isEmpty ? '' : args.first.toString());
      case 'deliver':
        return _deliver(args.isEmpty ? '' : args.first.toString());
      case 'getInventory':
        return _inventoryByGame[_readGameId(args)] ?? const [];
      case 'addToInventory':
        return _addToInventory(
          gameId: _readGameId(args),
          item: args.length > 1 ? args[1] : null,
        );
      case 'shareToCommunity':
        onStatus('已接收 H5 分享请求，后续可接入发帖接口');
        return true;
      default:
        throw UnsupportedError('Unsupported bridge method: ${request.method}');
    }
  }

  Future<Object?> _loadProgress(int gameId) async {
    final snapshot = await repository.loadSave(gameId);
    final payload = snapshot?.payload;
    if (payload == null || payload.isEmpty) {
      return null;
    }

    // H5 游戏侧希望拿到对象；如果历史存档不是 JSON，则原样返回，方便排查。
    try {
      return jsonDecode(payload);
    } catch (_) {
      return payload;
    }
  }

  Future<Map<String, dynamic>> _saveProgress({
    required int gameId,
    required Object? payload,
  }) async {
    final payloadJson = payload is String
        ? payload
        : jsonEncode(payload ?? <String, dynamic>{});
    try {
      final snapshot = await repository.saveProgress(
        gameId: gameId,
        payload: payloadJson,
      );
      onStatus('游戏 $gameId 存档已保存，版本 ${snapshot.saveVersion}');
      return {'success': true, 'version': snapshot.saveVersion};
    } on SaveConflictException catch (error) {
      final shouldOverwrite = await onSaveConflict(error.latest, payloadJson);
      if (shouldOverwrite) {
        final snapshot = await repository.saveProgress(
          gameId: gameId,
          payload: payloadJson,
          saveVersion: error.latest.saveVersion + 1,
        );
        onStatus('已按你的选择覆盖最新云存档，版本 ${snapshot.saveVersion}');
        return {
          'success': true,
          'version': snapshot.saveVersion,
          'resolvedConflict': true,
        };
      }
      rethrow;
    }
  }

  Future<String> _createPurchaseOrder({
    required int gameId,
    required String skuId,
  }) async {
    final order = await repository.createPurchaseOrder(
      gameId: gameId,
      skuId: skuId,
    );
    onStatus('订单已创建：${order.orderNo}');
    return order.orderNo;
  }

  Future<bool> _pay(String orderNo) async {
    try {
      final order = await repository.payPurchaseOrder(orderNo);
      final paid = order.status == 'PAID';
      final result = PaymentResult(
        orderNo: order.orderNo,
        success: paid,
        status: order.status,
        amountFen: order.amountFen,
        message: paid ? '支付成功' : '支付未完成',
      );
      onPaymentResult(result);
      onStatus(paid ? '订单支付成功：$orderNo' : '订单未完成：${order.status}');
      return paid;
    } on PurchasePaymentException catch (error) {
      onPaymentResult(
        PaymentResult(
          orderNo: error.orderNo,
          success: false,
          status: error.code,
          amountFen: null,
          message: error.message,
        ),
      );
      rethrow;
    }
  }

  Map<String, dynamic> _deliver(String orderNo) {
    final delivered = {
      'delivered': true,
      'orderNo': orderNo,
      'deliveredAt': DateTime.now().toIso8601String(),
    };
    onStatus('订单已发货：$orderNo');
    return delivered;
  }

  List<Map<String, dynamic>> _addToInventory({
    required int gameId,
    required Object? item,
  }) {
    final inventory = _inventoryByGame.putIfAbsent(gameId, () => []);
    final parsed = _normalizeMap(item);
    inventory.add({...parsed, 'obtainedAt': DateTime.now().toIso8601String()});
    onStatus('游戏 $gameId 库存已更新');
    return List.unmodifiable(inventory);
  }

  int _readGameId(List<dynamic> args) {
    if (args.isEmpty) {
      return session.gameId;
    }
    final first = args.first;
    if (first is num) {
      return first.toInt();
    }
    return int.tryParse(first.toString()) ?? session.gameId;
  }

  Map<String, dynamic> _normalizeMap(Object? value) {
    if (value is Map<String, dynamic>) {
      return value;
    }
    if (value is Map) {
      return value.map((key, item) => MapEntry(key.toString(), item));
    }
    if (value is String && value.isNotEmpty) {
      final decoded = jsonDecode(value);
      if (decoded is Map<String, dynamic>) {
        return decoded;
      }
      if (decoded is Map) {
        return decoded.map((key, item) => MapEntry(key.toString(), item));
      }
    }
    return {};
  }

  Map<String, dynamic> _normalizeError(Object error) {
    if (error is SaveConflictException) {
      return {
        'code': 'SAVE_VERSION_CONFLICT',
        'message': '检测到较新的云存档',
        'retryable': true,
        'latest': {
          'gameId': error.latest.gameId,
          'saveVersion': error.latest.saveVersion,
          'payload': error.latest.payload,
        },
        'pendingPayload': error.pendingPayload,
      };
    }
    if (error is PurchasePaymentException) {
      return {
        'code': error.code,
        'message': error.message,
        'retryable': true,
        'orderNo': error.orderNo,
      };
    }
    if (error is DioException) {
      final responseData = error.response?.data;
      if (responseData is Map<String, dynamic>) {
        final nestedError = responseData['error'];
        if (nestedError is Map<String, dynamic>) {
          return {
            'code': nestedError['code']?.toString() ?? 'BRIDGE_CALL_FAILED',
            'message':
                nestedError['message']?.toString() ??
                error.message ??
                error.toString(),
            'retryable': nestedError['retryable'] is bool
                ? nestedError['retryable']
                : true,
            if (responseData['latest'] != null)
              'latest': responseData['latest'],
          };
        }
        return {
          'code': responseData['code']?.toString() ?? 'BRIDGE_CALL_FAILED',
          'message':
              responseData['message']?.toString() ??
              error.message ??
              error.toString(),
          'retryable': true,
        };
      }
    }

    return {
      'code': 'BRIDGE_CALL_FAILED',
      'message': error.toString(),
      'retryable': true,
    };
  }

  Future<void> _complete(
    WebViewController controller, {
    required String requestId,
    required bool success,
    Object? data,
    Map<String, dynamic>? error,
  }) {
    final payload = jsonEncode({
      'requestId': requestId,
      'success': success,
      if (success) 'data': data,
      if (!success) 'error': error,
    });

    // The shared H5 bridge owns Promise resolution. Flutter only feeds back a
    // plain JSON payload, keeping browser mock mode and WebView mode aligned.
    return controller.runJavaScript(
      'window.GameBoxBridgeNativeComplete && window.GameBoxBridgeNativeComplete($payload);',
    );
  }
}

class _BridgeRequest {
  const _BridgeRequest({
    required this.requestId,
    required this.method,
    required this.args,
  });

  factory _BridgeRequest.fromJson(Map<String, dynamic> json) {
    return _BridgeRequest(
      requestId: json['requestId'] as String? ?? '',
      method: json['method'] as String? ?? '',
      args: json['args'] is List<dynamic>
          ? json['args'] as List<dynamic>
          : const [],
    );
  }

  final String requestId;
  final String method;
  final List<dynamic> args;
}
