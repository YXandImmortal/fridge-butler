import {
    purchaseCancelPlan,
    purchaseCreatePlan,
    purchaseCreateTemplate,
    purchaseDeletePlan,
    purchaseDeleteTemplate,
    purchaseGetPlan,
    purchaseGetTemplate,
    purchaseListPlans,
    purchaseListSceneTemplates,
    purchaseListTemplates,
    purchaseRecommend as purchaseRecommendApi,
    purchaseSavePlanAsTemplate,
    purchaseSendPlanEmail,
    purchaseSettlePlan,
    purchaseUpdatePlan,
    purchaseUpdateTemplate,
    purchaseUseTemplate,
} from '@/api/generated/api/purchase/purchase'
import type {
    PurchaseListPlansParams,
    PurchasePlanCreateRequest,
    PurchasePlanSettleRequest,
    PurchasePlanTemplateCreateRequest,
    PurchasePlanTemplateUpdateRequest,
    PurchasePlanUpdateRequest,
    PurchaseRecommendRequest,
    SavePlanAsTemplateRequest,
    UseTemplateRequest,
} from '@/api/generated/models'

/**
 * 采购助手 API 模块
 */

/**
 * 查询采购方案列表
 * @param params 查询参数
 */
export function listPurchasePlans(params?: PurchaseListPlansParams) {
    return purchaseListPlans(params)
}

/**
 * 查询采购方案详情
 * @param id 方案ID
 */
export function getPurchasePlan(id: number) {
    return purchaseGetPlan(id)
}

/**
 * 修改采购方案
 * @param id 方案ID
 * @param data 更新内容
 */
export function updatePurchasePlan(id: number, data: PurchasePlanUpdateRequest) {
    return purchaseUpdatePlan(id, data)
}

/**
 * 删除采购方案
 * @param id 方案ID
 */
export function deletePurchasePlan(id: number) {
    return purchaseDeletePlan(id)
}

/**
 * 取消采购方案
 * @param id 方案ID
 */
export function cancelPurchasePlan(id: number) {
    return purchaseCancelPlan(id)
}

/**
 * 发送采购方案到当前用户绑定的邮箱
 * @param id 方案ID
 */
export function sendPurchasePlanEmail(id: number) {
    return purchaseSendPlanEmail(id)
}

/**
 * 核对入库结算
 * @param id 方案ID
 * @param data 结算数据
 */
export function settlePurchasePlan(id: number, data: PurchasePlanSettleRequest) {
    return purchaseSettlePlan(id, data)
}

/**
 * 查询当前用户的采购计划模板列表
 */
export function listMyTemplates() {
    return purchaseListTemplates()
}

/**
 * 查询特殊场景模板列表
 */
export function listSceneTemplates() {
    return purchaseListSceneTemplates()
}

/**
 * AI 采购推荐/生成
 * @param data 推荐请求
 */
export function purchaseRecommend(data: PurchaseRecommendRequest) {
    return purchaseRecommendApi(data)
}

/**
 * 使用模板创建采购方案
 * @param id 模板ID
 * @param data 使用模板请求
 */
export function useTemplate(id: number, data: UseTemplateRequest) {
    return purchaseUseTemplate(id, data)
}

/**
 * 查询模板详情
 * @param id 模板ID
 */
export function getTemplateDetail(id: number) {
    return purchaseGetTemplate(id)
}

/**
 * 创建采购方案
 * @param data 创建请求
 */
export function createPurchasePlan(data: PurchasePlanCreateRequest) {
    return purchaseCreatePlan(data)
}

/**
 * 创建采购模板
 * @param data 模板创建请求
 */
export function createPurchaseTemplate(data: PurchasePlanTemplateCreateRequest) {
    return purchaseCreateTemplate(data)
}

/**
 * 更新采购模板
 * @param id 模板ID
 * @param data 模板更新请求
 */
export function updatePurchaseTemplate(id: number, data: PurchasePlanTemplateUpdateRequest) {
    return purchaseUpdateTemplate(id, data)
}

/**
 * 将采购方案保存为模板
 * @param data 保存模板请求
 */
export function savePlanAsTemplate(data: SavePlanAsTemplateRequest) {
    return purchaseSavePlanAsTemplate(data)
}

/**
 * 删除采购计划模板
 * @param id 模板ID
 */
export function deletePurchaseTemplate(id: number) {
    return purchaseDeleteTemplate(id)
}
