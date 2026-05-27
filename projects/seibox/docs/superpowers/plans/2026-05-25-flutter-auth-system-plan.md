# Flutter 客户端认证体系 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Flutter 客户端具备完整注册/登录/Token 持久化/自动刷新能力，"我的"页和"社区"页根据登录态切换内容。

**Architecture:** 自底向上三层：TokenStorage（持久化）→ AuthService（API 封装）→ AuthNotifier（状态管理）。LoginScreen 在最上层消费 AuthNotifier。ApiClient 的 tokenProvider 和 onUnauthorized 回调连接到这组新组件。

**Tech Stack:** Flutter + Dart, flutter_riverpod, flutter_secure_storage, dio

---

### Task 1: 新增 flutter_secure_storage 依赖

**Files:**
- Modify: `app/pubspec.yaml`

- [ ] **Step 1: 添加依赖**

```bash
cd app && flutter pub add flutter_secure_storage
```

- [ ] **Step 2: 验证依赖安装**

```bash
cd app && flutter pub get
```

Expected: 无错误输出，pubspec.lock 中包含 flutter_secure_storage

- [ ] **Step 3: 提交**

```bash
git add app/pubspec.yaml app/pubspec.lock
git commit -m "chore: add flutter_secure_storage dependency"
```

---

### Task 2: 创建认证数据模型

**Files:**
- Create: `app/lib/domain/model/auth_models.dart`

- [ ] **Step 1: 创建 auth_models.dart**

```dart
/// 后端 POST /api/auth/login、/api/auth/register、/api/auth/refresh
/// 统一返回体 { data: { accessToken, refreshToken, userId, nickname, role } }
class AuthTokens {
  final String accessToken;
  final String refreshToken;
  final int userId;
  final String nickname;
  final String role;

  const AuthTokens({
    required this.accessToken,
    required this.refreshToken,
    required this.userId,
    required this.nickname,
    required this.role,
  });

  factory AuthTokens.fromJson(Map<String, dynamic> json) {
    return AuthTokens(
      accessToken: json['accessToken'] as String,
      refreshToken: json['refreshToken'] as String,
      userId: json['userId'] as int,
      nickname: json['nickname'] as String,
      role: json['role'] as String? ?? 'user',
    );
  }
}

/// 后端 GET /api/auth/me 返回体
/// { data: { userId, username, nickname, avatarUrl, role } }
class CurrentUser {
  final int userId;
  final String username;
  final String nickname;
  final String? avatarUrl;
  final String role;

  const CurrentUser({
    required this.userId,
    required this.username,
    required this.nickname,
    this.avatarUrl,
    required this.role,
  });

  factory CurrentUser.fromJson(Map<String, dynamic> json) {
    return CurrentUser(
      userId: json['userId'] as int,
      username: json['username'] as String,
      nickname: json['nickname'] as String,
      avatarUrl: json['avatarUrl'] as String?,
      role: json['role'] as String? ?? 'user',
    );
  }
}
```

- [ ] **Step 2: 提交**

```bash
git add app/lib/domain/model/auth_models.dart
git commit -m "feat: add auth data models (AuthTokens, CurrentUser)"
```

---

### Task 3: 创建 TokenStorage

**Files:**
- Create: `app/lib/core/storage/token_storage.dart`

`TokenStorage` 对 `flutter_secure_storage` 做薄封装。当 secure storage 不可用时（部分 Android 模拟器），降级为内存存储。

- [ ] **Step 1: 创建 token_storage.dart**

```dart
import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Token 持久化存储。
///
/// 使用 flutter_secure_storage（Android Keystore / iOS Keychain）。
/// 当平台不可用时降级为内存存储（本次会话有效）。
class TokenStorage {
  static const _accessKey = 'seibox_access_token';
  static const _refreshKey = 'seibox_refresh_token';

  final FlutterSecureStorage _secure;
  final Map<String, String?> _fallback = {};

  TokenStorage() : _secure = const FlutterSecureStorage();

  Future<String?> readAccessToken() => _read(_accessKey);
  Future<String?> readRefreshToken() => _read(_refreshKey);

  Future<void> saveTokens(String access, String refresh) async {
    await _write(_accessKey, access);
    await _write(_refreshKey, refresh);
  }

  Future<void> clearTokens() async {
    await _delete(_accessKey);
    await _delete(_refreshKey);
  }

  Future<String?> _read(String key) async {
    try {
      final value = await _secure.read(key: key);
      if (value != null) return value;
      return _fallback[key];
    } catch (e) {
      debugPrint('TokenStorage read error: $e');
      return _fallback[key];
    }
  }

  Future<void> _write(String key, String value) async {
    try {
      await _secure.write(key: key, value: value);
    } catch (e) {
      debugPrint('TokenStorage write error: $e');
      _fallback[key] = value;
    }
  }

  Future<void> _delete(String key) async {
    try {
      await _secure.delete(key: key);
    } catch (e) {
      debugPrint('TokenStorage delete error: $e');
    }
    _fallback.remove(key);
  }
}
```

- [ ] **Step 2: 提交**

```bash
git add app/lib/core/storage/token_storage.dart
git commit -m "feat: add TokenStorage with secure storage + memory fallback"
```

