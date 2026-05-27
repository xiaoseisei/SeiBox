import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../models/commerce_models.dart';
import 'auth_repository.dart';
import 'providers.dart';

class AuthSessionState {
  const AuthSessionState({
    required this.isLoading,
    required this.isAuthenticated,
    required this.token,
    required this.userId,
    required this.nickname,
    required this.errorMessage,
  });

  factory AuthSessionState.initial() {
    return const AuthSessionState(
      isLoading: true,
      isAuthenticated: false,
      token: null,
      userId: null,
      nickname: '',
      errorMessage: null,
    );
  }

  final bool isLoading;
  final bool isAuthenticated;
  final String? token;
  final int? userId;
  final String nickname;
  final String? errorMessage;

  AuthSessionState copyWith({
    bool? isLoading,
    bool? isAuthenticated,
    String? token,
    int? userId,
    String? nickname,
    String? errorMessage,
    bool clearToken = false,
  }) {
    return AuthSessionState(
      isLoading: isLoading ?? this.isLoading,
      isAuthenticated: isAuthenticated ?? this.isAuthenticated,
      token: clearToken ? null : token ?? this.token,
      userId: userId ?? this.userId,
      nickname: nickname ?? this.nickname,
      errorMessage: errorMessage,
    );
  }

  AuthSession toAuthSession() {
    return AuthSession(
      token: token ?? '',
      userId: userId ?? 0,
      nickname: nickname,
    );
  }
}

class AuthSessionNotifier extends Notifier<AuthSessionState> {
  late final AuthRepository _repository;
  Future<void>? _bootstrapFuture;

  @override
  AuthSessionState build() {
    _repository = ref.read(authRepositoryProvider);
    return AuthSessionState.initial();
  }

  Future<void> bootstrap({bool force = false}) {
    if (!force && state.isAuthenticated && state.token != null) {
      return Future.value();
    }
    _bootstrapFuture ??= _doBootstrap();
    return _bootstrapFuture!.whenComplete(() {
      _bootstrapFuture = null;
    });
  }

  Future<void> _doBootstrap() async {
    state = state.copyWith(isLoading: true, errorMessage: null);
    try {
      final session = await _repository.loginDemo();
      state = AuthSessionState(
        isLoading: false,
        isAuthenticated: true,
        token: session.token,
        userId: session.userId,
        nickname: session.nickname,
        errorMessage: null,
      );
    } catch (error) {
      final message = error is String
          ? error
          : error is Exception
              ? error.toString().replaceFirst('Exception: ', '')
              : error.toString();
      state = state.copyWith(
        isLoading: false,
        isAuthenticated: false,
        errorMessage: message,
        clearToken: true,
      );
      rethrow;
    }
  }

  void logout() {
    state = AuthSessionState.initial().copyWith(isLoading: false);
  }

  void handleUnauthorized() {
    state = const AuthSessionState(
      isLoading: false,
      isAuthenticated: false,
      token: null,
      userId: null,
      nickname: '',
      errorMessage: '登录已失效，请重新登录',
    );
  }

  Future<String> ensureToken() async {
    if (state.token != null && state.token!.isNotEmpty) {
      return state.token!;
    }
    await bootstrap(force: true);
    return state.token ?? '';
  }
}
