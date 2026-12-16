import {dailyTipGetTodayTip} from '@/api/generated/api/daily-tip/daily-tip'

/**
 * 每日小贴士 API 模块
 */

/**
 * 获取今日小贴士
 */
export function getTodayTip() {
    return dailyTipGetTodayTip()
}
