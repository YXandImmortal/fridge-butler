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

/**
 * 查询当前用户的冰箱列表。
 */
export function listMyFridges(): Promise<FridgeVO[]> {
  return http.get<FridgeVO[]>("/fridge/list");
}
