class SaveSnapshot {
  const SaveSnapshot({
    required this.gameId,
    required this.saveVersion,
    required this.payload,
  });

  factory SaveSnapshot.fromJson(Map<String, dynamic> json) {
    return SaveSnapshot(
      gameId: (json['gameId'] as num?)?.toInt() ?? 0,
      saveVersion: (json['saveVersion'] as num?)?.toInt() ?? 0,
      payload: json['payload'] as String?,
    );
  }

  final int gameId;
  final int saveVersion;
  final String? payload;
}

class SaveConflictException implements Exception {
  SaveConflictException({required this.latest, required this.pendingPayload});

  final SaveSnapshot latest;
  final String pendingPayload;

  @override
  String toString() =>
      'SaveConflictException(latestVersion: ${latest.saveVersion})';
}

class PurchaseOrder {
  const PurchaseOrder({
    required this.orderNo,
    required this.status,
    required this.amountFen,
  });

  factory PurchaseOrder.fromJson(Map<String, dynamic> json) {
    return PurchaseOrder(
      orderNo: json['orderNo'] as String? ?? '',
      status: json['status'] as String? ?? '',
      amountFen: (json['amountFen'] as num?)?.toInt() ?? 0,
    );
  }

  final String orderNo;
  final String status;
  final int amountFen;
}

class PurchasePaymentException implements Exception {
  PurchasePaymentException({
    required this.code,
    required this.message,
    required this.orderNo,
  });

  final String code;
  final String message;
  final String orderNo;

  @override
  String toString() => 'PurchasePaymentException($code, $message)';
}

class PaymentResult {
  const PaymentResult({
    required this.orderNo,
    required this.success,
    required this.status,
    required this.amountFen,
    required this.message,
  });

  final String orderNo;
  final bool success;
  final String status;
  final int? amountFen;
  final String message;
}

class AuthSession {
  const AuthSession({
    required this.token,
    required this.userId,
    required this.nickname,
  });

  final String token;
  final int userId;
  final String nickname;
}
