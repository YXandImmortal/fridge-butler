import { MOCK_ENABLED_STORAGE_KEY } from "../config/index";
import { MOCK_MODE_ENABLED } from "../config/mock";

type MiniProgramEnvVersion = "develop" | "trial" | "release";

function getEnvVersion(): MiniProgramEnvVersion {
  try {
    const envVersion = wx.getAccountInfoSync().miniProgram.envVersion;
    if (envVersion === "trial" || envVersion === "release") {
      return envVersion;
    }
    return "develop";
  } catch {
    return "develop";
  }
}

/**
 * 是否允许使用 Mock 走查模式（配置开关开启，且仅开发环境可用）。
 */
export function isMockAvailable(): boolean {
  return MOCK_MODE_ENABLED && getEnvVersion() === "develop";
}

/**
 * 当前是否已开启 Mock 走查模式。
 */
export function isMockEnabled(): boolean {
  return isMockAvailable() && wx.getStorageSync(MOCK_ENABLED_STORAGE_KEY) === "1";
}

/**
 * 设置 Mock 走查模式开关；非开发环境不会开启。
 */
export function setMockEnabled(enabled: boolean): void {
  if (enabled) {
    if (!isMockAvailable()) {
      return;
    }
    wx.setStorageSync(MOCK_ENABLED_STORAGE_KEY, "1");
    return;
  }
  wx.removeStorageSync(MOCK_ENABLED_STORAGE_KEY);
}
