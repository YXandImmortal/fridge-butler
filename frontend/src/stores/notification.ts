import {defineStore} from 'pinia'
import {ref, computed} from 'vue'
import type {NotificationPollVO, NotificationSummaryVO, NotificationVO} from '@/api/generated/models'
import {
    getUnreadCount,
    getNotificationSummary,
    markAsRead,
    markAllAsRead,
    deleteNotification,
    getNotificationList,
    getLatestImportantNotice,
    getNotificationPoll
} from '@/api/notification'

const POLL_INTERVAL_MS = 30000
const MAX_BACKOFF_MS = 120000
const LIST_PAGE_SIZE = 20

const EMPTY_SUMMARY: NotificationSummaryVO = {
    totalUnread: 0,
    expiredCount: 0,
    expiringCriticalCount: 0,
    expiringWarningCount: 0,
    expiringNoticeCount: 0,
    capacityWarningCount: 0,
    importantNoticeCount: 0,
    bindEmailReminderCount: 0,
    systemNotificationCount: 0
}

const normalizeSummary = (data?: NotificationSummaryVO): NotificationSummaryVO => ({
    totalUnread: data?.totalUnread ?? 0,
    expiredCount: data?.expiredCount ?? 0,
    expiringCriticalCount: data?.expiringCriticalCount ?? 0,
    expiringWarningCount: data?.expiringWarningCount ?? 0,
    expiringNoticeCount: data?.expiringNoticeCount ?? 0,
    capacityWarningCount: data?.capacityWarningCount ?? 0,
    importantNoticeCount: data?.importantNoticeCount ?? 0,
    bindEmailReminderCount: data?.bindEmailReminderCount ?? 0,
    systemNotificationCount: data?.systemNotificationCount ?? 0
})

