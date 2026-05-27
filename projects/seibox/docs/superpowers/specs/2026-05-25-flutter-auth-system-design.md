# Flutter 客户端认证体系设计

## 背景

SeiBox 后端认证系统已完整实现（注册/登录/刷新/登出/获取当前用户），dev-portal 前端也已完整接入。Flutter 客户端 `ApiClient` 预留了 `tokenProvider` 和 `onUnauthorized` 回调，但从未连接。本项目补齐 Flutter 侧认证层，打通完整的用户账户体系。

## 目标

1. Flutter 客户端具备完整的注册、登录、Token 持久化、自动刷新能力
2. "我的"页和"社区"页根据登录态显示不同内容
3. 后续功能（在玩记录同步、社区互动等）可以直接复用认证基础设施

## 不改动

- 后端所有认证代码（`AuthController`、`AuthService`、`JwtService`、`SecurityConfig` 等）— 已完整
- dev-portal 认证代码 — 已完整
- `ApiClient` 现有结构 — `tokenProvider` 和 `onUnauthorized` 回调已预留，只注入不修改

## 新增文件

### 1. `app/lib/core/storage/token_storage.dart`

对 `flutter_secure_storage` 的薄封装，提供四个方法：

```dart
class TokenStorage {
  Future<String?> readAccessToken();
  Future<String?> readRefreshToken();
  Future<void> saveTokens(String access, String refresh);
  Future<void> clearTokens();
}
```

存储 key：`seibox_access_token` / `seibox_refresh_token`

### 2. `app/lib/core/network/auth_service.dart`

包装 5 个认证 API 端点，使用独立的 `ApiClient` 实例（不带 token 拦截器，避免循环依赖）：

```dart
class AuthService {
  Future<LoginResponse> login(String username, String password);
  Future<LoginResponse> register(String username, String password, String nickname);
  Future<LoginResponse> refresh(String refreshToken);
  Future<CurrentUserResponse> getMe();
  Future<void> logout(String refreshToken);
}
```

注册成功直接返回 token（等同于自动登录），无需用户注册后二次登录。

### 3. `app/lib/core/di/auth_providers.dart`

Riverpod provider 定义，暴露三个全局实例：

- `tokenStorageProvider` — `TokenStorage` 单例
- `authServiceProvider` — `AuthService` 单例
- `authNotifierProvider` — `StateNotifierProvider<AuthNotifier, AuthState>`

### 4. `app/lib/presentation/auth/login_screen.dart`

登录/注册 UI，单页双模式设计：
- 顶部 SegmentedControl 切换登录/注册
- 登录模式：用户名 + 密码 + 登录按钮
- 注册模式：用户名 + 昵称 + 密码 + 确认密码 + 注册按钮
- 表单校验（用户名非空、密码最小长度、确认密码一致）
- 错误提示（网络错误、用户名已存在、密码错误等）
- 成功后 `Navigator.pop()`

## 修改文件

### 5. `app/lib/core/di/providers.dart`

```dart
// 修改前：apiClientProvider 未注入回调
final apiClientProvider = Provider<ApiClient>((ref) {
  return ApiClient(tokenProvider: null, onUnauthorized: null);
});

// 修改后：注入认证回调
final apiClientProvider = Provider<ApiClient>((ref) {
  return ApiClient(
    tokenProvider: () => ref.read(tokenStorageProvider).readAccessToken(),
    onUnauthorized: () => ref.read(authNotifierProvider.notifier).refreshSession(),
  );
});
```

### 6. `app/lib/presentation/home/seibox_shell.dart`

两处改动：
- **"我的"页 `ProfilePage`**：监听 `authNotifierProvider`，已登录显示真实头像/昵称/统计，未登录显示"立即登录"按钮（点击跳转 `LoginScreen`）
- **"社区"页 `_CommunityLoginCard`**：监听 `authNotifierProvider`，已登录显示欢迎文案，未登录显示登录引导卡片，点击跳转 `LoginScreen`

### 7. `app/lib/app.dart`

启动时触发 `authNotifier.init()`，尝试从本地存储恢复 token 会话。

## 状态机设计

```
App 启动
  → AuthNotifier.init()
    → TokenStorage.read() 有 token
      → 调用 GET /api/auth/me 验证
        → 200 → AuthState.authenticated(user)
        → 401 → TokenStorage.clear() → AuthState.unauthenticated
    → TokenStorage.read() 无 token
      → AuthState.unauthenticated

用户登录/注册
  → AuthNotifier.login/register()
    → AuthService.login/register()
      → 200 → TokenStorage.save() → AuthState.authenticated(user)
      → 4xx/5xx → 局部错误提示，状态不变

Token 过期（API 调用返回 401）
  → ApiClient.onUnauthorized()
    → AuthNotifier.refreshSession()
      → AuthService.refresh()
        → 200 → TokenStorage.save() → 重试原请求
        → 401 → AuthNotifier.logout() → AuthState.unauthenticated → 跳转 LoginScreen

用户主动登出
  → AuthNotifier.logout()
    → AuthService.logout()
    → TokenStorage.clear()
    → AuthState.unauthenticated
```

## AuthState 定义

```dart
sealed class AuthState {}

class AuthLoading extends AuthState {}           // 启动时检查本地 token

class Unauthenticated extends AuthState {}       // 无有效 token

class Authenticated extends AuthState {          // 已登录
  final CurrentUserResponse user;
  Authenticated(this.user);
}
```

## 错误处理

| 场景 | 处理 |
|------|------|
| 网络超时/断网 | 提示"网络连接失败，请检查网络后重试" |
| 用户名已存在（注册） | 提示"该用户名已被注册" |
| 用户名或密码错误（登录） | 提示"用户名或密码错误" |
| Token 刷新失败 | 清除本地 token，跳转登录页 |
| flutter_secure_storage 不可用 | 降级为内存存储（本次会话有效） |

## 依赖

- `flutter_secure_storage` — **需新增**，当前 pubspec.yaml 中不存在。推荐版本 `^10.0.0`（2026 年最新稳定版，支持 Android Keystore / iOS Keychain）
- `flutter_riverpod` — 已在项目中使用（`^2.6.1`）
- 其余依赖（`dio`、`sqflite`、`path_provider` 等）— 不变

## 验收标准

1. 用户可以从"我的"页点击"立即登录"进入登录页
2. 用户可以切换到注册模式创建新账户，注册成功后自动登录
3. 登录成功后"我的"页显示真实用户信息（头像、昵称、统计）
4. Token 持久化到设备安全存储，杀进程重启后自动恢复登录态
5. API 返回 401 时自动尝试刷新 token，刷新失败则跳转登录页
6. 登出后清除本地 token，"我的"页回到未登录状态
7. 所有网络异常有中文错误提示
8. 登录/注册表单有基本校验（非空、密码长度、确认密码一致）
