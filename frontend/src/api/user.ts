import {authLogin} from '@/api/generated/api/auth/auth'
import {
    userBindEmail,
    userChangePassword,
    userCompleteGuide,
    userGetUserInfo,
    userInitPassword,
    userIsEmailBound,
    userSendBindEmailCaptcha,
    userUpdateAvatar,
    userUpdateUser,
} from '@/api/generated/api/user/user'
import type {
    BindEmailRequest,
    LoginRequest,
    UserChangePasswordRequest,
    UserInitPasswordRequest,
    UserUpdateRequest,
} from '@/api/generated/models'

/**
 * 用户认证与信息管理 API 模块
 */

/**
 * 用户登录
 * @param data 登录参数
 */
export function login(data: LoginRequest) {
    return authLogin(data)
}

/**
 * 获取当前登录用户信息
 */
export function getUserInfo() {
    return userGetUserInfo()
}

/**
 * 更新用户头像
 * @param avatar 头像地址或数据
 */
export function updateUserAvatar(avatar: string) {
    return userUpdateAvatar({avatar})
}

/**
 * 更新用户基本信息
 * @param data 用户信息
 */
export function updateUserInfo(data: UserUpdateRequest) {
    return userUpdateUser(data)
}

/**
 * 修改密码
 * @param data 密码数据
 */
export function changePassword(data: UserChangePasswordRequest) {
    return userChangePassword(data)
}

/**
 * 初始化密码（首次设置密码，无需原密码和验证码）
 * @param data 密码数据
 */
export function initPassword(data: UserInitPasswordRequest) {
    return userInitPassword(data)
}

/**
 * 发送绑定/修改邮箱验证码（需登录）
 * @param email 邮箱地址
 */
export function sendBindEmailCaptcha(email: string) {
    return userSendBindEmailCaptcha({email})
}

/**
 * 绑定/修改邮箱（需登录）
 * @param data 邮箱与验证码
 */
export function bindEmail(data: BindEmailRequest) {
    return userBindEmail(data)
}

/**
 * 检查当前登录用户是否已绑定合法邮箱
 */
export function checkEmailBound() {
    return userIsEmailBound()
}

/**
 * 标记新手指引完成
 */
export function completeGuide() {
    return userCompleteGuide()
}
