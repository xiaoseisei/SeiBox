import '../models/commerce_models.dart';
import 'auth_repository.dart';

class HybridAuthRepository implements AuthRepository {
  HybridAuthRepository({required this.remote, required this.fallback});

  final AuthRepository remote;
  final AuthRepository fallback;

  @override
  Future<AuthSession> loginDemo() async {
    try {
      return await remote.loginDemo();
    } catch (_) {
      return fallback.loginDemo();
    }
  }
}
