import { http } from "./request";

/** 采购方案物品 */
export interface PurchasePlanItemVO {
  id?: number;
  planId?: number;
  itemName?: string;
  categoryId?: number;
  categoryName?: string;
  plannedNum?: number;
  itemUnitId?: number;
  itemUnitName?: string;
  unitTypeId?: number;
  unitTypeName?: string;
  actualNum?: number;
  productionDate?: string;
  shelfLifeDays?: number;
  storageLocation?: string;
  /** 状态：1=待采购, 2=已入库, 3=跳过, 4=已采购不入库 */
  status?: number;
  statusDesc?: string;
  storeInFridge?: boolean;
  remark?: string;
}

/** 采购方案 */
export interface PurchasePlanVO {
  id?: number;
  fridgeId?: number;
  fridgeName?: string;
  planName?: string;
  /** 来源：DAILY_RECOMMEND / SPECIAL_GENERATE / MANUAL_CREATE / TEMPLATE */
  source?: string;
  sourceDesc?: string;
  /** 状态：1=待采购, 2=已完成, 3=已取消 */
  planStatus?: number;
  sceneDesc?: string;
  totalItems?: number;
  completedItems?: number;
  storedCount?: number;
  notStoredCount?: number;
  skippedCount?: number;
  createTime?: string;
  updateTime?: string;
  items?: PurchasePlanItemVO[];
  expGained?: number;
  badgeExpTotal?: number;
  dailyExpToday?: number;
  dailyExpLimit?: number;
  leveledUp?: boolean;
  currentLevel?: number;
  level?: unknown;
  badgesUnlocked?: unknown[];
}

/** 采购方案物品创建请求 */
export interface PurchasePlanItemCreateRequest {
  itemName: string;
  categoryId?: number;
  plannedNum: number;
  itemUnitId: number;
  storeInFridge?: boolean;
}

/** 采购方案创建请求 */
export interface PurchasePlanCreateRequest {
  fridgeId: number;
  planName: string;
  sceneDesc?: string;
  items: PurchasePlanItemCreateRequest[];
}

/** 采购方案修改请求（冰箱不可改） */
export interface PurchasePlanUpdateRequest {
  planName: string;
  sceneDesc?: string;
  items: PurchasePlanItemCreateRequest[];
}

/** AI 采购推荐请求 */
export interface PurchaseRecommendRequest {
  fridgeId: number;
  /** 推荐模式：daily=日常推荐, special=特殊场景 */
  mode: "daily" | "special";
  sceneDesc?: string;
  sceneTemplate?: string;
  estimatedPeople?: number;
}

/** AI 推荐物品 */
export interface PurchaseRecommendItemVO {
  itemName?: string;
  plannedNum?: number;
  unitId?: number;
  unitName?: string;
  unitTypeId?: number;
  unitTypeName?: string;
  categoryId?: number;
  categoryName?: string;
  reason?: string;
  essential?: boolean;
  storeInFridge?: boolean;
}

/** AI 推荐结果 */
export interface PurchaseRecommendVO {
  sufficientData?: boolean;
  insufficientReason?: string;
  tips?: string[];
  items?: PurchaseRecommendItemVO[];
}

/** 特殊场景模板 */
export interface SceneTemplateVO {
  code?: string;
  name?: string;
}

/**
 * 查询采购方案列表。
 * @param planStatus 状态筛选：1=待采购, 2=已完成, 3=已取消；不传返回全部
 */
export function listPurchasePlans(planStatus?: number): Promise<PurchasePlanVO[]> {
  return http.get<PurchasePlanVO[]>(
    "/purchase/plan",
    planStatus !== undefined ? { planStatus } : undefined,
  );
}

/**
 * 查询采购方案详情。
 */
export function getPurchasePlan(id: number): Promise<PurchasePlanVO> {
  return http.get<PurchasePlanVO>(`/purchase/plan/${id}`);
}

/**
 * 创建采购方案（手动创建）。
 */
export function createPurchasePlan(data: PurchasePlanCreateRequest): Promise<PurchasePlanVO> {
  return http.post<PurchasePlanVO>("/purchase/plan", data);
}

/**
 * 修改采购方案（仅待采购状态）。
 */
export function updatePurchasePlan(id: number, data: PurchasePlanUpdateRequest): Promise<PurchasePlanVO> {
  return http.put<PurchasePlanVO>(`/purchase/plan/${id}`, data);
}

/**
 * 删除采购方案（仅待采购或已取消状态）。
 */
export function deletePurchasePlan(id: number): Promise<void> {
  return http.del<void>(`/purchase/plan/${id}`);
}

/**
 * 取消采购方案（仅待采购状态）。
 */
export function cancelPurchasePlan(id: number): Promise<void> {
  return http.post<void>(`/purchase/plan/${id}/cancel`);
}

/**
 * 把待采购方案发送到当前用户绑定的邮箱。
 */
