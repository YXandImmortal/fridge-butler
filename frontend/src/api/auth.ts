import {
    authRegisterUser,
    authResetPassword,
    authSendEmailCaptcha,
} from '@/api/generated/api/auth/auth'
import type {
    EmailCaptchaRequest,
    RegisterRequest,
    ResetPasswordRequest,
} from '@/api/generated/models'

/**
 * 认证流程 API 模块（注册、邮箱验证码、重置密码）
 */

/**
 * 注册新用户
 */
export function registerUser(data: RegisterRequest) {
    return authRegisterUser(data)
}

/**
 * 发送认证场景邮箱验证码
 */
export function sendEmailCaptcha(data: EmailCaptchaRequest) {
    return authSendEmailCaptcha(data)
}

/**
 * 使用邮箱验证码重置密码
 */
export function resetPassword(data: ResetPasswordRequest) {
    return authResetPassword(data)
}
