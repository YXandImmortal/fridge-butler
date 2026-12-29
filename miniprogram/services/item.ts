import { http } from "./request";

/** 临期与过期物品统计摘要 */
export interface ExpiringSummaryVO {
  expiringCount?: number;
  expiredCount?: number;
  totalExpiring?: number;
}

/** 物品信息 */
export interface ItemVO {
  id?: number;
  fridgeId?: number;
  itemName?: string;
  itemUnitId?: number;
  unitName?: string;
  unitTypeId?: number;
  unitTypeName?: string;
  storedDate?: string;
  productionDate?: string;
  shelfLifeDays?: number;
  categoryId?: number;
  categoryName?: string;
  itemNum?: number;
  remark?: string;
  storageLocation?: string;
  createTime?: string;
  updateTime?: string;
}

/** 物品搜索请求 */
export interface ItemSearchRequest {
  keyword?: string;
  categoryId?: number;
  unitId?: number;
  unitTypeId?: number;
  fridgeId?: number;
  sortField?: "itemNum" | "storedDate" | "freshness";
  sortOrder?: "asc" | "desc";
}

/** 物品创建请求 */
export interface ItemCreateRequest {
  fridgeId: number;
  itemName: string;
  itemUnitId?: number;
  storedDate?: string;
  productionDate?: string;
  shelfLifeDays?: number;
  categoryId?: number;
  itemNum: number;
  remark?: string;
  storageLocation?: string;
}

/** 物品更新请求 */
export interface ItemUpdateRequest {
  id: number;
  itemName: string;
  itemUnitId?: number;
  storedDate?: string;
  productionDate?: string;
  shelfLifeDays?: number;
  categoryId?: number;
  itemNum: number;
  remark?: string;
  storageLocation?: string;
}

/** 物品创建结果 */
export interface ItemCreateResultVO {
  itemId?: number;
  expGained?: number;
  leveledUp?: boolean;
  currentLevel?: number;
  badgesUnlocked?: Array<{ name?: string }>;
}

/** 物品取出请求 */
export interface ItemTakeOutRequest {
  id: number;
  takeOutNum: number;
}

/** 物品取出结果 */
export interface ItemTakeOutResultVO {
  expGained?: number;
  leveledUp?: boolean;
  currentLevel?: number;
}

/** 物品分类 */
export interface ItemCategoryVO {
  id?: number;
  categoryName?: string;
  isSystemDefault?: boolean;
}

/** 物品单位 */
export interface ItemUnitVO {
  id?: number;
  unitName?: string;
  unitTypeId?: number;
  unitTypeName?: string;
  isSystemDefault?: boolean;
}

/**
 * 查询当前用户的临期/过期物品统计。
 */
export function getExpiringSummary(): Promise<ExpiringSummaryVO> {
  return http.get<ExpiringSummaryVO>("/item/expiring/summary");
}

/**
 * 搜索物品（支持按冰箱、关键字、分类筛选）。
 */
export function searchItems(data: ItemSearchRequest): Promise<ItemVO[]> {
  return http.post<ItemVO[]>("/item/search", data);
}

/**
 * 新增物品。
 */
export function createItem(data: ItemCreateRequest): Promise<ItemCreateResultVO> {
  return http.post<ItemCreateResultVO>("/item/create", data);
}

/**
 * 更新物品。
 */
export function updateItem(data: ItemUpdateRequest): Promise<ItemCreateResultVO> {
  return http.post<ItemCreateResultVO>("/item/update", data);
}

/**
 * 删除物品（软删除）。
 */
export function deleteItem(id: number): Promise<void> {
  return http.del<void>(`/item/delete/${id}`);
}

/**
 * 取出物品。
 */
export function takeOutItem(id: number, takeOutNum: number): Promise<ItemTakeOutResultVO> {
  return http.post<ItemTakeOutResultVO>("/item/take-out", { id, takeOutNum } satisfies ItemTakeOutRequest);
}

/** 物品 AI 推荐请求 */
export interface ItemRecommendationRequest {
  itemName: string;
  fridgeId?: number;
}

/** 物品 AI 推荐结果 */
export interface ItemRecommendationVO {
  valid?: boolean;
  itemName?: string;
  categoryId?: number;
  categoryName?: string;
  unitId?: number;
  unitName?: string;
  unitTypeName?: string;
  storageLocation?: string;
  storedDate?: string;
  message?: string;
}

/** 批量取出请求（单次最多 50 条） */
export interface ItemBatchTakeOutRequest {
  items: ItemTakeOutRequest[];
}

/**
 * AI 推荐物品字段（分类、单位、存储位置、存放日期）。
 */
export function recommendItemFields(data: ItemRecommendationRequest): Promise<ItemRecommendationVO> {
  return http.post<ItemRecommendationVO>("/item/recommend", data);
}

/**
 * 批量取出物品。
 */
export function batchTakeOutItems(data: ItemBatchTakeOutRequest): Promise<ItemTakeOutResultVO> {
  return http.post<ItemTakeOutResultVO>("/item/batch/take-out", data);
}

/** 每日统计（近 30 天取出 / 添加次数） */
export interface DailyStatisticsVO {
  date?: string;
  count?: number;
}

