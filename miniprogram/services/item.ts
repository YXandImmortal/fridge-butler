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