export function sendPurchasePlanEmail(id: number): Promise<void> {
  return http.post<void>(`/purchase/plan/${id}/send-email`);
}

/**
 * AI 采购推荐 / 特殊场景生成。
 */
export function recommendPurchase(data: PurchaseRecommendRequest): Promise<PurchaseRecommendVO> {
  return http.post<PurchaseRecommendVO>("/purchase/recommend", data);
}

/**
 * 查询特殊场景模板列表。
 */
export function listSceneTemplates(): Promise<SceneTemplateVO[]> {
  return http.get<SceneTemplateVO[]>("/purchase/scene-templates");
}

/** 核对入库物品请求 */
export interface PurchasePlanSettleItemRequest {
  planItemId?: number;
  itemName?: string;
  categoryId?: number;
  itemUnitId?: number;
  /** 是否跳过（本次没有采购） */
  skip: boolean;
  actualNum?: number;
  productionDate?: string;
  shelfLifeDays?: number;
  storageLocation?: string;
  remark?: string;
  /** 覆盖方案的入库标记：true=强制入库，false=强制不入库 */
  forceStoreInFridge?: boolean;
}

/** 核对入库请求（原有物品必须全部覆盖） */
export interface PurchasePlanSettleRequest {
  items: PurchasePlanSettleItemRequest[];
}

/** 核对入库结果 */
export interface PurchasePlanSettleResultVO {
  planId?: number;
  settledCount?: number;
  notStoredCount?: number;
  skippedCount?: number;
  expGained?: number;
  badgeExpTotal?: number;
  dailyExpToday?: number;
  dailyExpLimit?: number;
  leveledUp?: boolean;
  currentLevel?: number;
  level?: unknown;
  badgesUnlocked?: unknown[];
}

/**
 * 采购方案核对入库结算（仅待采购状态）。
 */
export function settlePurchasePlan(
  id: number,
  data: PurchasePlanSettleRequest,
): Promise<PurchasePlanSettleResultVO> {
  return http.post<PurchasePlanSettleResultVO>(`/purchase/plan/${id}/settle`, data);
}

/** 采购模板物品 */
export interface PurchasePlanTemplateItemVO {
  id?: number;
  templateId?: number;
  itemName?: string;
  categoryId?: number;
  categoryName?: string;
  plannedNum?: number;
  itemUnitId?: number;
  itemUnitName?: string;
  unitTypeId?: number;
  unitTypeName?: string;
  sortOrder?: number;
  storeInFridge?: boolean;
}

/** 采购模板 */
export interface PurchasePlanTemplateVO {
  id?: number;
  templateName?: string;
  sceneDesc?: string;
  itemCount?: number;
  createTime?: string;
  updateTime?: string;
  items?: PurchasePlanTemplateItemVO[];
}

/** 采购模板创建请求 */
export interface PurchasePlanTemplateCreateRequest {
  templateName: string;
  sceneDesc?: string;
  items: PurchasePlanItemCreateRequest[];
}

/** 采购模板修改请求 */
export interface PurchasePlanTemplateUpdateRequest {
  templateName: string;
  sceneDesc?: string;
  items: PurchasePlanItemCreateRequest[];
}

/** 方案另存为模板请求 */
export interface SavePlanAsTemplateRequest {
  planId: number;
  templateName: string;
}

/**
 * 查询当前用户的采购模板列表（按创建时间倒序）。
 */
export function listPurchaseTemplates(): Promise<PurchasePlanTemplateVO[]> {
  return http.get<PurchasePlanTemplateVO[]>("/purchase/template");
}

/**
 * 查询采购模板详情。
 */
export function getPurchaseTemplate(id: number): Promise<PurchasePlanTemplateVO> {
  return http.get<PurchasePlanTemplateVO>(`/purchase/template/${id}`);
}

/**
 * 创建采购模板（从空白）。
 */
export function createPurchaseTemplate(
  data: PurchasePlanTemplateCreateRequest,
): Promise<PurchasePlanTemplateVO> {
  return http.post<PurchasePlanTemplateVO>("/purchase/template", data);
}

/**
 * 修改采购模板。
 */
export function updatePurchaseTemplate(
  id: number,
  data: PurchasePlanTemplateUpdateRequest,
): Promise<PurchasePlanTemplateVO> {
  return http.put<PurchasePlanTemplateVO>(`/purchase/template/${id}`, data);
}

/**
 * 删除采购模板。
 */
export function deletePurchaseTemplate(id: number): Promise<void> {
  return http.del<void>(`/purchase/template/${id}`);
}

/**
 * 把采购方案另存为模板。
 */
export function savePlanAsTemplate(
  data: SavePlanAsTemplateRequest,
): Promise<PurchasePlanTemplateVO> {
  return http.post<PurchasePlanTemplateVO>("/purchase/template/from-plan", data);
}