/**
 * 查询近 30 天每日取出次数（含今天，按日期升序）。
 * @param fridgeId 冰箱 ID，不传则统计当前用户所有冰箱
 */
export function getRecent30DaysTakeOutStats(fridgeId?: number): Promise<DailyStatisticsVO[]> {
  return http.get<DailyStatisticsVO[]>(
    "/item/take-out/statistics/recent-30-days",
    fridgeId !== undefined ? { fridgeId } : undefined,
  );
}

/**
 * 查询近 30 天每日添加物品次数（含今天，按日期升序）。
 * @param fridgeId 冰箱 ID，不传则统计当前用户所有冰箱
 */
export function getRecent30DaysAddStats(fridgeId?: number): Promise<DailyStatisticsVO[]> {
  return http.get<DailyStatisticsVO[]>(
    "/item/add/statistics/recent-30-days",
    fridgeId !== undefined ? { fridgeId } : undefined,
  );
}

/**
 * 查询物品分类列表。
 */
export function listItemCategories(): Promise<ItemCategoryVO[]> {
  return http.get<ItemCategoryVO[]>("/item/category/list");
}

/**
 * 查询物品单位列表。
 */
export function listItemUnits(): Promise<ItemUnitVO[]> {
  return http.get<ItemUnitVO[]>("/item/unit/list");
}

/** 单位类型 */
export interface UnitTypeVO {
  id?: number;
  unitTypeName?: string;
  isSystemDefault?: boolean;
}

/** 物品分类创建请求 */
export interface ItemCategoryCreateRequest {
  categoryName: string;
}

/** 物品分类修改请求 */
export interface ItemCategoryUpdateRequest {
  id: number;
  categoryName: string;
}

/** 单位类型创建请求 */
export interface UnitTypeCreateRequest {
  typeName: string;
}

/** 单位类型修改请求 */
export interface UnitTypeUpdateRequest {
  id: number;
  typeName: string;
}

/** 单位创建请求 */
export interface ItemUnitCreateRequest {
  unitName: string;
  unitTypeId: number;
}

/** 单位修改请求 */
export interface ItemUnitUpdateRequest {
  id: number;
  unitName: string;
  unitTypeId: number;
}

/**
 * 创建物品分类，返回分类 ID。
 */
export function createItemCategory(data: ItemCategoryCreateRequest): Promise<number> {
  return http.post<number>("/item/category/create", data);
}

/**
 * 修改物品分类名称。
 */
export function updateItemCategory(data: ItemCategoryUpdateRequest): Promise<void> {
  return http.post<void>("/item/category/update", data);
}

/**
 * 删除物品分类。
 */
export function deleteItemCategory(id: number): Promise<void> {
  return http.del<void>(`/item/category/delete/${id}`);
}

/**
 * 查询单位类型列表。
 */
export function listUnitTypes(): Promise<UnitTypeVO[]> {
  return http.get<UnitTypeVO[]>("/item/unit-type/list");
}

/**
 * 创建单位类型，返回类型 ID。
 */
export function createUnitType(data: UnitTypeCreateRequest): Promise<number> {
  return http.post<number>("/item/unit-type/create", data);
}

/**
 * 修改单位类型名称。
 */
export function updateUnitType(data: UnitTypeUpdateRequest): Promise<void> {
  return http.post<void>("/item/unit-type/update", data);
}

/**
 * 删除单位类型。
 */
export function deleteUnitType(id: number): Promise<void> {
  return http.del<void>(`/item/unit-type/delete/${id}`);
}

/**
 * 创建单位，返回单位 ID。
 */
export function createItemUnit(data: ItemUnitCreateRequest): Promise<number> {
  return http.post<number>("/item/unit/create", data);
}

/**
 * 修改单位。
 */
export function updateItemUnit(data: ItemUnitUpdateRequest): Promise<void> {
  return http.post<void>("/item/unit/update", data);
}

/**
 * 删除单位。
 */
export function deleteItemUnit(id: number): Promise<void> {
  return http.del<void>(`/item/unit/delete/${id}`);
}

/** 图片识别请求 */
export interface ItemImageRecognitionRequest {
  imageBase64: string;
  imageMimeType?: string;
  fridgeId?: number;
}

/** 识别出的单个物品（待核对） */
export interface ItemImageRecognitionItemVO {
  itemName?: string;
  categoryId?: number;
  categoryName?: string;
  unitId?: number;
  unitName?: string;
  unitTypeName?: string;
  itemNum?: number;
  productionDate?: string;
  shelfLifeDays?: number;
  storedDate?: string;
  storageLocation?: string;
  remark?: string;
}

/** 图片识别结果 */
export interface ItemImageRecognitionVO {
  valid?: boolean;
  message?: string;
  items?: ItemImageRecognitionItemVO[];
}

/** 图片识别超时时间（毫秒）：视觉模型比普通请求慢 */
const IMAGE_RECOGNITION_TIMEOUT_MS = 60000;

/**
 * AI 识别图片中的物品，只返回待核对的结果，不会入库。
 */
export function recognizeItemImage(data: ItemImageRecognitionRequest): Promise<ItemImageRecognitionVO> {
  return http.post<ItemImageRecognitionVO>("/item/recognize-image", data, {
    timeout: IMAGE_RECOGNITION_TIMEOUT_MS,
  });
}
