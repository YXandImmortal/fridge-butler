import {
    itemBatchTakeOutItem,
    itemCreateItem,
    itemCreateItemCategory,
    itemCreateItemUnit,
    itemCreateUnitType,
    itemDeleteItem,
    itemDeleteItemCategory,
    itemDeleteItemUnit,
    itemDeleteUnitType,
    itemGetExpiringSummary,
    itemGetRecent30DaysAddStatistics,
    itemGetRecent30DaysTakeOutStatistics,
    itemListItemCategories,
    itemListItemUnits,
    itemListUnitTypes,
    itemRecognizeItemImage,
    itemRecommendItemFields,
    itemSearchItems,
    itemTakeOutItem,
    itemUpdateItem,
    itemUpdateItemCategory,
    itemUpdateItemUnit,
    itemUpdateUnitType,
} from '@/api/generated/api/item/item'
import type {
    ItemBatchTakeOutRequest,
    ItemCategoryCreateRequest,
    ItemCategoryUpdateRequest,
    ItemCreateRequest,
    ItemImageRecognitionRequest,
    ItemRecommendationRequest,
    ItemSearchRequest,
    ItemTakeOutRequest,
    ItemUnitCreateRequest,
    ItemUnitUpdateRequest,
    ItemUpdateRequest,
    UnitTypeCreateRequest,
    UnitTypeUpdateRequest,
} from '@/api/generated/models'

/**
 * 物品管理 API 模块
 */

/**
 * 查询物品分类列表（系统默认 + 当前用户创建）
 */
export function listItemCategories() {
    return itemListItemCategories()
}

/**
 * 查询物品单位列表（系统默认 + 当前用户创建）
 */
export function listItemUnits() {
    return itemListItemUnits()
}

/**
 * 查询单位类型列表（系统默认 + 当前用户创建）
 */
export function listUnitTypes() {
    return itemListUnitTypes()
}

/**
 * 智能推荐物品信息（AI 根据物品名称推荐分类、单位、存放位置等）
 * @param itemName 物品名称
 * @param fridgeId 冰箱ID（可选）
 */
export function recommendItem(itemName: string, fridgeId?: number) {
    const request: ItemRecommendationRequest = {itemName}
    if (fridgeId !== undefined) {
        request.fridgeId = fridgeId
    }
    return itemRecommendItemFields(request)
}

/**
 * 图片识别物品（AI 识别图片中的物品，返回需要用户核对的结果）
 * @param data 图片识别请求（base64 图片与 MIME 类型）
 */
export function recognizeItemImage(data: ItemImageRecognitionRequest) {
    return itemRecognizeItemImage(data)
}

/**
 * 搜索物品（支持关键字模糊搜索、分类/单位/冰箱筛选、排序）
 * @param params 搜索参数
 */
export function searchItems(params: ItemSearchRequest = {}) {
    return itemSearchItems(params)
}

/**
 * 创建物品
 * @param data 物品数据
 */
export function createItem(data: ItemCreateRequest) {
    return itemCreateItem(data)
}

/**
 * 更新物品
 * @param data 物品数据（需包含物品ID）
 */
export function updateItem(data: ItemUpdateRequest) {
    return itemUpdateItem(data)
}

/**
 * 删除物品
 * @param id 物品ID
 */
export function deleteItem(id: number) {
    return itemDeleteItem(id)
}

/**
 * 取出物品（减少库存）
 * @param data 取出数据
 */
export function takeOutItem(data: ItemTakeOutRequest) {
    return itemTakeOutItem(data)
}

/**
 * 批量取出物品
 * @param data 批量取出数据
 */
export function batchTakeOutItem(data: ItemBatchTakeOutRequest) {
    return itemBatchTakeOutItem(data)
}

/**
 * 创建单位类型
 * @param data 单位类型数据
 */
export function createUnitType(data: UnitTypeCreateRequest) {
    return itemCreateUnitType(data)
}

/**
 * 更新单位类型
 * @param data 单位类型数据
 */
export function updateUnitType(data: UnitTypeUpdateRequest) {
    return itemUpdateUnitType(data)
}

/**
 * 删除单位类型
 * @param id 单位类型ID
 */
export function deleteUnitType(id: number) {
    return itemDeleteUnitType(id)
}

/**
 * 创建物品单位
 * @param data 物品单位数据
 */
export function createItemUnit(data: ItemUnitCreateRequest) {
    return itemCreateItemUnit(data)
}

/**
 * 更新物品单位
 * @param data 物品单位数据
 */
export function updateItemUnit(data: ItemUnitUpdateRequest) {
    return itemUpdateItemUnit(data)
}

/**
 * 删除物品单位
 * @param id 单位ID
 */
export function deleteItemUnit(id: number) {
    return itemDeleteItemUnit(id)
}

/**
 * 创建物品分类
 * @param data 分类数据
 */
export function createItemCategory(data: ItemCategoryCreateRequest) {
    return itemCreateItemCategory(data)
}

/**
 * 更新物品分类
 * @param data 分类数据
 */
export function updateItemCategory(data: ItemCategoryUpdateRequest) {
    return itemUpdateItemCategory(data)
}

/**
 * 删除物品分类
 * @param id 分类ID
 */
export function deleteItemCategory(id: number) {
    return itemDeleteItemCategory(id)
}

/**
 * 查询近30天取出记录统计
 * @param fridgeId 冰箱ID（可选，不传则统计当前用户所有冰箱）
 */
export function getRecent30DaysTakeOutStats(fridgeId?: number) {
    return itemGetRecent30DaysTakeOutStatistics(fridgeId ? {fridgeId} : undefined)
}

/**
 * 查询近30天入库记录统计
 * @param fridgeId 冰箱ID（可选，不传则统计当前用户所有冰箱）
 */
export function getRecent30DaysAddStats(fridgeId?: number) {
    return itemGetRecent30DaysAddStatistics(fridgeId ? {fridgeId} : undefined)
}

/**
 * 查询临期/过期物品汇总统计
 */
export function getExpiringSummary() {
    return itemGetExpiringSummary()
}