---

### Task 4: 创建 AuthService

**Files:**
- Create: `app/lib/core/network/auth_service.dart`

`AuthService` 使用一个不带 token 拦截器的独立 `ApiClient` 实例（避免循环依赖：ApiClient 需要 TokenStorage 来拿 token，但 AuthService 的 login/register 本身不需要 token）。

- [ ] **Step 1: 创建 auth_service.dart**

```dart
import '../../domain/model/auth_models.dart';
import 'api_client.dart';

/// 认证 API 服务。
///
/// 使用独立的 ApiClient（不带 token 拦截器），
/// 因为 login/register/refresh 端点本身不需要 Authorization 头。
class AuthService {
  final ApiClient _client;

  AuthService({required String baseUrl})
      : _client = ApiClient(baseUrl: baseUrl);

  /// 登录，返回 token 对。
  Future<AuthTokens> login(String username, String password) async {
    final json = await _client.postJson(
      '/api/auth/login',
      data: {'username': username, 'password': password},
    );
    return AuthTokens.fromJson(json['data'] as Map<String, dynamic>);
  }

  /// 注册，成功后直接返回 token（等同于自动登录）。
  Future<AuthTokens> register(
    String username,
    String password,
    String nickname,
  ) async {
    final json = await _client.postJson(
      '/api/auth/register',
      data: {
        'username': username,
        'password': password,
        'nickname': nickname,
      },
    );
    return AuthTokens.fromJson(json['data'] as Map<String, dynamic>);
  }

  /// 刷新 token 对。
  ///
  /// Flutter 客户端通过 Request Body 发送 refreshToken
  /// （不走 HttpOnly Cookie，因为移动端原生 HTTP 无法共享 WebView Cookie）。
  Future<AuthTokens> refresh(String refreshToken) async {
    final json = await _client.postJson(
      '/api/auth/refresh',
      data: {'refreshToken': refreshToken},
    );
    return AuthTokens.fromJson(json['data'] as Map<String, dynamic>);
  }

  /// 获取当前登录用户信息。
  ///
  /// 此调用需要 Authorization 头，所以通过主 apiClientProvider 发起。
  /// 这里接收一个外部传入的 ApiClient（已带 token 拦截器）。
  Future<CurrentUser> getMe(ApiClient authenticatedClient) async {
    final json = await authenticatedClient.getJson('/api/auth/me');
    return CurrentUser.fromJson(json['data'] as Map<String, dynamic>);
  }

  /// 登出，撤销 refresh token。
  Future<void> logout(String refreshToken) async {
    await _client.postJson(
      '/api/auth/logout',
      data: {'refreshToken': refreshToken},
    );
  }
}
```

- [ ] **Step 2: 提交**

```bash
git add app/lib/core/network/auth_service.dart
git commit -m "feat: add AuthService wrapping 5 auth API endpoints"
```

---

### Task 5: 创建 AuthNotifier + AuthState + Provider 定义

**Files:**
- Create: `app/lib/core/di/auth_providers.dart`

- [ ] **Step 1: 创建 auth_providers.dart**

