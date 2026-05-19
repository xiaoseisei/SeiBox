import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'core/theme/app_theme.dart';
import 'core/repository/providers.dart';
import 'features/shell/app_shell.dart';

class MiniBoxApp extends ConsumerStatefulWidget {
  const MiniBoxApp({super.key});

  @override
  ConsumerState<MiniBoxApp> createState() => _MiniBoxAppState();
}

class _MiniBoxAppState extends ConsumerState<MiniBoxApp> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      unawaited(ref.read(authSessionProvider.notifier).bootstrap());
    });
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      title: 'Mini Game Box',
      theme: AppTheme.dark(),
      home: const AppShell(),
    );
  }
}
