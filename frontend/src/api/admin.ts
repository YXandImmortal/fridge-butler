import request from '@/utils/request'

// ========== 数据看板 ==========
export const getDashboardStats = () => request.get('/admin/dashboard/stats')
export const getDashboardTrend = (days: any) => request.get('/admin/dashboard/trend', { params: { days } })

// ========== 用户管理 ==========
export const getUserList = (params: any) => request.get('/admin/users', { params })
export const updateUserStatus = (id: any, status: any) => request.put(`/admin/users/${id}/status`, null, { params: { status } })
export const resetUserPassword = (id: any) => request.post(`/admin/users/${id}/reset-password`)
export const getUserDetail = (id: any) => request.get(`/admin/users/${id}/detail`)

// ========== 操作日志 ==========
export const getLogList = (params: any) => request.get('/admin/logs', { params })

// ========== 系统配置 ==========
export const getSystemConfig = () => request.get('/admin/system/config')
export const updateSystemConfig = (data: any) => request.put('/admin/system/config', data)

// ========== AI 配置与用量 ==========
export const getAiProviders = () => request.get('/admin/ai/providers')
export const getAiConfig = () => request.get('/admin/ai/config')
export const updateAiConfig = (data: any) => request.put('/admin/ai/config', data)
export const getAiUsage = (days: any) => request.get('/admin/ai/usage', { params: { days } })

// ========== 重要通知广播 ==========
// 已迁移至 @/api/notification.js，此处保留 re-export 以保持兼容
export { broadcastImportantNotice } from '@/api/notification'

// ========== 密钥管理 ==========
export const getActivationKeyList = (params: any) => request.get('/admin/activation-keys', { params })
export const generateActivationKeys = (data: any) => request.post('/admin/activation-keys', data)
export const revokeActivationKey = (id: any) => request.put(`/admin/activation-keys/${id}/revoke`)
export const issueActivationKey = (id: any) => request.put(`/admin/activation-keys/${id}/issue`)
export const destroyActivationKey = (id: any) => request.delete(`/admin/activation-keys/${id}`)
