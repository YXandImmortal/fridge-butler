/** 开发环境后端地址（本地联调需在微信开发者工具中勾选“不校验合法域名”） */
const DEV_API_BASE_URL = "http://localhost:8081/api";

/** 体验版 / 正式版后端地址 */
const PROD_API_BASE_URL = "https://fridge-butler.top/api";

type MiniProgramEnvVersion = "develop" | "trial" | "release";

const BASE_URL_MAP: Record<MiniProgramEnvVersion, string> = {
  develop: DEV_API_BASE_URL,
  trial: PROD_API_BASE_URL,
  release: PROD_API_BASE_URL,
};

/**
 * 按小程序运行版本解析后端 API 基础地址。
 */
function resolveApiBaseUrl(): string {
  try {
    const envVersion = wx.getAccountInfoSync().miniProgram.envVersion as MiniProgramEnvVersion;
    return BASE_URL_MAP[envVersion] ?? DEV_API_BASE_URL;
  } catch {
    return DEV_API_BASE_URL;
  }
}

/** 后端 API 基础地址 */
export const API_BASE_URL = resolveApiBaseUrl();

/** 默认请求超时时间（毫秒） */
export const REQUEST_TIMEOUT_MS = 15000;

/** 登录令牌本地存储键 */
export const TOKEN_STORAGE_KEY = "fridge_butler_token";

/** 登录用户快照本地存储键 */
export const LOGIN_USER_STORAGE_KEY = "fridge_butler_login_user";

/** Mock 走查模式本地存储键（仅开发环境可用） */
export const MOCK_ENABLED_STORAGE_KEY = "fridge_butler_mock_enabled";
