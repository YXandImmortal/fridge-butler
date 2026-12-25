import { API_BASE_URL } from "../config/index";
import { isMockEnabled } from "../mock/mode";
import { ApiError, http } from "./request";
import type { LoginVO } from "./auth";

/** Mock 走查用的固定验证码 ID 与验证码 */
export const MOCK_CAPTCHA_ID = "mock-captcha-id";
export const MOCK_CAPTCHA_CODE = "1234";

/** 管理端数据看板统计 */
export interface AdminDashboardStatsVO {
  userTotal?: number;
  userToday?: number;
  fridgeTotal?: number;
  itemTotal?: number;
  activeToday?: number;
}

/** 管理端趋势（每日新增与活跃） */
export interface AdminTrendVO {
  date?: string;
  newUsers?: number;
  activeUsers?: number;
}

/** 健康组件状态汇总 */
export interface SystemHealthSummaryVO {
  up?: number;
  degraded?: number;
  down?: number;
  unknown?: number;
  disabled?: number;
}

/** 系统信息 */
export interface SystemHealthSystemInfoVO {
  systemName?: string;
  version?: string;
  profile?: string;
  buildTime?: string;
  uptimeSeconds?: number;
}

/** 单个组件状态 */
export interface SystemHealthComponentVO {
  key?: string;
  name?: string;
  status?: string;
  latencyMs?: number;
  message?: string;
  details?: Record<string, unknown>;
  checkedAt?: string;
}

/** 系统健康概览 */
export interface SystemHealthOverviewVO {
  overallStatus?: string;
  score?: number;
  checkedAt?: string;
  summary?: SystemHealthSummaryVO;
  systemInfo?: SystemHealthSystemInfoVO;
  components?: SystemHealthComponentVO[];
}

/** 重要通知模板 */
export interface ImportantNoticeVO {
  id?: number;
  title?: string;
  content?: string;
  priority?: number;
  status?: string;
  broadcastCount?: number;
  broadcastTime?: string;
  createTime?: string;
}

/** 分页结果 */
export interface PageResult<T> {
  list?: T[];
  total?: number;
}

/** 管理员登录请求 */
export interface AdminLoginRequest {
  account: string;
  password: string;
  captcha: string;
  captchaId: string;
  rememberMe?: boolean;
}

/**
 * 拉取图形验证码，返回验证码 ID（来自响应头 X-Captcha-Id）与图片 data URL。
 */
export function fetchCaptcha(): Promise<{ captchaId: string; imageBase64: string; mockCode?: string }> {
  if (isMockEnabled()) {
    // Mock 走查不请求真实后端，固定验证码由登录页以文字展示
    return Promise.resolve({
      captchaId: MOCK_CAPTCHA_ID,
      imageBase64: "",
      mockCode: MOCK_CAPTCHA_CODE,
    });
  }
  return new Promise((resolve, reject) => {
    wx.request({
      url: `${API_BASE_URL}/captcha/generate`,
      method: "GET",
      responseType: "arraybuffer",
      success: (res) => {
        if (res.statusCode < 200 || res.statusCode >= 300) {
          reject(new ApiError(res.statusCode, "验证码加载失败", res.statusCode));
          return;
        }
        const header = (res.header || {}) as Record<string, string>;
        const captchaId = header["X-Captcha-Id"] || header["x-captcha-id"] || "";
        const base64 = wx.arrayBufferToBase64(res.data as ArrayBuffer);
        resolve({ captchaId, imageBase64: `data:image/png;base64,${base64}` });
      },
      fail: (err) => {
        reject(new ApiError(-1, err.errMsg || "验证码加载失败", 0));
      },
    });
  });
}

/**
 * 管理员账号密码登录（登录接口需要图形验证码）。
 */
export function adminLogin(data: AdminLoginRequest): Promise<LoginVO> {
  return http.post<LoginVO>("/auth/login", data, { withToken: false });
}

/**
 * 查询数据看板核心统计。
 */
export function getDashboardStats(): Promise<AdminDashboardStatsVO> {
  return http.get<AdminDashboardStatsVO>("/admin/dashboard/stats");
}

/**
 * 查询用户新增与活跃趋势。
 */
export function getDashboardTrend(days = 7): Promise<AdminTrendVO[]> {
  return http.get<AdminTrendVO[]>("/admin/dashboard/trend", { days });
}

/**
 * 查询系统健康概览。
 */
export function getHealthOverview(): Promise<SystemHealthOverviewVO> {
  return http.get<SystemHealthOverviewVO>("/admin/health/overview");
}

/**
 * 分页查询重要通知模板。
 */
export function listImportantNotices(page = 1, size = 10): Promise<PageResult<ImportantNoticeVO>> {
  return http.get<PageResult<ImportantNoticeVO>>("/admin/notification/important", { page, size });
}

/**
 * 广播一条重要通知给全体用户。
 */
export function broadcastImportantNotice(title: string, content: string): Promise<void> {
  return http.post<void>("/admin/notification/broadcast", { title, content });
}

/**
 * 按模板 ID 重新广播重要通知。
 */
export function rebroadcastImportantNotice(id: number): Promise<void> {
  return http.post<void>(`/admin/notification/important/${id}/broadcast`);
}

/**
 * 关闭重要通知广播（新用户不再初始化该通知）。
 */
export function closeImportantNotice(id: number): Promise<void> {
  return http.patch<void>(`/admin/notification/important/${id}/close`);
}

/**
 * 首次登录（或管理员重置密码后）设置新密码，无需原密码和验证码。
 */
export function initAdminPassword(newPassword: string, confirmNewPassword: string): Promise<void> {
  return http.post<void>("/user/init-password", { newPassword, confirmNewPassword });
}
