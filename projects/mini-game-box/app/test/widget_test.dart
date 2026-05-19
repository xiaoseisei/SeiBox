import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:mini_game_box_app/app.dart';
import 'package:mini_game_box_app/core/repository/demo_auth_repository.dart';
import 'package:mini_game_box_app/core/repository/demo_mini_box_repository.dart';
import 'package:mini_game_box_app/core/repository/providers.dart';

void main() {
  testWidgets('app shell renders the main tabs', (tester) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          authRepositoryProvider.overrideWithValue(const DemoAuthRepository()),
          miniBoxRepositoryProvider.overrideWithValue(DemoMiniBoxRepository()),
        ],
        child: const MiniBoxApp(),
      ),
    );

    await tester.pump();
    await tester.pumpAndSettle();

    expect(find.text('首页'), findsWidgets);
    expect(find.text('社区'), findsWidgets);
    expect(find.text('游戏库'), findsWidgets);
    expect(find.text('我的'), findsWidgets);
  });
}
