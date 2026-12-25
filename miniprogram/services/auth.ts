import { http } from "./request";

/** 微信登录请求参数 */
export interface WechatLoginRequest {
  code: string;
}

/** 微信绑定邮箱验证码请求参数 */
export interface WechatBindEmailCaptchaRequest {
  bindTicket: string;
  email: string;
}

/** 微信绑定邮箱账号请求参数 */
export interface WechatBindEmailRequest {
  bindTicket: string;
  email: string;
  captcha: string;
}

/** 微信新建账号请求参数 */
export interface WechatRegisterRequest {
  bindTicket: string;
  username: string;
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
  roleCode?: string;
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

/** 微信一键登录响应 */
export interface WechatLoginVO {
  needBindAccount?: boolean;
  bindTicket?: string;
  bindTicketExpireTime?: number;
  login?: LoginVO | null;
}

/**
 * 使用 wx.login 返回的临时凭证一键登录。
 */
export function wechatLogin(code: string): Promise<WechatLoginVO> {
  return http.post<WechatLoginVO>("/auth/wechat/login", { code } satisfies WechatLoginRequest, {
    withToken: false,
  });
}

/**
 * 向待绑定账号的邮箱发送验证码。
 */
export function sendWechatBindEmailCaptcha(bindTicket: string, email: string): Promise<void> {
  return http.post<void>(
    "/auth/wechat/bind-email/captcha",
    { bindTicket, email } satisfies WechatBindEmailCaptchaRequest,
    { withToken: false },
  );
}

/**
 * 使用邮箱验证码绑定已有账号并登录。
 */
export function bindWechatEmail(bindTicket: string, email: string, captcha: string): Promise<LoginVO> {
  return http.post<LoginVO>(
    "/auth/wechat/bind-email",
    { bindTicket, email, captcha } satisfies WechatBindEmailRequest,
    { withToken: false },
  );
}

/**
 * 使用用户名创建新账号并登录。
 */
export function registerWechatAccount(bindTicket: string, username: string): Promise<LoginVO> {
  return http.post<LoginVO>(
    "/auth/wechat/register",
    { bindTicket, username } satisfies WechatRegisterRequest,
    { withToken: false },
  );
}
