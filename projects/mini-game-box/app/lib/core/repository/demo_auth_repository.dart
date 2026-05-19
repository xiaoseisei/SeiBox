import '../models/commerce_models.dart';
import 'auth_repository.dart';

class DemoAuthRepository implements AuthRepository {
  const DemoAuthRepository();

  @override
  Future<AuthSession> loginDemo() async {
    return const AuthSession(
      token: 'demo-token-local-1',
      userId: 1,
      nickname: 'SeiBox 玩家',
    );
  }
}
