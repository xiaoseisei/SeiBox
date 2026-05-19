import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../config/app_config.dart';
import '../network/api_client.dart';
import 'auth_repository.dart';
import 'auth_session_notifier.dart';
import 'demo_auth_repository.dart';
import 'demo_mini_box_repository.dart';
import 'hybrid_auth_repository.dart';
import 'hybrid_mini_box_repository.dart';
import 'mini_box_repository.dart';
import 'remote_auth_repository.dart';
import 'remote_mini_box_repository.dart';

final authApiClientProvider = Provider<ApiClient>((ref) {
  return ApiClient(baseUrl: AppConfig.apiBaseUrl);
});

final authRepositoryProvider = Provider<AuthRepository>((ref) {
  final fallback = const DemoAuthRepository();
  if (!AppConfig.preferRemoteData) {
    return fallback;
  }
  final remote = RemoteAuthRepository(ref.read(authApiClientProvider));
  return HybridAuthRepository(remote: remote, fallback: fallback);
});

final authSessionProvider =
    NotifierProvider<AuthSessionNotifier, AuthSessionState>(
      AuthSessionNotifier.new,
    );

final apiClientProvider = Provider<ApiClient>((ref) {
  return ApiClient(
    baseUrl: AppConfig.apiBaseUrl,
    tokenProvider: () => ref.read(authSessionProvider).token,
    onUnauthorized: () => ref.read(authSessionProvider.notifier).handleUnauthorized(),
  );
});

final miniBoxRepositoryProvider = Provider<MiniBoxRepository>((ref) {
  final fallback = DemoMiniBoxRepository();
  if (!AppConfig.preferRemoteData) {
    return fallback;
  }
  final remote = RemoteMiniBoxRepository(ref.read(apiClientProvider));
  return HybridMiniBoxRepository(remote: remote, fallback: fallback);
});
