import {
    dailyReportControllerGetSetting,
    dailyReportControllerUpdateSetting,
    dailyReportControllerUnsubscribe,
} from '@/api/generated/api/daily-report-controller/daily-report-controller'
import type {
    DailyReportSettingUpdateRequest,
    DailyReportUnsubscribeRequest,
} from '@/api/generated/models'

/**
 * 每日冰箱报告 API 模块
 */

/**
 * 获取每日冰箱报告设置
 */
export function getDailyReportSetting() {
    return dailyReportControllerGetSetting()
}

/**
 * 更新每日冰箱报告设置
 * @param data 设置参数
 */
export function updateDailyReportSetting(data: DailyReportSettingUpdateRequest) {
    return dailyReportControllerUpdateSetting(data)
}

/**
 * 通过邮件内的退订链接关闭每日报告
 * 匿名接口，仅凭签名 token 生效
 * @param data 退订请求
 */
export function unsubscribeDailyReport(data: DailyReportUnsubscribeRequest) {
    return dailyReportControllerUnsubscribe(data)
}
