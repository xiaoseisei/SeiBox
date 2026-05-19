import 'package:flutter/material.dart';

import '../../core/models/commerce_models.dart';

class PaymentResultScreen extends StatelessWidget {
  const PaymentResultScreen({
    super.key,
    required this.result,
    required this.gameName,
  });

  final PaymentResult result;
  final String gameName;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final success = result.success;

    return Scaffold(
      appBar: AppBar(title: Text('$gameName 支付结果')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Icon(
                    success ? Icons.verified : Icons.error_outline,
                    size: 36,
                    color: success ? scheme.primary : scheme.error,
                  ),
                  const SizedBox(height: 12),
                  Text(
                    success ? '支付已完成' : '支付未完成',
                    style: Theme.of(context).textTheme.titleLarge,
                  ),
                  const SizedBox(height: 8),
                  Text(result.message),
                  const SizedBox(height: 16),
                  _ResultRow(label: '订单号', value: result.orderNo),
                  _ResultRow(label: '状态', value: result.status),
                  _ResultRow(
                    label: '金额',
                    value: result.amountFen == null
                        ? '未返回'
                        : '¥ ${(result.amountFen! / 100).toStringAsFixed(2)}',
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 16),
          Text(
            success ? '你可以关闭这个结果页，继续回到游戏。' : '你可以重新进入游戏后再次发起支付。',
            style: Theme.of(context).textTheme.bodyMedium,
          ),
          const SizedBox(height: 16),
          FilledButton(
            onPressed: () => Navigator.of(context).pop(),
            child: const Text('返回游戏'),
          ),
        ],
      ),
    );
  }
}

class _ResultRow extends StatelessWidget {
  const _ResultRow({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 72,
            child: Text(label, style: Theme.of(context).textTheme.bodySmall),
          ),
          Expanded(
            child: Text(value, style: Theme.of(context).textTheme.bodyMedium),
          ),
        ],
      ),
    );
  }
}
