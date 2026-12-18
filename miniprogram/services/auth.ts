import { http } from "./request";

/** 微信登录请求参数 */
export interface WechatLoginRequest {
  code: string;
}

/** 微信手机号绑定请求参数 */
export interface WechatBindPhoneRequest {
  bindTicket: string;
  phoneCode: string;
}

/** 等级信息（仅使用登录响应所需字段） */
export interface LevelInfoVO {
  currentLevel?: number;
  levelName?: string;
  currentExp?: number;
  nextLevelExp?: number;
  progressPercent?: number;
}

/** 登录响应 */
export interface LoginVO {
  token: string;
  username?: string;
  mobile?: string;
  email?: string;
  roleName?: string;
  createTime?: string;
  roleId?: number;
  userId?: number;
  rememberMe?: boolean;
  avatar?: string;
  expireTime?: number;
  guideCompleted?: boolean;
  requirePasswordChange?: boolean;
  needActivation?: boolean;
  isActivated?: boolean;
  level?: LevelInfoVO;
  leveledUp?: boolean;
  expGained?: number;
  dailyExpToday?: number;
  dailyExpLimit?: number;
  badgesUnlocked?: unknown[];
}

/** 微信登录响应 */
export interface WechatLoginVO {
  needBindPhone?: boolean;
  bindTicket?: string;
  bindTicketExpireTime?: number;
  login?: LoginVO | null;
}

/**
 * 使用 wx.login 返回的临时凭证登录。
 */
export function wechatLogin(code: string): Promise<WechatLoginVO> {
  return http.post<WechatLoginVO>("/auth/wechat/login", { code } satisfies WechatLoginRequest, {
    withToken: false,
  });
}

/**
 * 使用绑定票据与 getPhoneNumber 临时凭证完成手机号绑定并登录。
 */
export function bindPhoneAndLogin(bindTicket: string, phoneCode: string): Promise<LoginVO> {
  return http.post<LoginVO>(
    "/auth/wechat/bind-phone",
    { bindTicket, phoneCode } satisfies WechatBindPhoneRequest,
    { withToken: false },
  );
}
