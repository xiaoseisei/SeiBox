import '../models/commerce_models.dart';
import '../network/api_client.dart';
import 'auth_repository.dart';

class RemoteAuthRepository implements AuthRepository {
  RemoteAuthRepository(this._client);

  final ApiClient _client;

  @override
  Future<AuthSession> loginDemo() async {
    final response = await _client.postJson(
      '/api/auth/login',
      data: {'username': 'demo', 'password': '123456'},
    );

    final data = response['data'];
    final payload = data is Map
        ? data.map((key, value) => MapEntry(key.toString(), value))
        : <String, dynamic>{};

    return AuthSession(
      token: payload['token'] as String? ?? 'demo-token-remote',
      userId: (payload['userId'] as num?)?.toInt() ?? 1,
      nickname: payload['nickname'] as String? ?? 'SeiBox 玩家',
    );
  }
}