```dart
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../domain/model/auth_models.dart';
import '../config/app_config.dart';
import '../network/api_client.dart';
import '../network/auth_service.dart';
import '../storage/token_storage.dart';

// ── AuthState ──────────────────────────────────────────────

sealed class AuthState {}

class AuthLoading extends AuthState {}

class Unauthenticated extends AuthState {}

class Authenticated extends AuthState {
  final CurrentUser user;
  const Authenticated(this.user);
}

// ── Providers ──────────────────────────────────────────────

final tokenStorageProvider = Provider<TokenStorage>((ref) {
  return TokenStorage();
});

final authServiceProvider = Provider<AuthService>((ref) {
  return AuthService(baseUrl: AppConfig.apiBaseUrl);
});

// ── AuthNotifier ───────────────────────────────────────────

class AuthNotifier extends StateNotifier<AuthState> {
  final TokenStorage _storage;
  final AuthService _authService;

  AuthNotifier({
    required TokenStorage storage,
    required AuthService authService,
  })  : _storage = storage,
        _authService = authService,
        super(AuthLoading());

  /// 启动时恢复 token 会话。
  Future<void> init() async {
    final accessToken = await _storage.readAccessToken();
    final refreshToken = await _storage.readRefreshToken();

    if (accessToken == null || refreshToken == null) {
      state = Unauthenticated();
      return;
    }

    try {
      // 用带 token 的临时 ApiClient 验证 token 有效性
      final tempClient = ApiClient(
        baseUrl: AppConfig.apiBaseUrl,
        tokenProvider: () => accessToken,
        onUnauthorized: () {},
      );
      final user = await _authService.getMe(tempClient);
      state = Authenticated(user);
    } catch (_) {
      // token 无效，尝试刷新
      try {
        final tokens = await _authService.refresh(refreshToken);
        await _storage.saveTokens(tokens.accessToken, tokens.refreshToken);
        final tempClient = ApiClient(
          baseUrl: AppConfig.apiBaseUrl,
          tokenProvider: () => tokens.accessToken,
          onUnauthorized: () {},
        );
        final user = await _authService.getMe(tempClient);
        state = Authenticated(user);
      } catch (_) {
        await _storage.clearTokens();
        state = Unauthenticated();
      }
    }
  }

  /// 登录。
  Future<void> login(String username, String password) async {
    final tokens = await _authService.login(username, password);
    await _storage.saveTokens(tokens.accessToken, tokens.refreshToken);
    // 用新 token 获取用户信息
    final tempClient = ApiClient(
      baseUrl: AppConfig.apiBaseUrl,
      tokenProvider: () => tokens.accessToken,
      onUnauthorized: () {},
    );
    final user = await _authService.getMe(tempClient);
    state = Authenticated(user);
  }

  /// 注册。
  Future<void> register(
    String username,
    String password,
    String nickname,
  ) async {
    final tokens = await _authService.register(username, password, nickname);
    await _storage.saveTokens(tokens.accessToken, tokens.refreshToken);
    final tempClient = ApiClient(
      baseUrl: AppConfig.apiBaseUrl,
      tokenProvider: () => tokens.accessToken,
      onUnauthorized: () {},
    );
    final user = await _authService.getMe(tempClient);
    state = Authenticated(user);
  }

  /// 登出。
  Future<void> logout() async {
    final refreshToken = await _storage.readRefreshToken();
    if (refreshToken != null) {
      try {
        await _authService.logout(refreshToken);
      } catch (_) {
        // 即使服务端登出失败，本地也要清除
      }
    }
    await _storage.clearTokens();
    state = Unauthenticated();
  }

  /// 刷新 token（由 ApiClient.onUnauthorized 触发）。
  Future<String?> refreshSession() async {
    final refreshToken = await _storage.readRefreshToken();
    if (refreshToken == null) {
      state = Unauthenticated();
      return null;
    }

    try {
      final tokens = await _authService.refresh(refreshToken);
      await _storage.saveTokens(tokens.accessToken, tokens.refreshToken);
      return tokens.accessToken;
    } catch (_) {
      await _storage.clearTokens();
      state = Unauthenticated();
      return null;
    }
  }
}

// ── AuthNotifier Provider ──────────────────────────────────

final authNotifierProvider =
    StateNotifierProvider<AuthNotifier, AuthState>((ref) {
  return AuthNotifier(
    storage: ref.watch(tokenStorageProvider),
    authService: ref.watch(authServiceProvider),
  );
});
```

- [ ] **Step 2: 提交**

```bash
git add app/lib/core/di/auth_providers.dart
git commit -m "feat: add AuthNotifier with full state machine and Riverpod providers"
```

---

### Task 6: 将 apiClientProvider 接入认证回调

**Files:**
- Modify: `app/lib/core/di/providers.dart`

- [ ] **Step 1: 修改 providers.dart**

将 `apiClientProvider` 从：

```dart
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:path_provider/path_provider.dart';

import '../cache/cache_index.dart';
import '../config/app_config.dart';
import '../network/api_client.dart';
import '../../presentation/home/home_screen_controller.dart';

final apiClientProvider = Provider<ApiClient>((ref) {
  return ApiClient(
    baseUrl: AppConfig.apiBaseUrl,
  );
});
```

修改为：

```dart
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:path_provider/path_provider.dart';

import '../cache/cache_index.dart';
import '../config/app_config.dart';
import '../network/api_client.dart';
import '../../presentation/home/home_screen_controller.dart';
import 'auth_providers.dart';

final apiClientProvider = Provider<ApiClient>((ref) {
  final tokenStorage = ref.watch(tokenStorageProvider);
  final authNotifier = ref.watch(authNotifierProvider.notifier);

  return ApiClient(
    baseUrl: AppConfig.apiBaseUrl,
    tokenProvider: () => tokenStorage.readAccessToken(),
    onUnauthorized: () => authNotifier.refreshSession(),
  );
});
```

注意事项：
- `tokenProvider` 是同步回调，但 `TokenStorage.readAccessToken()` 是异步的。需要改为同步读取。TokenStorage 需要新增一个同步读取方法或改用内存缓存。

- [ ] **Step 2: 修改 TokenStorage 增加内存缓存**

修改 `app/lib/core/storage/token_storage.dart`，增加内存缓存使 `readAccessToken` 可以同步返回：

在 `TokenStorage` 类中增加：

```dart
  String? _cachedAccessToken;
  String? _cachedRefreshToken;

  /// 同步读取 access token（从内存缓存）。
  /// 调用方通过 [tokenProvider] 回调使用此方法。
  String? readAccessTokenSync() => _cachedAccessToken;

  /// 同步读取 refresh token（从内存缓存）。
  String? readRefreshTokenSync() => _cachedRefreshToken;

  Future<void> saveTokens(String access, String refresh) async {
    _cachedAccessToken = access;
    _cachedRefreshToken = refresh;
    await _write(_accessKey, access);
    await _write(_refreshKey, refresh);
  }

  Future<void> clearTokens() async {
    _cachedAccessToken = null;
    _cachedRefreshToken = null;
    await _delete(_accessKey);
    await _delete(_refreshKey);
  }
```

同时修改 `init()` 方法中的 `_read` 调用后更新缓存：

