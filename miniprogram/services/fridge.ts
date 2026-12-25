import { http } from "./request";

/** 冰箱信息 */
export interface FridgeVO {
  id?: number;
  fridgeName?: string;
  isDefault?: boolean;
  fridgeAddress?: string;
  remark?: string;
  totalCapacity?: number;
  status?: boolean;
  createTime?: string;
  updateTime?: string;
  itemCount?: number;
  fridgeTypeId?: number;
  fridgeTypeName?: string;
}

/** 冰箱创建请求 */
export interface FridgeCreateRequest {
  fridgeName: string;
  fridgeAddress?: string;
  remark?: string;
  fridgeTypeId?: number;
  totalCapacity?: number;
  isDefault?: boolean;
}

/** 冰箱更新请求 */
export interface FridgeUpdateRequest {
  id: number;
  fridgeName: string;
  isDefault: boolean;
  fridgeAddress?: string;
  remark?: string;
  totalCapacity?: number;
  status?: boolean;
  fridgeTypeId?: number;
}

/** 冰箱创建结果 */
export interface FridgeCreateResultVO {
  fridgeId?: number;
  expGained?: number;
  leveledUp?: boolean;
  currentLevel?: number;
  level?: unknown;
  badgesUnlocked?: unknown[];
}

/** 单个冰箱容量利用率 */
export interface FridgeCapacityRateVO {
  fridgeId?: number;
  fridgeName?: string;
  rate?: number;
  itemCount?: number;
  totalCapacity?: number;
}

/** 容量利用率统计 */
export interface CapacityStatsVO {
  avgRate?: number;
  fridgeRates?: FridgeCapacityRateVO[];
}

/**
 * 查询当前用户的冰箱列表。
 */
export function listMyFridges(): Promise<FridgeVO[]> {
  return http.get<FridgeVO[]>("/fridge/list");
}

/** 冰箱搜索请求 */
export interface FridgeSearchRequest {
  keyword?: string;
  sortField?: "createTime" | "name" | "totalCapacity";
  sortOrder?: "asc" | "desc";
  fridgeTypeId?: number;
}

/**
 * 搜索冰箱（优先匹配名称，其次地址，再其次备注）。
 */
export function searchFridges(data: FridgeSearchRequest): Promise<FridgeVO[]> {
  return http.post<FridgeVO[]>("/fridge/search", data);
}

/**
 * 获取当前用户的默认冰箱，未设置时返回 null。
 */
export function getDefaultFridge(): Promise<FridgeVO | null> {
  return http.get<FridgeVO | null>("/fridge/default");
}

/**
 * 获取冰箱详情。
 */
export function getFridgeDetail(id: number): Promise<FridgeVO> {
  return http.get<FridgeVO>(`/fridge/detail/${id}`);
}

/**
 * 获取冰箱容量利用率统计。
 */
export function getCapacityStats(fridgeId?: number): Promise<CapacityStatsVO> {
  return http.get<CapacityStatsVO>(
    "/fridge/capacity-stats",
    fridgeId !== undefined ? { fridgeId } : undefined,
  );
}

/**
 * 创建冰箱。
 */
export function createFridge(data: FridgeCreateRequest): Promise<FridgeCreateResultVO> {
  return http.post<FridgeCreateResultVO>("/fridge/create", data);
}

/**
 * 更新冰箱。
 */
export function updateFridge(id: number, data: FridgeUpdateRequest): Promise<void> {
  return http.patch<void>(`/fridge/update/${id}`, data);
}

/**
 * 删除冰箱（软删除）。
 */
export function deleteFridge(id: number): Promise<void> {
  return http.del<void>(`/fridge/delete/${id}`);
}
