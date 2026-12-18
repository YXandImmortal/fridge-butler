import {
    notificationDelete,
    notificationLatestImportant,
    notificationList,
    notificationMarkAllAsRead,
    notificationMarkAsRead,
    notificationPoll,
    notificationSummary,
    notificationUnreadCount,
} from '@/api/generated/api/notification/notification'
import {
    adminNoticesBroadcast,
    adminNoticesBroadcastById,
    adminNoticesCloseImportantNotice,
    adminNoticesListImportantNotices,
} from '@/api/generated/api/admin-notices/admin-notices'
import type {
    ImportantNoticeBroadcastRequest,
    NotificationListParams,
} from '@/api/generated/models'
import type {AxiosRequestConfig} from 'axios'

/**
 * 消息提醒模块 API
 */

/**
 * 查询消息列表（支持类型筛选、分页）
 * @param params 查询参数，默认页码 1、每页 20 条
 */
export function getNotificationList(params: Partial<NotificationListParams> = {}, options?: AxiosRequestConfig) {
    const query: NotificationListParams = {
        page: params.page ?? 1,
        size: params.size ?? 20,
    }
    if (params.type !== undefined) query.type = params.type
    if (params.status !== undefined) query.status = params.status
    return notificationList(query, options)
}

/**
 * 获取未读消息总数
 */
export function getUnreadCount() {
    // 轮询接口：失败时保持现状，不打断页面
    return notificationUnreadCount({silentError: true})
}

/**
 * 获取各类型未读统计摘要
 */
export function getNotificationSummary() {
    return notificationSummary({silentError: true})
}

/**
 * 获取消息中心轻量轮询聚合数据（未读总数、摘要与最新重要通知）
 */
export function getNotificationPoll() {
    return notificationPoll({silentError: true})
}

/**
 * 标记单条消息已读
 * @param id 消息ID
 */
export function markAsRead(id: number) {
    return notificationMarkAsRead(id)
}

/**
 * 一键标记全部已读
 */
export function markAllAsRead() {
    return notificationMarkAllAsRead()
}

/**
 * 获取最新未读重要通知
 */
export function getLatestImportantNotice() {
    return notificationLatestImportant({silentError: true})
}

/**
 * 删除单条消息（软删除）
 * @param id 消息ID
 */
export function deleteNotification(id: number) {
    return notificationDelete(id)
}

// ==================== 管理后台：重要通知广播 ====================

/**
 * 新建并立即广播重要通知
 * @param data 通知标题与 Markdown 格式内容
 */
export function broadcastImportantNotice(data: ImportantNoticeBroadcastRequest) {
    return adminNoticesBroadcast(data)
}

/**
 * 分页查询重要通知模板列表
 * @param page 页码
 * @param size 每页数量
 */
export function getImportantNoticeList(page: number = 1, size: number = 10) {
    return adminNoticesListImportantNotices({page, size})
}

/**
 * 按ID广播/重新广播重要通知
 * @param id 模板ID
 */
export function broadcastImportantNoticeById(id: number) {
    return adminNoticesBroadcastById(id)
}

/**
 * 关闭指定模板广播
 * @param id 模板ID
 */
export function closeImportantNotice(id: number) {
    return adminNoticesCloseImportantNotice(id)
}
