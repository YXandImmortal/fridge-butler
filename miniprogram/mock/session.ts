import { isMockAvailable, setMockEnabled } from "./mode";
import { resetMockData } from "./request";
import { createMockLoginVO } from "./data";
import { clearLoginSession, saveLoginSession } from "../services/session";

/**
 * 进入 Mock 走查模式：开启标记、重置 Mock 数据并写入 Mock 登录会话。
 *
 * @param pendingActivation 是否写入未激活会话用于激活页走查
 * @returns 是否成功进入（非开发环境返回 false）
 */
export function enterMockMode(pendingActivation = false): boolean {
  if (!isMockAvailable()) {
    return false;
  }
  setMockEnabled(true);
  resetMockData();
  saveLoginSession(createMockLoginVO(!pendingActivation));
  return true;
}

/**
 * 退出 Mock 走查模式：关闭标记、清理 Mock 会话并重置演示数据。
 */
export function exitMockMode(): void {
  setMockEnabled(false);
  clearLoginSession();
  resetMockData();
}
