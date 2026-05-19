import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:mini_game_box_app/core/repository/demo_auth_repository.dart';
import 'package:mini_game_box_app/core/repository/providers.dart';

void main() {
  test('demo auth bootstrap returns a token', () async {
    final container = ProviderContainer(
      overrides: [
        authRepositoryProvider.overrideWithValue(const DemoAuthRepository()),
      ],
    );
    addTearDown(container.dispose);

    await container.read(authSessionProvider.notifier).bootstrap(force: true);

    final state = container.read(authSessionProvider);
    expect(state.isAuthenticated, isTrue);
    expect(state.token, isNotNull);
    expect(state.token, isNotEmpty);
  });

  test('logout clears session state', () async {
    final container = ProviderContainer(
      overrides: [
        authRepositoryProvider.overrideWithValue(const DemoAuthRepository()),
      ],
    );
    addTearDown(container.dispose);

    await container.read(authSessionProvider.notifier).bootstrap(force: true);
    container.read(authSessionProvider.notifier).logout();

    final state = container.read(authSessionProvider);
    expect(state.isAuthenticated, isFalse);
    expect(state.token, isNull);
    expect(state.nickname, isEmpty);
  });
}
