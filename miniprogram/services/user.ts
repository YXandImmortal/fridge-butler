import { http } from "./request";
import type { LoginVO } from "./auth";

/** 用户信息 */
export interface UserInfoVO {
  username?: string;
  avatar?: string;
  mobile?: string;
  email?: string;
  roleName?: string;
  roleCode?: string;
  createTime?: string;
  guideCompleted?: boolean;
  isActivated?: boolean;
}

/** 绑定邮箱验证码请求 */
export interface UserEmailCaptchaRequest {
  email: string;
}

/** 绑定邮箱请求 */
export interface BindEmailRequest {
  email: string;
  captcha: string;
  /** 目标邮箱已绑定其他账号时，需显式确认合并账号数据 */
  confirmMerge?: boolean;
}

/** 绑定邮箱验证码发送结果 */
export interface UserEmailCaptchaResultVO {
  /** 目标邮箱是否已绑定其他账号；为 true 时绑定会合并账号数据 */
  willMerge?: boolean;
}

/** 更新用户资料请求 */
export interface UserUpdateRequest {
  username: string;
  mobile?: string;
}

/** 更新头像请求 */
export interface UserUpdateAvatarRequest {
  avatar: string;
}

/** 动作执行结果（绑定邮箱等会返回 EXP） */
export interface ExpActionResultVO {
  expGained?: number;
  leveledUp?: boolean;
  currentLevel?: number;
}

/** 绑定邮箱结果 */
export interface BindEmailResultVO extends ExpActionResultVO {
  /** 是否发生了账号合并（当前账号数据已并入邮箱所属账号） */
  merged?: boolean;
  /** 合并后目标账号的登录信息 */
  login?: LoginVO;
}

/**
 * 查询当前登录用户信息。
 */
export function getUserInfo(): Promise<UserInfoVO> {
  return http.get<UserInfoVO>("/user/info");
}

/**
 * 发送绑定/修改邮箱验证码。
 */
export function sendBindEmailCaptcha(email: string): Promise<UserEmailCaptchaResultVO> {
  return http.post<UserEmailCaptchaResultVO>(
    "/user/email/captcha",
    { email } satisfies UserEmailCaptchaRequest,
  );
}

/**
 * 绑定或修改当前登录用户邮箱。
 */
export function bindEmail(
  email: string,
  captcha: string,
  confirmMerge = false,
): Promise<BindEmailResultVO> {
  return http.post<BindEmailResultVO>(
    "/user/email",
    { email, captcha, confirmMerge } satisfies BindEmailRequest,
  );
}

/**
 * 查询当前登录用户是否已绑定合法邮箱。
 */
export function isEmailBound(): Promise<boolean> {
  return http.get<boolean>("/user/email/bound");
}

/**
 * 更新当前登录用户资料。
 */
export function updateUser(data: UserUpdateRequest): Promise<void> {
  return http.patch<void>("/user/update-info", data);
}

/**
 * 更新当前登录用户头像。
 */
export function updateAvatar(avatar: string): Promise<void> {
  return http.patch<void>("/user/update-avatar", { avatar } satisfies UserUpdateAvatarRequest);
}