```dart
  Future<void> _restoreCache() async {
    _cachedAccessToken = await readAccessToken();
    _cachedRefreshToken = await readRefreshToken();
  }
```

注意：需要在 `AuthNotifier.init()` 中先从 storage 恢复 token，而 TokenStorage 需要在启动时从 secure storage 加载到内存缓存。最简单的方式是在 `TokenStorage` 构造时自动恢复：

```dart
  TokenStorage() : _secure = const FlutterSecureStorage() {
    _restoreCache();
  }

  Future<void> _restoreCache() async {
    _cachedAccessToken = await _read(_accessKey);
    _cachedRefreshToken = await _read(_refreshKey);
  }
```

- [ ] **Step 3: 更新 auth_providers.dart 中使用同步方法**

AuthNotifier 中所有 `_storage.readAccessToken()` 和 `_storage.readRefreshToken()` 改为同步调用或保留异步。因为 AuthNotifier 内部逻辑都是 async 的，可以保留异步调用。只有 `providers.dart` 中的 `tokenProvider` 回调使用同步方法。

- [ ] **Step 4: 提交**

```bash
git add app/lib/core/di/providers.dart app/lib/core/storage/token_storage.dart app/lib/core/di/auth_providers.dart
git commit -m "feat: wire ApiClient tokenProvider and onUnauthorized to auth layer"
```

---

### Task 7: 创建 LoginScreen

**Files:**
- Create: `app/lib/presentation/auth/login_screen.dart`

- [ ] **Step 1: 创建 login_screen.dart**

