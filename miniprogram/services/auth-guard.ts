import { ApiError } from "./request";
import {
  clearLoginSession,
  getLoginSession,
  markSessionNeedsActivation,
  needsActivation,
} from "./session";
import type { LoginSession } from "./session";

const LOGIN_ROUTE = "/pages/login/login";
const ACTIVATION_ROUTE = "/pages/activation/activation";

let redirecting = false;

function redirectTo(url: string): void {
  if (redirecting) {
    return;
  }
  redirecting = true;
  wx.reLaunch({
    url,
    complete: () => {
      setTimeout(() => {
        redirecting = false;
      }, 500);
    },
  });
}

/**
 * 确认存在有效登录会话；无会话时清理并跳转登录页。
 */
export function ensureLoggedIn(): LoginSession | null {
  const session = getLoginSession();
  if (!session) {
    redirectTo(LOGIN_ROUTE);
    return null;
  }
  return session;
}

/**
 * 确认存在有效且已激活的登录会话；必要时跳转登录页或激活页。
 */
export function ensureActiveSession(): LoginSession | null {
  const session = ensureLoggedIn();
  if (!session) {
    return null;
  }
  if (needsActivation(session.user)) {
    redirectTo(ACTIVATION_ROUTE);
    return null;
  }
  return session;
}

/**
 * 统一处理受保护页面的鉴权错误。
 *
 * @returns true 表示错误已被守卫处理并触发页面跳转
 */
export function handleAuthError(error: unknown): boolean {
  if (!(error instanceof ApiError)) {
    return false;
  }
  if (error.httpStatus === 401 || error.code === 401) {
    clearLoginSession();
    redirectTo(LOGIN_ROUTE);
    return true;
  }
  if (error.code === 460) {
    markSessionNeedsActivation();
    redirectTo(ACTIVATION_ROUTE);
    return true;
  }
  return false;
}
