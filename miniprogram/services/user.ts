import { http } from "./request";

/** 用户信息 */
export interface UserInfoVO {
  username?: string;
  avatar?: string;
  mobile?: string;
  email?: string;
  roleName?: string;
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

/**
 * 查询当前登录用户信息。
 */
export function getUserInfo(): Promise<UserInfoVO> {
  return http.get<UserInfoVO>("/user/info");
}

/**
 * 发送绑定/修改邮箱验证码。
 */
export function sendBindEmailCaptcha(email: string): Promise<void> {
  return http.post<void>("/user/email/captcha", { email } satisfies UserEmailCaptchaRequest);
}

/**
 * 绑定或修改当前登录用户邮箱。
 */
export function bindEmail(email: string, captcha: string): Promise<ExpActionResultVO> {
  return http.post<ExpActionResultVO>(
    "/user/email",
    { email, captcha } satisfies BindEmailRequest,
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