```dart
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/di/auth_providers.dart';

/// 登录/注册页面。
///
/// 单页双模式：顶部 SegmentedControl 切换登录和注册。
/// 成功后自动 pop 回前一页。
class LoginScreen extends ConsumerStatefulWidget {
  const LoginScreen({super.key});

  @override
  ConsumerState<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends ConsumerState<LoginScreen> {
  final _usernameCtrl = TextEditingController();
  final _passwordCtrl = TextEditingController();
  final _nicknameCtrl = TextEditingController();
  final _confirmPasswordCtrl = TextEditingController();

  bool _isLogin = true;
  bool _isSubmitting = false;
  String? _errorMessage;

  @override
  void dispose() {
    _usernameCtrl.dispose();
    _passwordCtrl.dispose();
    _nicknameCtrl.dispose();
    _confirmPasswordCtrl.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final username = _usernameCtrl.text.trim();
    final password = _passwordCtrl.text.trim();

    if (username.isEmpty) {
      setState(() => _errorMessage = '请输入用户名');
      return;
    }
    if (password.isEmpty) {
      setState(() => _errorMessage = '请输入密码');
      return;
    }
    if (password.length < 6) {
      setState(() => _errorMessage = '密码至少 6 位');
      return;
    }

    if (!_isLogin) {
      final nickname = _nicknameCtrl.text.trim();
      final confirm = _confirmPasswordCtrl.text.trim();
      if (nickname.isEmpty) {
        setState(() => _errorMessage = '请输入昵称');
        return;
      }
      if (password != confirm) {
        setState(() => _errorMessage = '两次密码不一致');
        return;
      }
    }

    setState(() {
      _isSubmitting = true;
      _errorMessage = null;
    });

    try {
      final notifier = ref.read(authNotifierProvider.notifier);
      if (_isLogin) {
        await notifier.login(username, password);
      } else {
        await notifier.register(username, password, _nicknameCtrl.text.trim());
      }
      if (mounted) Navigator.of(context).pop();
    } catch (e) {
      setState(() {
        _errorMessage = _formatAuthError(e, _isLogin);
      });
    } finally {
      if (mounted) setState(() => _isSubmitting = false);
    }
  }

  String _formatAuthError(Object e, bool isLogin) {
    final msg = e.toString();
    if (msg.contains('用户名或密码错误') || msg.contains('Bad credentials')) {
      return '用户名或密码错误';
    }
    if (msg.contains('已被注册') || msg.contains('already exists')) {
      return '该用户名已被注册';
    }
    if (msg.contains('Connection') || msg.contains('SocketException')) {
      return '网络连接失败，请检查网络后重试';
    }
    return isLogin ? '登录失败，请稍后重试' : '注册失败，请稍后重试';
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);

    return Scaffold(
      extendBody: true,
      backgroundColor: const Color(0xFFF3F7F1),
      appBar: AppBar(
        backgroundColor: Colors.transparent,
        surfaceTintColor: Colors.transparent,
      ),
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(24, 0, 24, 40),
            child: Container(
              constraints: const BoxConstraints(maxWidth: 420),
              padding: const EdgeInsets.all(28),
              decoration: BoxDecoration(
                color: Colors.white,
                borderRadius: BorderRadius.circular(32),
                border: Border.all(color: const Color(0xFFE7EEE2)),
                boxShadow: const [
                  BoxShadow(
                    color: Color(0x0D233223),
                    blurRadius: 28,
                    offset: Offset(0, 14),
                  ),
                ],
              ),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  // Logo 区
                  Container(
                    width: 64,
                    height: 64,
                    decoration: BoxDecoration(
                      color: const Color(0xFFEFF8EC),
                      borderRadius: BorderRadius.circular(22),
                    ),
                    alignment: Alignment.center,
                    child: const Icon(
                      Icons.sports_esports_rounded,
                      size: 32,
                      color: Color(0xFF63B85E),
                    ),
                  ),
                  const SizedBox(height: 18),
                  Text(
                    _isLogin ? '欢迎回到 SeiBox' : '创建 SeiBox 账户',
                    textAlign: TextAlign.center,
                    style: theme.textTheme.headlineSmall?.copyWith(
                      fontWeight: FontWeight.w800,
                      letterSpacing: -0.03,
                    ),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    _isLogin ? '登录以同步你的游戏和数据' : '注册后即可同步游戏记录和偏好',
                    textAlign: TextAlign.center,
                    style: theme.textTheme.bodyMedium?.copyWith(
                      color: const Color(0xFF8B958E),
                    ),
                  ),
                  const SizedBox(height: 24),

                  // 登录/注册 切换
                  Container(
                    decoration: BoxDecoration(
                      color: const Color(0xFFF5F7F4),
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Row(
                      children: [
                        Expanded(
                          child: GestureDetector(
                            onTap: () => setState(() {
                              _isLogin = true;
                              _errorMessage = null;
                            }),
                            child: Container(
                              padding: const EdgeInsets.symmetric(vertical: 12),
                              decoration: BoxDecoration(
                                color: _isLogin
                                    ? const Color(0xFF63B85E)
                                    : Colors.transparent,
                                borderRadius: BorderRadius.circular(14),
                              ),
                              child: Text(
                                '登录',
                                textAlign: TextAlign.center,
                                style: TextStyle(
                                  color: _isLogin
                                      ? Colors.white
                                      : const Color(0xFF8B958E),
                                  fontWeight: FontWeight.w700,
                                  fontSize: 14,
                                ),
                              ),
                            ),
                          ),
                        ),
                        Expanded(
                          child: GestureDetector(
                            onTap: () => setState(() {
                              _isLogin = false;
                              _errorMessage = null;
                            }),
                            child: Container(
                              padding: const EdgeInsets.symmetric(vertical: 12),
                              decoration: BoxDecoration(
                                color: !_isLogin
                                    ? const Color(0xFF63B85E)
                                    : Colors.transparent,
                                borderRadius: BorderRadius.circular(14),
                              ),
                              child: Text(
                                '注册',
                                textAlign: TextAlign.center,
                                style: TextStyle(
                                  color: !_isLogin
                                      ? Colors.white
                                      : const Color(0xFF8B958E),
                                  fontWeight: FontWeight.w700,
                                  fontSize: 14,
                                ),
                              ),
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 20),

                  // 表单
                  TextField(
                    controller: _usernameCtrl,
                    decoration: const InputDecoration(
                      labelText: '用户名',
                      prefixIcon: Icon(Icons.person_outline_rounded),
                    ),
                    textInputAction:
                        _isLogin ? TextInputAction.next : TextInputAction.next,
                    onSubmitted: (_) =>
                        _isLogin ? _submit() : FocusScope.of(context).nextFocus(),
                  ),
                  if (!_isLogin) ...[
                    const SizedBox(height: 14),
                    TextField(
                      controller: _nicknameCtrl,
                      decoration: const InputDecoration(
                        labelText: '昵称',
                        prefixIcon: Icon(Icons.badge_outlined),
                      ),
                      textInputAction: TextInputAction.next,
                      onSubmitted: (_) => FocusScope.of(context).nextFocus(),
                    ),
                  ],
                  const SizedBox(height: 14),
                  TextField(
                    controller: _passwordCtrl,
                    decoration: const InputDecoration(
                      labelText: '密码',
                      prefixIcon: Icon(Icons.lock_outline_rounded),
                    ),
                    obscureText: true,
                    textInputAction: _isLogin
                        ? TextInputAction.done
                        : TextInputAction.next,
                    onSubmitted: (_) =>
                        _isLogin ? _submit() : FocusScope.of(context).nextFocus(),
                  ),
                  if (!_isLogin) ...[
                    const SizedBox(height: 14),
                    TextField(
                      controller: _confirmPasswordCtrl,
                      decoration: const InputDecoration(
                        labelText: '确认密码',
                        prefixIcon: Icon(Icons.lock_outline_rounded),
                      ),
                      obscureText: true,
                      textInputAction: TextInputAction.done,
                      onSubmitted: (_) => _submit(),
                    ),
                  ],
                  const SizedBox(height: 20),

                  // 错误提示
                  if (_errorMessage != null)
                    Padding(
                      padding: const EdgeInsets.only(bottom: 16),
                      child: Container(
                        padding: const EdgeInsets.all(12),
                        decoration: BoxDecoration(
                          color: const Color(0xFFFFF4F4),
                          borderRadius: BorderRadius.circular(14),
                          border: Border.all(color: const Color(0xFFF0D8D8)),
                        ),
                        child: Row(
                          children: [
                            const Icon(
                              Icons.info_outline,
                              size: 18,
                              color: Color(0xFFD06A6A),
                            ),
                            const SizedBox(width: 8),
                            Expanded(
                              child: Text(
                                _errorMessage!,
                                style: const TextStyle(
                                  color: Color(0xFF8D4545),
                                  fontSize: 13,
                                ),
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),

                  // 提交按钮
                  FilledButton(
                    onPressed: _isSubmitting ? null : _submit,
                    style: FilledButton.styleFrom(
                      padding: const EdgeInsets.symmetric(vertical: 16),
                    ),
                    child: Text(
                      _isSubmitting
                          ? (_isLogin ? '登录中...' : '注册中...')
                          : (_isLogin ? '登录' : '注册'),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
```

