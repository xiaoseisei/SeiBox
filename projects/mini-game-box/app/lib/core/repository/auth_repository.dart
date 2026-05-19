import '../models/commerce_models.dart';

abstract class AuthRepository {
  Future<AuthSession> loginDemo();
}
