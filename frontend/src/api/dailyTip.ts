import {dailyTipGetTodayTip} from '@/api/generated/api/daily-tip/daily-tip'

/**
 * 每日小贴士 API 模块
 */

/**
 * 获取今日小贴士
 */
export function getTodayTip() {
    // 非关键接口：失败时由侧栏自行降级，不打断页面
    return dailyTipGetTodayTip({silentError: true})
}
