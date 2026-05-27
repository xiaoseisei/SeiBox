/**
 * SeiBox 开发者门户 API 服务层。
 *
 * 封装所有后端接口调用，统一错误处理。
 */

const BASE_URL = '/api/developer';

/** 统一响应格式 */
interface ApiResponse<T> {
  code: number;
  message: string;
  data: T;
}

/** 游戏列表项 */
export interface GameSummary {
  id: number;
  name: string;
  description: string;
  category: string;
  status: string;
  latestVersion: string | null;
  iconUrl: string;
  installCount: number;
  reviewStatus?: string;
  reviewComment?: string | null;
  reviewedAt?: string | null;
  reviewedBy?: string | null;
}

/** 新增游戏请求 */
export interface CreateGamePayload {
  name: string;
  description: string;
  category: string;
  iconUrl: string;
}

/** 版本列表项 */
export interface GameVersion {
  id: number;
  gameId: number;
  version: string;
  fileSizeBytes: number;
  sha256: string;
  changelog: string;
  forceUpdate: boolean;
  status: string;
  manifestName: string;
  entry: string;
  assetCount: number;
  createdAt: string;
  errorCode?: string | null;
  errorMessage?: string | null;
  failedAt?: string | null;
}

/** 预检识别响应 */
export interface InspectResult {
  inspectToken: string;
  fileName: string;
  sizeBytes: number;
  sha256: string;
  manifest: {
    name: string;
    version: string;
    entry: string;
    assets: string[];
    permissions?: string[];
    window?: { width: number; height: number };
  };
  validation: ValidationDetails;
}

export interface ValidationDetails {
  manifestFound: boolean;
  entryFound: boolean;
  shellFound: boolean;
  assetsResolved: boolean;
  checksPassed: number;
  checksTotal: number;
}

/** 发布响应 */
export interface PublishResult {
  gameId: number;
  version: string;
  sha256: string;
  sizeBytes: number;
  status: string;
  createdAt: string;
}

/** 通用错误响应 */
export interface ApiError {
  errorCode: string;
}

import { authFetch, getAccessToken } from './auth';

/**
 * 通用请求封装（带认证头 + 401 自动刷新）。
 */
async function request<T>(url: string, options?: RequestInit): Promise<T> {
  return authFetch(url, options) as Promise<T>;
}

/**
 * 获取开发者游戏列表。
 */
export async function listGames(): Promise<GameSummary[]> {
  return request<GameSummary[]>(`${BASE_URL}/games`);
}

/**
 * 按状态获取开发者游戏列表。
 *
 * status:
 * - active：草稿/已发布
 * - archived：已归档
 * - all：全部
 */
export async function listGamesByStatus(
  status: 'active' | 'archived' | 'all' = 'active',
): Promise<GameSummary[]> {
  return request<GameSummary[]>(`${BASE_URL}/games?status=${status}`);
}

/**
 * 新增游戏。
 */
export async function createGame(
  payload: CreateGamePayload,
): Promise<GameSummary> {
  return request<GameSummary>(`${BASE_URL}/games`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

/**
 * 归档游戏（软删除）。
 */
export async function archiveGame(gameId: number): Promise<void> {
  await request<void>(`${BASE_URL}/games/${gameId}/archive`, {
    method: 'PATCH',
  });
}

/**
 * 恢复归档游戏。
 */
export async function restoreGame(gameId: number): Promise<void> {
  await request<void>(`${BASE_URL}/games/${gameId}/restore`, {
    method: 'PATCH',
  });
}

/**
 * 提交游戏审核。
 */
export async function submitGameForReview(gameId: number): Promise<void> {
  await request<void>(`${BASE_URL}/games/${gameId}/submit`, {
    method: 'POST',
  });
}

/**
 * 获取游戏版本列表。
 */
export async function listVersions(gameId: number): Promise<GameVersion[]> {
  return request<GameVersion[]>(`${BASE_URL}/games/${gameId}/versions`);
}

/**
 * 获取待审核游戏列表。
 */
export async function listPendingReviewGames(): Promise<GameSummary[]> {
  return request<GameSummary[]>(`${BASE_URL}/admin/games/pending`);
}

/**
 * 通过审核。
 */
export async function approveGame(
  gameId: number,
  reviewer?: string,
): Promise<void> {
  const suffix = reviewer ? `?reviewer=${encodeURIComponent(reviewer)}` : '';
  await request<void>(`${BASE_URL}/admin/games/${gameId}/approve${suffix}`, {
    method: 'POST',
  });
}

/**
 * 驳回审核。
 */
export async function rejectGame(
  gameId: number,
  comment: string,
  reviewer?: string,
): Promise<void> {
  const suffix = reviewer ? `?reviewer=${encodeURIComponent(reviewer)}` : '';
  await request<void>(`${BASE_URL}/admin/games/${gameId}/reject${suffix}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ comment }),
  });
}

/**
 * 预检识别游戏包。
 */
export async function inspectPackage(file: File): Promise<InspectResult> {
  const formData = new FormData();
  formData.append('file', file);

  // FormData 上传不走 authFetch（因为需要特殊 Content-Type）
  // 但需手动注入 Authorization 头
  const headers: Record<string, string> = {};
  const token = getAccessToken();
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }

  const res = await fetch(`${BASE_URL}/packages/inspect`, {
    method: 'POST',
    headers,
    body: formData,
    credentials: 'include',
  });
  const json: ApiResponse<InspectResult> = await res.json();

  if (!res.ok || json.code !== 0) {
    const error = (json.data as unknown) as ApiError;
    throw new Error(json.message || error?.errorCode || '预检识别失败');
  }

  return json.data;
}

/**
 * 正式发布游戏版本。
 */
export async function publishVersion(
  gameId: number,
  inspectToken: string,
  version: string,
  changelog?: string,
  forceUpdate?: boolean,
): Promise<PublishResult> {
  return request<PublishResult>(
    `${BASE_URL}/games/${gameId}/versions/publish`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        inspectToken,
        version,
        changelog: changelog || '',
        forceUpdate: forceUpdate || false,
      }),
    },
  );
}

/**
 * 删除游戏版本。
 */
export async function deleteVersion(
  gameId: number,
  version: string,
): Promise<void> {
  await request<void>(`${BASE_URL}/games/${gameId}/versions/${version}`, {
    method: 'DELETE',
  });
}