- [ ] **Step 2: 提交**

```bash
git add app/lib/presentation/auth/login_screen.dart
git commit -m "feat: add LoginScreen with login/register dual mode"
```

---

### Task 8: "我的"页和"社区"页接入登录态

**Files:**
- Modify: `app/lib/presentation/home/seibox_shell.dart`

`ProfilePage` 和 `_CommunityLoginCard` 目前是 `StatelessWidget`，需要改为 `ConsumerWidget` 以监听 `authNotifierProvider`。

- [ ] **Step 1: 修改 ProfilePage**

`ProfilePage`（line 502）从 `StatelessWidget` 改为 `ConsumerWidget`：

替换 `ProfilePage` 类定义：

```dart
class ProfilePage extends ConsumerWidget {
  final int gameCount;
  final VoidCallback onOpenCache;

  const ProfilePage({
    super.key,
    required this.gameCount,
    required this.onOpenCache,
  });

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final authState = ref.watch(authNotifierProvider);

    return DecoratedBox(
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [Color(0xFFFBFCFA), Color(0xFFF6F9F4)],
        ),
      ),
      child: CustomScrollView(
        key: const PageStorageKey<String>('profile-scroll'),
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          SliverToBoxAdapter(
            child: switch (authState) {
              Authenticated(user: final user) => _ProfileHeaderLoggedIn(
                user: user,
                gameCount: gameCount,
              ),
              _ => _ProfileHeaderLoggedOut(gameCount: gameCount),
            },
          ),
          SliverToBoxAdapter(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
              child: switch (authState) {
                Authenticated(user: final user) => _ProfileToolCardLoggedIn(
                  user: user,
                  onOpenCache: onOpenCache,
                ),
                _ => _ProfileToolCardLoggedOut(onOpenCache: onOpenCache),
              },
            ),
          ),
          // 其余部分不变
          SliverToBoxAdapter(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
              child: _ProfileDeviceCard(gameCount: gameCount),
            ),
          ),
          SliverToBoxAdapter(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 24),
              child: switch (authState) {
                Authenticated() => _ProfileHintCardLoggedIn(
                  onOpenCache: onOpenCache,
                  onLogout: () =>
                      ref.read(authNotifierProvider.notifier).logout(),
                ),
                _ => _ProfileHintCard(onOpenCache: onOpenCache),
              },
            ),
          ),
        ],
      ),
    );
  }
}
```

新增组件（添加到文件末尾，`_ProfileStat` 类之后）：

```dart
/// 已登录时顶部头像区。
class _ProfileHeaderLoggedIn extends StatelessWidget {
  final CurrentUser user;
  final int gameCount;

  const _ProfileHeaderLoggedIn({
    required this.user,
    required this.gameCount,
  });

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 10),
      child: Row(
        children: [
          Container(
            width: 56,
            height: 56,
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              gradient: const LinearGradient(
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
                colors: [Color(0xFF7ED8BF), Color(0xFF63A97A)],
              ),
            ),
            alignment: Alignment.center,
            child: Text(
              user.nickname.isNotEmpty
                  ? user.nickname[0].toUpperCase()
                  : '?',
              style: const TextStyle(
                color: Colors.white,
                fontSize: 24,
                fontWeight: FontWeight.w800,
              ),
            ),
          ),
          const SizedBox(width: 14),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  user.nickname,
                  style: Theme.of(context).textTheme.titleLarge?.copyWith(
                    fontWeight: FontWeight.w800,
                  ),
                ),
                Text(
                  '@${user.username}',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    color: const Color(0xFF7D8880),
                  ),
                ),
              ],
            ),
          ),
          Text(
            '$gameCount 款游戏',
            style: Theme.of(context).textTheme.labelMedium?.copyWith(
              color: const Color(0xFF63B85E),
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ),
    );
  }
}

/// 已登录时的工具卡片。
class _ProfileToolCardLoggedIn extends StatelessWidget {
  final CurrentUser user;
  final VoidCallback onOpenCache;

  const _ProfileToolCardLoggedIn({
    required this.user,
    required this.onOpenCache,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(24),
        border: Border.all(color: const Color(0xFFE7EEE2)),
      ),
      child: Column(
        children: [
          Row(
            children: [
              Container(
                width: 88,
                height: 88,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  gradient: const LinearGradient(
                    begin: Alignment.topLeft,
                    end: Alignment.bottomRight,
                    colors: [Color(0xFF7ED8BF), Color(0xFF63A97A)],
                  ),
                  border: Border.all(color: Colors.white, width: 4),
                  boxShadow: const [
                    BoxShadow(
                      color: Color(0x143B5A3E),
                      blurRadius: 20,
                      offset: Offset(0, 10),
                    ),
                  ],
                ),
                alignment: Alignment.center,
                child: Text(
                  user.nickname.isNotEmpty
                      ? user.nickname[0].toUpperCase()
                      : '?',
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 38,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
              const SizedBox(width: 16),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      user.nickname,
                      style: const TextStyle(
                        fontSize: 26,
                        fontWeight: FontWeight.w800,
                        letterSpacing: -0.04,
                      ),
                    ),
                    const SizedBox(height: 6),
                    Text(
                      '@${user.username}',
                      style: const TextStyle(
                        color: Color(0xFF7D8880),
                        fontSize: 13,
                        height: 1.5,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 16),
          const Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              _ProfileStat(label: '关注', value: '12'),
              _ProfileStat(label: '粉丝', value: '18'),
              _ProfileStat(label: '游戏', value: '24'),
              _ProfileStat(label: '最近浏览', value: '8'),
            ],
          ),
        ],
      ),
    );
  }
}

/// 已登录时的提示卡片（含登出按钮）。
class _ProfileHintCardLoggedIn extends StatelessWidget {
  final VoidCallback onOpenCache;
  final VoidCallback onLogout;

  const _ProfileHintCardLoggedIn({
    required this.onOpenCache,
    required this.onLogout,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: const Color(0xFFF8FCF7),
        borderRadius: BorderRadius.circular(24),
        border: Border.all(color: const Color(0xFFE8F0E5)),
      ),
      child: Column(
        children: [
          Row(
            children: [
              Expanded(
                child: Text(
                  '管理本地缓存或退出当前账户。',
                  style: TextStyle(
                    color: const Color(0xFF6E7A72),
                    fontSize: 13,
                    height: 1.6,
                  ),
                ),
              ),
              const SizedBox(width: 12),
              FilledButton(
                onPressed: onOpenCache,
                child: const Text('打开缓存'),
              ),
            ],
          ),
          const SizedBox(height: 10),
          Row(
            children: [
              const Expanded(child: SizedBox.shrink()),
              TextButton(
                onPressed: onLogout,
                child: const Text('退出登录'),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
```