export const useNotificationStore = defineStore('notification', () => {
    // ========== 状态 ==========
    const unreadCount = ref(0)
    const summary = ref<NotificationSummaryVO>(normalizeSummary())
    const notificationList = ref<NotificationVO[]>([])
    const totalCount = ref(0)
    const currentType = ref('') // 当前筛选类型
    const loading = ref(false)
    const listPage = ref(1)
    const listHasMore = ref(false)
    const listLoadingMore = ref(false)

    // ========== 重要通知弹窗相关状态 ==========
    const latestImportantNotice = ref<NotificationVO | null>(null)
    const dismissedNoticeIds = ref(new Set<number>())

    // ========== 轮询内部状态（非响应式） ==========
    let pollTimer: ReturnType<typeof setTimeout> | null = null
    let pollingActive = false
    let pollInFlight = false
    let pollFailures = 0
    let pollGeneration = 0
    let initPromise: Promise<void> | null = null
    let listRequestToken = 0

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

    const isDocumentVisible = () => {
        if (typeof document === 'undefined') return true
        return document.visibilityState !== 'hidden'
    }

    // ========== 数据刷新方法 ==========

    /**
     * 获取未读消息总数
     */
    const fetchUnreadCount = async () => {
        const generation = pollGeneration
        try {
            const res = await getUnreadCount()
            if (generation === pollGeneration && res.code === 200 && typeof res.data === 'number') {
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
        const generation = pollGeneration
        try {
            const res = await getNotificationSummary()
            if (generation === pollGeneration && res.code === 200 && res.data) {
                summary.value = normalizeSummary(res.data)
            }
        } catch (error: any) {
            console.error('获取消息摘要失败:', error)
        }
    }

    /**
     * 获取消息列表（按需分页，默认重置为第一页，每页 20 条）
     */
    const fetchList = async (type: string = '', resetList: boolean = true) => {
        if (!resetList && (loading.value || listLoadingMore.value || !listHasMore.value)) {
            return
        }
        if (resetList) {
            listPage.value = 1
            listHasMore.value = false
            listLoadingMore.value = false
            currentType.value = type
            loading.value = true
        } else {
            listLoadingMore.value = true
        }
        const requestToken = ++listRequestToken
        const targetPage = resetList ? 1 : listPage.value + 1
        try {
            const res = await getNotificationList({type, page: targetPage, size: LIST_PAGE_SIZE})
            if (requestToken !== listRequestToken) return
            if (res.code !== 200 || !Array.isArray(res.data)) return
            if (resetList) {
                notificationList.value = res.data
            } else {
                const existingIds = new Set(notificationList.value.map((item) => item.id))
                const newItems = res.data.filter((item) => item.id == null || !existingIds.has(item.id))
                notificationList.value = [...notificationList.value, ...newItems]
            }
            listPage.value = targetPage
            listHasMore.value = res.data.length === LIST_PAGE_SIZE
            totalCount.value = notificationList.value.length
        } catch (error: any) {
            if (requestToken === listRequestToken) {
                console.error('获取消息列表失败:', error)
            }
        } finally {
            if (requestToken === listRequestToken) {
                if (resetList) {
                    loading.value = false
                } else {
                    listLoadingMore.value = false
                }
            }
        }
    }

    /**
     * 加载消息列表下一页
     */
    const loadMore = async () => {
        if (!listHasMore.value || loading.value || listLoadingMore.value) return
        await fetchList(currentType.value, false)
    }

    /**
     * 标记单条已读
     */
    const readOne = async (id: number) => {
        try {
            const res = await markAsRead(id)
            if (res.code === 200) {
                const item = notificationList.value.find((n) => n.id === id)
                if (item) {
                    item.status = 'READ'
                    item.readTime = new Date().toISOString()
                }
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
                    totalCount.value = notificationList.value.length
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

    // ========== 轮询状态机 ==========

    const clearPollTimer = () => {
        if (pollTimer !== null) {
            clearTimeout(pollTimer)
            pollTimer = null
        }
    }

    const computePollDelay = () => {
        if (pollFailures <= 0) return POLL_INTERVAL_MS
        return Math.min(POLL_INTERVAL_MS * Math.pow(2, Math.min(pollFailures, 2)), MAX_BACKOFF_MS)
    }

    const applyPollData = (data: NotificationPollVO) => {
        const normalizedSummary = normalizeSummary(data.summary)
        summary.value = normalizedSummary
        unreadCount.value = typeof data.unreadCount === 'number'
            ? data.unreadCount
            : (normalizedSummary.totalUnread ?? 0)
        const notice = data.latestImportantNotice ?? null
        if (notice && notice.id != null) {
            if (!dismissedNoticeIds.value.has(notice.id)) {
                latestImportantNotice.value = notice
            }
        } else {
            latestImportantNotice.value = null
        }
    }

    const pollOnce = async (): Promise<boolean> => {
        const generation = pollGeneration
        try {
            const res = await getNotificationPoll()
            if (generation !== pollGeneration) return false
            if (res.code === 200 && res.data) {
                applyPollData(res.data)
                return true
            }
            return false
        } catch (error: any) {
            if (generation === pollGeneration) {
                console.error('获取消息轮询数据失败:', error)
            }
            return false
        }
    }

    const scheduleNextPoll = (delay: number) => {
        clearPollTimer()
        if (!pollingActive || !isDocumentVisible()) return
        pollTimer = setTimeout(() => {
            pollTimer = null
            void runPollCycle()
        }, delay)
    }

    const runPollCycle = async () => {
        if (!pollingActive || pollInFlight || !isDocumentVisible()) return
        const generation = pollGeneration
        pollInFlight = true
        const success = await pollOnce()
        if (generation !== pollGeneration) {
            return
        }
        pollInFlight = false
        if (!pollingActive || !isDocumentVisible()) {
            return
        }
        if (success) {
            pollFailures = 0
        } else {
            pollFailures += 1
        }
        scheduleNextPoll(computePollDelay())
    }

    const handleVisibilityChange = () => {
        if (!pollingActive) return
        if (!isDocumentVisible()) {
            clearPollTimer()
            return
        }
        pollFailures = 0
        clearPollTimer()
        if (!pollInFlight) {
            void runPollCycle()
        }
    }

    /**
     * 启动轮询（幂等；实际周期由递归 setTimeout 调度）
     */
    const startPolling = () => {
        if (pollingActive) return
        pollingActive = true
        if (typeof document !== 'undefined') {
            document.addEventListener('visibilitychange', handleVisibilityChange)
        }
        if (isDocumentVisible()) {
            scheduleNextPoll(computePollDelay())
        }
    }

    /**
     * 停止轮询
     */
    const stopPolling = () => {
        pollingActive = false
        clearPollTimer()
        if (typeof document !== 'undefined') {
            document.removeEventListener('visibilitychange', handleVisibilityChange)
        }
        pollGeneration += 1
        pollInFlight = false
    }

    /**
     * 重置所有通知状态（退出登录/切换用户/布局卸载时调用）
     */
    const reset = () => {
        stopPolling()
        unreadCount.value = 0
        summary.value = normalizeSummary()
        notificationList.value = []
        totalCount.value = 0
        currentType.value = ''
        loading.value = false
        listPage.value = 1
        listHasMore.value = false
        listLoadingMore.value = false
        latestImportantNotice.value = null
        dismissedNoticeIds.value = new Set()
        pollFailures = 0
        pollInFlight = false
        initPromise = null
        listRequestToken += 1
    }

    /**
     * 获取最新未读重要通知（用于全局弹窗，保留兼容）
     */
    const fetchLatestImportantNotice = async () => {
        const generation = pollGeneration
        try {
            const res = await getLatestImportantNotice()
            if (generation !== pollGeneration) return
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
     * 初始化（防重入：仅首次执行一次聚合轮询，然后启动定时调度）
     */
    const init = async () => {
        if (initPromise) return initPromise
        const generation = pollGeneration
        initPromise = (async () => {
            const success = await pollOnce()
            if (generation !== pollGeneration) return
            pollFailures = success ? 0 : 1
            startPolling()
        })()
        return initPromise
    }

    return {
        // 状态
        unreadCount,
        summary,
        notificationList,
        totalCount,
        currentType,
        loading,
        listPage,
        listHasMore,
        listLoadingMore,
        latestImportantNotice,

        // 计算属性
        hasUnread,
        summaryItems,

        // 方法
        fetchUnreadCount,
        fetchSummary,
        fetchList,
        loadMore,
        readOne,
        readAll,
        removeOne,
        getActionRoute,
        fetchLatestImportantNotice,
        dismissImportantNotice,
        readImportantNotice,
        startPolling,
        stopPolling,
        reset,
        init
    }
})
