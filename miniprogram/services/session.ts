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
  roleName?: string;
  avatar?: string;
  createTime?: string;
  guideCompleted?: boolean;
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
 * 保存登录成功后的令牌与用户快照。
 */
export function saveLoginSession(login: LoginVO): void {
  if (!login.token) {
    throw new Error("登录凭证缺失，请重试");
  }
  const user: LoginUserSnapshot = {
    userId: login.userId,
    username: login.username,
    mobile: login.mobile,
    email: login.email,
    roleId: login.roleId,
    roleName: login.roleName,
    avatar: login.avatar,
    createTime: login.createTime,
    guideCompleted: login.guideCompleted,
    needActivation: login.needActivation,
    isActivated: login.isActivated,
    expireTime: login.expireTime,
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
  const stored = wx.getStorageSync(LOGIN_USER_STORAGE_KEY);
  if (!stored || typeof stored !== "object") {
    clearLoginSession();
    return null;
  }
  const user = stored as LoginUserSnapshot;
  if (typeof user.expireTime !== "number" || user.expireTime <= Date.now()) {
    clearLoginSession();
    return null;
  }
  return { token, user };
}

/**
 * 清理本地登录令牌与用户快照。
 */
export function clearLoginSession(): void {
  clearToken();
  wx.removeStorageSync(LOGIN_USER_STORAGE_KEY);
}
