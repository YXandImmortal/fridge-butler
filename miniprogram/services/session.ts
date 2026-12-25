import { LOGIN_USER_STORAGE_KEY } from "../config/index";
import type { LoginVO } from "./auth";
import { clearToken, getToken, setToken } from "./request";

/** 本地保存的登录用户快照 */
export interface LoginUserSnapshot {
  userId?: number;
  username?: string;
  mobile?: string;
  email?: string;
  roleId?: number;
  roleCode?: string;
  roleName?: string;
  avatar?: string;
  createTime?: string;
  guideCompleted?: boolean;
  requirePasswordChange?: boolean;
  needActivation?: boolean;
  isActivated?: boolean;
  expireTime?: number;
}

/** 当前登录会话 */
export interface LoginSession {
  token: string;
  user: LoginUserSnapshot;
}

/**
 * 判断用户是否需要进入激活页。
 */
export function needsActivation(user: { needActivation?: boolean; isActivated?: boolean }): boolean {
  return user.needActivation === true || user.isActivated === false;
}

/**
 * 读取本地保存的用户快照，不做有效性校验。
 */
function readUserSnapshot(): LoginUserSnapshot | null {
  const stored = wx.getStorageSync(LOGIN_USER_STORAGE_KEY);
  if (!stored || typeof stored !== "object") {
    return null;
  }
  return stored as LoginUserSnapshot;
}

/**
 * 标记当前会话需要重新激活（用于鉴权守卫处理未激活响应）。
 */
export function markSessionNeedsActivation(): void {
  const user = readUserSnapshot();
  if (!user) {
    return;
  }
  wx.setStorageSync(LOGIN_USER_STORAGE_KEY, {
    ...user,
    needActivation: true,
    isActivated: false,
  });
}

/**
 * 保存或合并更新登录令牌与用户快照。
 * <p>同一用户再次登录或激活后返回的 LoginVO 可能缺少邮箱等字段，此时保留原有快照字段。</p>
 */
export function saveLoginSession(login: LoginVO): void {
  if (!login.token) {
    throw new Error("登录凭证缺失，请重试");
  }
  const existing = readUserSnapshot();
  const base: LoginUserSnapshot =
    existing && login.userId !== undefined && existing.userId === login.userId ? existing : {};

  const user: LoginUserSnapshot = {
    userId: login.userId ?? base.userId,
    username: login.username ?? base.username,
    mobile: login.mobile ?? base.mobile,
    email: login.email ?? base.email,
    roleId: login.roleId ?? base.roleId,
    roleCode: login.roleCode ?? base.roleCode,
    roleName: login.roleName ?? base.roleName,
    avatar: login.avatar ?? base.avatar,
    createTime: login.createTime ?? base.createTime,
    guideCompleted: login.guideCompleted ?? base.guideCompleted,
    requirePasswordChange: login.requirePasswordChange ?? base.requirePasswordChange,
    needActivation: login.needActivation ?? base.needActivation,
    isActivated: login.isActivated ?? base.isActivated,
    expireTime: login.expireTime ?? base.expireTime,
  };
  setToken(login.token);
  wx.setStorageSync(LOGIN_USER_STORAGE_KEY, user);
}

/**
 * 读取当前有效登录会话；令牌缺失、快照损坏或已过期时返回 null 并清理。
 */
export function getLoginSession(): LoginSession | null {
  const token = getToken();
  if (!token) {
    clearLoginSession();
    return null;
  }
  const user = readUserSnapshot();
  if (!user) {
    clearLoginSession();
    return null;
  }
  if (typeof user.expireTime !== "number" || user.expireTime <= Date.now()) {
    clearLoginSession();
    return null;
  }
  return { token, user };
}

/**
 * 合并更新本地登录用户快照（用于资料、邮箱、头像变更后保持页面同步）。
 */
export function updateSessionUser(patch: Partial<LoginUserSnapshot>): void {
  const existing = readUserSnapshot();
  if (!existing) {
    return;
  }
  wx.setStorageSync(LOGIN_USER_STORAGE_KEY, { ...existing, ...patch });
}

/**
 * 清理本地登录令牌与用户快照。
 */
export function clearLoginSession(): void {
  clearToken();
  wx.removeStorageSync(LOGIN_USER_STORAGE_KEY);
}
