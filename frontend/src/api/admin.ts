import {
    adminDashboardGetLogResponseTrend,
    adminDashboardGetStats,
    adminDashboardGetTrend,
} from '@/api/generated/api/admin-dashboard/admin-dashboard'
import {
    adminUsersGetUserDetail,
    adminUsersGetUserList,
    adminUsersResetUserPassword,
    adminUsersUpdateUserStatus,
} from '@/api/generated/api/admin-users/admin-users'
import {adminLogGetLogList} from '@/api/generated/api/admin-log/admin-log'
import {adminHealthGetOverview1} from '@/api/generated/api/admin-health/admin-health'
import {
    adminSystemGetSystemConfig,
    adminSystemUpdateSystemConfig,
} from '@/api/generated/api/admin-system/admin-system'
import {
    adminAiGetConfig,
    adminAiGetUsage,
    adminAiListProviders,
    adminAiUpdateChatConfig,
    adminAiUpdateVisionConfig,
} from '@/api/generated/api/admin-ai/admin-ai'
import {
    adminActivationKeysDestroyKey,
    adminActivationKeysGenerateKeys,
    adminActivationKeysGetKeyList,
    adminActivationKeysIssueKey,
    adminActivationKeysRevokeKey,
} from '@/api/generated/api/admin-activation-keys/admin-activation-keys'
import type {
    ActivationKeyGenerateRequest,
    AdminActivationKeysGetKeyListParams,
    AdminLogGetLogListParams,
    AdminUsersGetUserListParams,
    AiConfigUpdateRequest,
    SystemConfigUpdateRequest,
} from '@/api/generated/models'

// ========== 数据看板 ==========

/**
 * 获取数据看板核心统计
 */
export const getDashboardStats = () => adminDashboardGetStats()

/**
 * 获取用户趋势数据
 * @param days 查询天数
 */
export const getDashboardTrend = (days?: number) =>
    adminDashboardGetTrend(days !== undefined ? {days} : undefined)

/**
 * 获取日志响应时间按天趋势
 * @param days 查询天数，默认 15
 */
export const getLogResponseTrend = (days?: number) =>
    adminDashboardGetLogResponseTrend(days !== undefined ? {days} : undefined)

// ========== 系统健康 ==========

/**
 * 获取系统健康概览
 */
export const getHealthOverview = () => adminHealthGetOverview1()

// ========== 用户管理 ==========

/**
 * 分页查询用户列表
 * @param params 查询条件，默认页码 1、每页 10 条
 */
export const getUserList = (params: Partial<AdminUsersGetUserListParams> = {}) => {
    const query: AdminUsersGetUserListParams = {
        page: params.page ?? 1,
        size: params.size ?? 10,
    }
    if (params.keyword !== undefined) query.keyword = params.keyword
    if (params.status !== undefined) query.status = params.status
    if (params.sortField !== undefined) query.sortField = params.sortField
    if (params.sortOrder !== undefined) query.sortOrder = params.sortOrder
    return adminUsersGetUserList(query)
}

/**
 * 更新用户状态（启用/禁用）
 * @param id 用户ID
 * @param status true=正常（启用），false=禁用
 */
export const updateUserStatus = (id: number, status: boolean) =>
    adminUsersUpdateUserStatus(id, {status})

/**
 * 重置用户密码
 * @param id 用户ID
 */
export const resetUserPassword = (id: number) => adminUsersResetUserPassword(id)

/**
 * 查看用户详情
 * @param id 用户ID
 */
export const getUserDetail = (id: number) => adminUsersGetUserDetail(id)

// ========== 操作日志 ==========

/**
 * 分页查询操作日志
 * @param params 查询条件，默认页码 1、每页 20 条
 */
export const getLogList = (params: Partial<AdminLogGetLogListParams> = {}) => {
    const query: AdminLogGetLogListParams = {
        page: params.page ?? 1,
        size: params.size ?? 20,
    }
    if (params.keyword !== undefined) query.keyword = params.keyword
    if (params.method !== undefined) query.method = params.method
    if (params.statusCode !== undefined) query.statusCode = params.statusCode
    if (params.startDate !== undefined) query.startDate = params.startDate
    if (params.endDate !== undefined) query.endDate = params.endDate
    return adminLogGetLogList(query)
}

// ========== 系统配置 ==========

/**
 * 获取系统配置
 */
export const getSystemConfig = () => adminSystemGetSystemConfig()

/**
 * 更新系统配置
 * @param data 配置更新请求
 */
export const updateSystemConfig = (data: SystemConfigUpdateRequest) =>
    adminSystemUpdateSystemConfig(data)

// ========== AI 配置与用量 ==========

/**
 * 查询支持的 AI 厂商及模型列表
 */
export const getAiProviders = () => adminAiListProviders()

/**
 * 获取对话与视觉识别两个场景的 AI 配置
 */
export const getAiConfig = () => adminAiGetConfig()

/**
 * 更新对话场景 AI 配置
 * @param data 配置更新请求
 */
export const updateAiChatConfig = (data: AiConfigUpdateRequest) => adminAiUpdateChatConfig(data)

/**
 * 更新视觉识别场景 AI 配置
 * @param data 配置更新请求
 */
export const updateAiVisionConfig = (data: AiConfigUpdateRequest) => adminAiUpdateVisionConfig(data)

/**
 * 查询 AI 调用用量统计
 * @param days 统计天数
 */
export const getAiUsage = (days?: number) =>
    adminAiGetUsage(days !== undefined ? {days} : undefined)

// ========== 重要通知广播 ==========
// 已迁移至 @/api/notification，此处保留 re-export 以保持兼容
export {broadcastImportantNotice} from '@/api/notification'

// ========== 密钥管理 ==========

/**
 * 分页查询激活密钥列表
 * @param params 查询条件，默认页码 1、每页 10 条
 */
export const getActivationKeyList = (params: Partial<AdminActivationKeysGetKeyListParams> = {}) => {
    const query: AdminActivationKeysGetKeyListParams = {
        page: params.page ?? 1,
        size: params.size ?? 10,
    }
    if (params.keyword !== undefined) query.keyword = params.keyword
    if (params.status !== undefined) query.status = params.status
    return adminActivationKeysGetKeyList(query)
}

/**
 * 批量生成激活密钥
 * @param data 生成请求
 */
export const generateActivationKeys = (data: ActivationKeyGenerateRequest) =>
    adminActivationKeysGenerateKeys(data)

/**
 * 收回激活密钥
 * @param id 密钥ID
 */
export const revokeActivationKey = (id: number) => adminActivationKeysRevokeKey(id)

/**
 * 发放激活密钥
 * @param id 密钥ID
 */
export const issueActivationKey = (id: number) => adminActivationKeysIssueKey(id)

/**
 * 销毁激活密钥
 * @param id 密钥ID
 */
export const destroyActivationKey = (id: number) => adminActivationKeysDestroyKey(id)
