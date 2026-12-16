import {
    authForgotPassword,
    authRegisterUser,
    authResetPassword,
    authSendEmailCaptcha,
} from '@/api/generated/api/auth/auth'
import type {
    EmailCaptchaRequest,
    ForgotPasswordRequest,
    RegisterRequest,
    ResetPasswordRequest,
} from '@/api/generated/models'

/**
 * 认证流程 API 模块（注册、邮箱验证码、找回密码）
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
 * 通过邮箱发起找回密码
 */
export function forgotPassword(data: ForgotPasswordRequest) {
    return authForgotPassword(data)
}

/**
 * 使用邮箱验证码重置密码
 */
export function resetPassword(data: ResetPasswordRequest) {
    return authResetPassword(data)
}