需要新增 import（在 `seibox_shell.dart` 头部）：
```dart
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../domain/model/auth_models.dart';
import '../auth/login_screen.dart';
```

注：`flutter_riverpod` 已通过 `ConsumerStatefulWidget` 导入，确认 `ConsumerWidget` 可用。

- [ ] **Step 2: 修改 _ProfileHeader（原未登录版本）重命名**

把原来的 `_ProfileHeader` 重命名为 `_ProfileHeaderLoggedOut`，并作为未登录时的默认头像区。保持原 UI 不变，只改类名。

```dart
class _ProfileHeaderLoggedOut extends StatelessWidget {
  final int gameCount;

  const _ProfileHeaderLoggedOut({required this.gameCount});

  @override
  Widget build(BuildContext context) {
    // 原 _ProfileHeader 的 build 内容不变
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 10),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(
            '17:10',
            style: Theme.of(context).textTheme.titleMedium?.copyWith(
              fontWeight: FontWeight.w800,
            ),
          ),
          const Row(
            children: [
              _HeaderIcon(text: '●●●'),
              SizedBox(width: 10),
              _HeaderIcon(text: 'WiFi'),
              SizedBox(width: 10),
              _HeaderIcon(text: '▭'),
            ],
          ),
        ],
      ),
    );
  }
}
```

- [ ] **Step 3: 修改 _ProfileToolCard 重命名为 _ProfileToolCardLoggedOut**

把原来的 `_ProfileToolCard` 重命名为 `_ProfileToolCardLoggedOut`，并在"立即登录"文字上增加点击跳转 LoginScreen 的能力。为此需要将其改为接受 `onLogin` 回调：

```dart
class _ProfileToolCardLoggedOut extends StatelessWidget {
  final VoidCallback onOpenCache;
  final VoidCallback onLogin;

  const _ProfileToolCardLoggedOut({
    required this.onOpenCache,
    required this.onLogin,
  });

  @override
  Widget build(BuildContext context) {
    // 保持原有 UI 结构，但"立即登录"区域改为可点击
    // ...（原 _ProfileToolCard 内容，将标题 Row 包裹在 GestureDetector 中）
  }
}
```

在未登录分支中传入 `onLogin`：
```dart
_ => _ProfileToolCardLoggedOut(
  onOpenCache: onOpenCache,
  onLogin: () => Navigator.of(context).push(
    MaterialPageRoute(builder: (_) => const LoginScreen()),
  ),
),
```

- [ ] **Step 4: 修改 _CommunityLoginCard**

`_CommunityLoginCard`（line 1462）改为 `ConsumerWidget`：

