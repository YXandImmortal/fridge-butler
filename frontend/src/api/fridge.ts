import {
    fridgeCreateFridge,
    fridgeDeleteFridge,
    fridgeGetCapacityStats,
    fridgeGetDefaultFridge,
    fridgeGetFridgeDetail,
    fridgeListMyFridges,
    fridgeSearchFridges,
    fridgeUpdateFridge,
} from '@/api/generated/api/fridge/fridge'
import type {
    FridgeCreateRequest,
    FridgeSearchRequest,
    FridgeUpdateRequest,
} from '@/api/generated/models'

/**
 * 冰箱管理 API 模块
 */

/**
 * 查询当前用户拥有的冰箱列表
 */
export function listMyFridges() {
    return fridgeListMyFridges()
}

/**
 * 搜索冰箱（优先匹配名称，其次地址，再其次备注）
 */
export function searchFridges(params: FridgeSearchRequest = {}) {
    return fridgeSearchFridges(params)
}

/**
 * 获取冰箱详情
 * @param id 冰箱ID
 */
export function getFridgeDetail(id: number) {
    return fridgeGetFridgeDetail(id)
}

/**
 * 创建冰箱
 * @param data 创建参数
 */
export function createFridge(data: FridgeCreateRequest) {
    return fridgeCreateFridge(data)
}

/**
 * 更新冰箱信息
 * @param data 更新参数，需包含冰箱ID
 */
export function updateFridge(data: FridgeUpdateRequest) {
    return fridgeUpdateFridge(data.id, data)
}

/**
 * 获取当前用户的默认冰箱
 */
export function getDefaultFridge() {
    return fridgeGetDefaultFridge()
}

/**
 * 删除冰箱（软删除）
 * @param id 冰箱ID
 */
export function deleteFridge(id: number) {
    return fridgeDeleteFridge(id)
}

/**
 * 获取冰箱容量利用率统计
 * 包含总体平均利用率及各冰箱利用率明细
 * @param fridgeId 指定冰箱ID，不传则返回当前用户所有冰箱
 */
export function getCapacityStats(fridgeId: number | null = null) {
    return fridgeGetCapacityStats(fridgeId ? {fridgeId} : undefined)
}
