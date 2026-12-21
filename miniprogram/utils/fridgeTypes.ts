/** 预设冰箱类型 */
export interface FridgeTypeOption {
  id: number;
  name: string;
}

/** 与后端预设一致的 8 种冰箱类型 */
export const FRIDGE_TYPES: FridgeTypeOption[] = [
  { id: 1, name: "单门冰箱" },
  { id: 2, name: "双门冰箱" },
  { id: 3, name: "三门冰箱" },
  { id: 4, name: "对开门冰箱" },
  { id: 5, name: "十字对开门" },
  { id: 6, name: "T型三门" },
  { id: 7, name: "法式多门冰箱" },
  { id: 8, name: "日式多门冰箱" },
];

/**
 * 根据类型 ID 获取类型名称。
 */
export function getFridgeTypeName(typeId?: number): string {
  if (typeId === undefined || typeId === null) {
    return "未设置类型";
  }
  return FRIDGE_TYPES.find((item) => item.id === typeId)?.name || "未设置类型";
}
