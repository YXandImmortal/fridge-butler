import {dailyTipGetTipByDate, dailyTipGetTodayTip} from '@/api/generated/api/daily-tip/daily-tip'

/**
 * 每日小贴士 API 模块
 */

/**
 * 获取今日小贴士
 */
export function getTodayTip() {
    return dailyTipGetTodayTip()
}

/**
 * 获取指定日期的小贴士
 * @param date 日期，格式 yyyy-MM-dd
 */
export function getTipByDate(date: string) {
    return dailyTipGetTipByDate({date})
}