```dart
class _CommunityLoginCard extends ConsumerWidget {
  const _CommunityLoginCard();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final authState = ref.watch(authNotifierProvider);

    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        gradient: const LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [Color(0xFFF8FCF7), Color(0xFFF0F8EE)],
        ),
        borderRadius: BorderRadius.circular(24),
        border: Border.all(color: const Color(0xFFE8F0E5)),
      ),
      child: switch (authState) {
        Authenticated(user: final user) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              '欢迎回来，${user.nickname}',
              style: const TextStyle(
                color: Color(0xFF63B85E),
                fontSize: 16,
                fontWeight: FontWeight.w800,
              ),
            ),
            const SizedBox(height: 10),
            const Text(
              '去看看社区最新动态',
              style: TextStyle(
                color: Color(0xFF6E7A72),
                fontSize: 13,
                height: 1.5,
              ),
            ),
          ],
        ),
        _ => GestureDetector(
          onTap: () => Navigator.of(context).push(
            MaterialPageRoute(builder: (_) => const LoginScreen()),
          ),
          child: const Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                '立即登录',
                style: TextStyle(
                  color: Color(0xFF63B85E),
                  fontSize: 16,
                  fontWeight: FontWeight.w800,
                ),
              ),
              SizedBox(height: 10),
              Text(
                '登录后查看关注的论坛最新内容',
                style: TextStyle(
                  color: Color(0xFF6E7A72),
                  fontSize: 13,
                  height: 1.5,
                ),
              ),
            ],
          ),
        ),
      },
    );
  }
}
```

- [ ] **Step 5: 提交**

```bash
git add app/lib/presentation/home/seibox_shell.dart
git commit -m "feat: wire auth state into ProfilePage and CommunityLoginCard"
```

---

### Task 9: 启动时恢复认证会话

**Files:**
- Modify: `app/lib/app.dart`

- [ ] **Step 1: 修改 app.dart**

`SeiBoxApp` 从 `StatelessWidget` 改为 `ConsumerWidget`，在 `build` 中触发 `authNotifier.init()`。

但 `init()` 是异步的，不能在 `build` 中直接调用。改用 `ProviderContainer` 在 `main()` 中或通过 `ProviderScope` 的 `overrides` 触发。

最简单的方式：在 `SeiBoxApp` 外包一层 `_AuthInitWrapper`，在 `initState` 中触发。

```dart
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'core/config/app_config.dart';
import 'core/di/auth_providers.dart';
import 'core/network/api_client.dart';
import 'domain/model/game_models.dart';
import 'presentation/home/home_screen.dart';

/// 启动时从本地存储恢复认证会话。
class _AuthInitWrapper extends ConsumerStatefulWidget {
  final WidgetBuilder builder;

  const _AuthInitWrapper({required this.builder});

  @override
  ConsumerState<_AuthInitWrapper> createState() => _AuthInitWrapperState();
}

class _AuthInitWrapperState extends ConsumerState<_AuthInitWrapper> {
  @override
  void initState() {
    super.initState();
    // 微任务确保 build 完成后再异步恢复
    Future.microtask(
      () => ref.read(authNotifierProvider.notifier).init(),
    );
  }

  @override
  Widget build(BuildContext context) {
    return widget.builder(context);
  }
}
```

然后在 `SeiBoxApp.build` 的 `MaterialApp` 的 `home` 中包裹：

```dart
class SeiBoxApp extends StatelessWidget {
  const SeiBoxApp({super.key});

  @override
  Widget build(BuildContext context) {
    // ... theme setup 不变 ...

    return MaterialApp(
      title: 'SeiBox',
      debugShowCheckedModeBanner: false,
      theme: /* ... theme 不变 ... */,
      home: const _AuthInitWrapper(
        builder: (context) => const HomeScreen(),
      ),
    );
  }
}
```

注意：`SeiBoxApp` 保持 `StatelessWidget` 不变，仅新增 `_AuthInitWrapper`（`ConsumerStatefulWidget`）包裹 `home`。

- [ ] **Step 2: 提交**

```bash
git add app/lib/app.dart
git commit -m "feat: restore auth session on app startup"
```

---

### Task 10: 验证与修复

- [ ] **Step 1: 运行 flutter analyze**

```bash
cd app && flutter analyze
```

Expected: `No issues found!`（所有新增文件通过静态分析）

- [ ] **Step 2: 检查编译**

```bash
cd app && flutter build apk --debug
```

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: 手动验证清单**

以下验收项需在实际设备/模拟器上手动验证：
1. 从"我的"页点击"立即登录" → 进入 LoginScreen
2. 切换到注册模式 → 输入用户名/昵称/密码 → 注册成功自动返回
3. "我的"页显示真实昵称和用户名
4. 杀进程重启 → 自动恢复登录态（无需重新登录）
5. 点击"退出登录" → "我的"页回到未登录状态
6. 社区页登录卡片区分已登录/未登录状态

---

### 文件变更总览

| 操作 | 文件 |
|------|------|
| 新增 | `app/lib/domain/model/auth_models.dart` |
| 新增 | `app/lib/core/storage/token_storage.dart` |
| 新增 | `app/lib/core/network/auth_service.dart` |
| 新增 | `app/lib/core/di/auth_providers.dart` |
| 新增 | `app/lib/presentation/auth/login_screen.dart` |
| 修改 | `app/pubspec.yaml`（新增 flutter_secure_storage 依赖） |
| 修改 | `app/lib/core/di/providers.dart`（注入 tokenProvider + onUnauthorized） |
| 修改 | `app/lib/presentation/home/seibox_shell.dart`（ProfilePage + CommunityLoginCard） |
| 修改 | `app/lib/app.dart`（启动时恢复会话） |
