/**
 * 认证 API 服务层。
 *
 * 设计：
 * - Access Token → JS 内存变量（关标签页即丢，防 XSS）
 * - Refresh Token → HttpOnly Cookie（浏览器自动携带，JS 不可读）
 * - 页面刷新 → /api/auth/refresh 静默恢复 access token
 */

const AUTH_BASE = '/api/auth';

export interface LoginPayload {
  username: string;
  password: string;
}

export interface AuthTokens {
  accessToken: string;
  refreshToken: string;
  userId: number;
  nickname: string;
  role: string;
}

let accessToken: string | null = null;
let currentUserId: number | null = null;
let currentNickname: string | null = null;
let refreshPromise: Promise<boolean> | null = null;

export function getAccessToken(): string | null {
  return accessToken;
}

export function getCurrentUserId(): number | null {
  return currentUserId;
}

export function getCurrentNickname(): string | null {
  return currentNickname;
}

export function isAuthenticated(): boolean {
  return accessToken !== null;
}

/** 注册。注册成功后自动登录，返回 token pair。 */
export async function register(payload: {
  username: string;
  password: string;
  nickname?: string;
}): Promise<AuthTokens> {
  const res = await fetch(`${AUTH_BASE}/register`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-Device-Info': 'web',
    },
    credentials: 'include',
    body: JSON.stringify(payload),
  });

  const json = await res.json();
  if (!res.ok || json.code !== 0) {
    throw new Error(json.message || '注册失败');
  }

  const tokens: AuthTokens = json.data;
  accessToken = tokens.accessToken;
  currentUserId = tokens.userId;
  currentNickname = tokens.nickname;
  return tokens;
}

/** 登录。Refresh token 由服务端 Set-Cookie 自动存储。 */
export async function login(payload: LoginPayload): Promise<AuthTokens> {
  const res = await fetch(`${AUTH_BASE}/login`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-Device-Info': 'web',
    },
    credentials: 'include',
    body: JSON.stringify(payload),
  });

  const json = await res.json();
  if (!res.ok || json.code !== 0) {
    throw new Error(json.message || '登录失败');
  }

  const tokens: AuthTokens = json.data;
  accessToken = tokens.accessToken;
  currentUserId = tokens.userId;
  currentNickname = tokens.nickname;
  return tokens;
}

/** 静默刷新 access token（通过 Cookie 中的 refresh token）。 */
export async function refreshAccessToken(): Promise<boolean> {
  if (refreshPromise) return refreshPromise;

  refreshPromise = (async () => {
    try {
      const res = await fetch(`${AUTH_BASE}/refresh`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'X-Device-Info': 'web' },
      });

      const json = await res.json();
      if (!res.ok || json.code !== 0) {
        clearAuth();
        return false;
      }

      accessToken = json.data.accessToken;
      currentUserId = json.data.userId;
      currentNickname = json.data.nickname;
      return true;
    } catch {
      clearAuth();
      return false;
    } finally {
      refreshPromise = null;
    }
  })();

  return refreshPromise;
}

/** 登出。撤销 refresh token + 清空本地状态。 */
export async function logout(): Promise<void> {
  try {
    await fetch(`${AUTH_BASE}/logout`, {
      method: 'POST',
      credentials: 'include',
    });
  } finally {
    clearAuth();
  }
}

function clearAuth() {
  accessToken = null;
  currentUserId = null;
  currentNickname = null;
}

/**
 * 带认证头的 fetch 封装。
 * 自动注入 Authorization，401 时自动刷新重试一次。
 */
export async function authFetch(
  url: string,
  options: RequestInit = {},
): Promise<any> {
  const headers: Record<string, string> = {
    ...((options.headers as Record<string, string>) || {}),
  };

  if (accessToken) {
    headers['Authorization'] = `Bearer ${accessToken}`;
  }

  let res = await fetch(url, {
    ...options,
    headers,
    credentials: 'include',
  });

  // 401 → 尝试刷新 token 后重放一次
  if (res.status === 401 && accessToken) {
    const refreshed = await refreshAccessToken();
    if (refreshed) {
      headers['Authorization'] = `Bearer ${accessToken}`;
      res = await fetch(url, {
        ...options,
        headers,
        credentials: 'include',
      });
    }
  }

  // 仍然 401 → 清空状态（布局层会检测并跳转登录）
  if (res.status === 401) {
    clearAuth();
    throw new Error('会话已过期，请重新登录');
  }

  const json = await res.json();
  if (!res.ok || json.code !== 0) {
    throw new Error(json.message || '请求失败');
  }

  return json.data;
}
