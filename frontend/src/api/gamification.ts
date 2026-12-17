import {
    gamificationEnterDataCenter,
    gamificationGetBadges,
    gamificationGetExpLog,
    gamificationGetFreshnessScore,
    gamificationGetHeatmap,
    gamificationGetMonthlyReport,
    gamificationGetOverview,
    gamificationGetSettings,
    gamificationUpdateSettings,
    gamificationViewMonthlyReport,
} from '@/api/generated/api/gamification/gamification'
import type {
    AchievementSettingsUpdateRequest,
    GamificationGetExpLogParams,
} from '@/api/generated/models'

/**
 * 成就与游戏化系统 API 模块
 */

/**
 * 进入数据中心，触发 EXP 与徽章结算
 */
export function enterDataCenter() {
    return gamificationEnterDataCenter()
}

/**
 * 获取成就总览
 * 包含等级、EXP、冰鲜连续天数、保鲜评分、热力图缩略、设置等聚合数据
 */
export function getGamificationOverview() {
    // 顶栏成就信息：失败时隐藏，不打断页面
    return gamificationGetOverview({silentError: true})
}

/**
 * 获取 EXP 日志
 * @param params 查询参数
 */
export function getExpLog(params: Partial<GamificationGetExpLogParams> = {}) {
    const query: GamificationGetExpLogParams = {
        page: params.page ?? 1,
        size: params.size ?? 20,
    }
    return gamificationGetExpLog(query)
}

/**
 * 获取徽章墙
 * 包含已获得与未获得徽章列表
 */
export function getBadges() {
    return gamificationGetBadges()
}

/**
 * 获取实时保鲜评分
 */
export function getFreshnessScore() {
    return gamificationGetFreshnessScore()
}

/**
 * 获取保鲜评分热力图
 * @param days 统计天数，支持 90/180/365
 */
export function getHeatmap(days: number = 90) {
    return gamificationGetHeatmap({days})
}

/**
 * 获取月度报告
 * @param yearMonth 年月，格式 yyyy-MM
 */
export function getMonthlyReport(yearMonth: string) {
    return gamificationGetMonthlyReport({yearMonth})
}

/**
 * 查看月度报告后结算奖励
 * 仅首次查看发放 EXP，后端幂等
 * @param yearMonth 年月，格式 yyyy-MM
 */
export function viewMonthlyReport(yearMonth: string) {
    return gamificationViewMonthlyReport({yearMonth})
}

/**
 * 获取成就设置
 */
export function getAchievementSettings() {
    return gamificationGetSettings()
}

/**
 * 更新成就设置
 * @param data 设置参数
 */
export function updateAchievementSettings(data: AchievementSettingsUpdateRequest) {
    return gamificationUpdateSettings(data)
}
