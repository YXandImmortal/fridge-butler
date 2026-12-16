import {defineStore} from 'pinia'
import {ref, computed} from 'vue'
import type {NotificationSummaryVO, NotificationVO} from '@/api/generated/models'
import {
    getUnreadCount,
    getNotificationSummary,
    markAsRead,
    markAllAsRead,
    deleteNotification,
    getNotificationList,
    getLatestImportantNotice
} from '@/api/notification'

const POLL_INTERVAL = 30000 // 轮询间隔 30 秒

export const useNotificationStore = defineStore('notification', () => {
    // ========== 状态 ==========
    const unreadCount = ref(0)
    const summary = ref<NotificationSummaryVO>({
        totalUnread: 0,
        expiredCount: 0,
        expiringCriticalCount: 0,
        expiringWarningCount: 0,
        expiringNoticeCount: 0,
        capacityWarningCount: 0,
        bindEmailReminderCount: 0,
        systemNotificationCount: 0
    })
    const notificationList = ref<NotificationVO[]>([])
    const totalCount = ref(0)
    const currentType = ref('') // 当前筛选类型
    const loading = ref(false)
    const pollTimer = ref<any>(null)

    // ========== 重要通知弹窗相关状态 ==========
    const latestImportantNotice = ref<NotificationVO | null>(null)
    const dismissedNoticeIds = ref(new Set<number>())

    // ========== 计算属性 ==========
    const hasUnread = computed(() => unreadCount.value > 0)

    const summaryItems = computed(() => [
        {
            key: '',
            label: '全部',
            count: summary.value.totalUnread ?? 0,
            icon: 'icon-notification',
            color: 'var(--primary-color)'
        },
        {
            key: 'EXPIRED',
            label: '已过期',
            count: summary.value.expiredCount ?? 0,
            icon: 'icon-calendar-alert',
            color: 'var(--danger-color)'
        },
        {
            key: 'EXPIRING_CRITICAL',
            label: '1天内过期',
            count: summary.value.expiringCriticalCount ?? 0,
            icon: 'icon-clock',
            color: 'var(--danger-color)'
        },
        {
            key: 'EXPIRING_WARNING',
            label: '3天内过期',
            count: summary.value.expiringWarningCount ?? 0,
            icon: 'icon-clock',
            color: 'var(--warn-color)'
        },
        {
            key: 'EXPIRING_NOTICE',
            label: '7天内过期',
            count: summary.value.expiringNoticeCount ?? 0,
            icon: 'icon-clock',
            color: 'var(--text-tertiary)'
        },
        {
            key: 'CAPACITY_WARNING',
            label: '容量预警',
            count: summary.value.capacityWarningCount ?? 0,
            icon: 'icon-chart',
            color: 'var(--warn-color)'
        },
        {
            key: 'IMPORTANT_NOTICE',
            label: '重要通知',
            count: summary.value.importantNoticeCount ?? 0,
            icon: 'icon-megaphone',
            color: 'var(--danger-color)'
        },
        {
            key: 'BIND_EMAIL_REMINDER',
            label: '绑定邮箱提醒',
            count: summary.value.bindEmailReminderCount ?? 0,
            icon: 'icon-mail',
            color: 'var(--primary-color)'
        },
        {
            key: 'SYSTEM',
            label: '系统通知',
            count: summary.value.systemNotificationCount ?? 0,
            icon: 'icon-info-box',
            color: 'var(--text-tertiary)'
        }
    ])

    // ========== 方法 ==========

    /**
     * 获取未读消息总数
     */
    const fetchUnreadCount = async () => {
        try {
            const res = await getUnreadCount()
            if (res.code === 200 && typeof res.data === 'number') {
                unreadCount.value = res.data
            }
        } catch (error: any) {
            console.error('获取未读消息数失败:', error)
        }
    }

    /**
     * 获取消息摘要统计
     */
    const fetchSummary = async () => {
        try {
            const res = await getNotificationSummary()
            if (res.code === 200 && res.data) {
                summary.value = {
                    totalUnread: res.data.totalUnread || 0,
                    expiredCount: res.data.expiredCount || 0,
                    expiringCriticalCount: res.data.expiringCriticalCount || 0,
                    expiringWarningCount: res.data.expiringWarningCount || 0,
                    expiringNoticeCount: res.data.expiringNoticeCount || 0,
                    capacityWarningCount: res.data.capacityWarningCount || 0,
                    importantNoticeCount: res.data.importantNoticeCount || 0,
                    bindEmailReminderCount: res.data.bindEmailReminderCount || 0,
                    systemNotificationCount: res.data.systemNotificationCount || 0
                }
            }
        } catch (error: any) {
            console.error('获取消息摘要失败:', error)
        }
    }

    /**
     * 获取消息列表（按每页 100 条循环拉取全部）
     */
    const fetchList = async (type: string = '') => {
        loading.value = true
        currentType.value = type
        try {
            const pageSize = 100
            const maxPages = 50
            const allNotifications: NotificationVO[] = []
            for (let page = 1; page <= maxPages; page++) {
                const res = await getNotificationList({type, page, size: pageSize})
                if (res.code !== 200 || !Array.isArray(res.data)) {
                    return
                }
                allNotifications.push(...res.data)
                if (res.data.length < pageSize) {
                    break
                }
            }
            notificationList.value = allNotifications
            totalCount.value = allNotifications.length
        } catch (error: any) {
            console.error('获取消息列表失败:', error)
        } finally {
            loading.value = false
        }
    }

    /**
     * 标记单条已读
     */
    const readOne = async (id: number) => {
        try {
            const res = await markAsRead(id)
            if (res.code === 200) {
                // 本地更新状态
                const item = notificationList.value.find((n) => n.id === id)
                if (item) {
                    item.status = 'READ'
                    item.readTime = new Date().toISOString()
                }
                // 刷新统计
                await fetchUnreadCount()
                await fetchSummary()
                return true
            }
        } catch (error: any) {
            console.error('标记已读失败:', error)
        }
        return false
    }

    /**
     * 一键全部已读
     */
    const readAll = async () => {
        try {
            const res = await markAllAsRead()
            if (res.code === 200) {
                // 本地批量更新
                notificationList.value.forEach((item) => {
                    item.status = 'READ'
                    item.readTime = new Date().toISOString()
                })
                unreadCount.value = 0
                await fetchSummary()
                return true
            }
        } catch (error: any) {
            console.error('一键已读失败:', error)
        }
        return false
    }

    /**
     * 删除单条消息
     */
    const removeOne = async (id: number) => {
        try {
            const res = await deleteNotification(id)
            if (res.code === 200) {
                const idx = notificationList.value.findIndex((n) => n.id === id)
                if (idx !== -1) {
                    const wasUnread = notificationList.value[idx].status === 'UNREAD'
                    notificationList.value.splice(idx, 1)
                    if (wasUnread) {
                        await fetchUnreadCount()
                        await fetchSummary()
                    }
                }
                return true
            }
        } catch (error: any) {
            console.error('删除消息失败:', error)
        }
        return false
    }

    /**
     * 根据 actionType 获取跳转路由
     */
    const getActionRoute = (notification: NotificationVO) => {
        const {actionType, actionPayload} = notification
        if (!actionType || actionType === 'NONE') {
            return null
        }
        switch (actionType) {
            case 'VIEW_ITEM':
                if (actionPayload && actionPayload.itemId && actionPayload.fridgeId) {
                    return `/fridge/items/${String(actionPayload.fridgeId)}?itemId=${String(actionPayload.itemId)}`
                }
                return null
            case 'VIEW_FRIDGE':
                if (actionPayload && actionPayload.fridgeId) {
                    return `/fridge/detail/${String(actionPayload.fridgeId)}`
                }
                return null
            case 'BIND_EMAIL':
                return '/user/center?edit=email'
            case 'VIEW_GUIDE':
                return '/user/index'
            default:
                return null
        }
    }

    /**
     * 启动轮询
     */
    const startPolling = () => {
        stopPolling()
        fetchUnreadCount()
        fetchLatestImportantNotice()
        pollTimer.value = setInterval(() => {
            fetchUnreadCount()
            fetchLatestImportantNotice()
        }, POLL_INTERVAL)
    }

    /**
     * 停止轮询
     */
    const stopPolling = () => {
        if (pollTimer.value) {
            clearInterval(pollTimer.value)
            pollTimer.value = null
        }
    }

    /**
     * 获取最新未读重要通知（用于全局弹窗）
     */
    const fetchLatestImportantNotice = async () => {
        try {
            const res = await getLatestImportantNotice()
            if (res.code === 200 && res.data) {
                const notice = res.data
                if (notice.id != null && !dismissedNoticeIds.value.has(notice.id)) {
                    latestImportantNotice.value = notice
                }
            }
        } catch (error: any) {
            console.error('获取重要通知失败:', error)
        }
    }

    /**
     * 关闭重要通知弹窗（仅标记为已关闭，不调用API）
     */
    const dismissImportantNotice = (id?: number) => {
        if (id != null) {
            dismissedNoticeIds.value.add(id)
        }
        latestImportantNotice.value = null
    }

    /**
     * 标记重要通知已读并关闭弹窗
     */
    const readImportantNotice = async (id?: number) => {
        if (id != null) {
            dismissedNoticeIds.value.add(id)
            await readOne(id)
        }
        latestImportantNotice.value = null
    }

    /**
     * 初始化（获取摘要+启动轮询）
     */
    const init = async () => {
        await fetchSummary()
        await fetchUnreadCount()
        await fetchLatestImportantNotice()
        startPolling()
    }

    return {
        unreadCount,
        summary,
        notificationList,
        totalCount,
        currentType,
        loading,
        hasUnread,
        summaryItems,
        latestImportantNotice,
        fetchUnreadCount,
        fetchSummary,
        fetchList,
        readOne,
        readAll,
        removeOne,
        getActionRoute,
        fetchLatestImportantNotice,
        dismissImportantNotice,
        readImportantNotice,
        startPolling,
        stopPolling,
        init
    }
})
