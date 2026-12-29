import {
  createMockBadges,
  createMockExpLogs,
  createInitialFridgeRecords,
  createInitialItemRecords,
  createInitialNotificationRecords,
  createInitialPurchasePlanRecords,
  createInitialPurchaseTemplateRecords,
  createMockExpiringSummary,
  createMockItemCategories,
  createMockItemUnits,
  createMockHeatmap,
  createMockLoginVO,
  createMockMonthlyReports,
  createMockUnitTypes,
  createMockSceneTemplates,
  createMockUserInfo,
  createMockAdminLoginVO,
  createMockAdminDashboardStats,
  createMockAdminTrend,
  createMockAdminHealthOverview,
  createInitialImportantNotices,
  MOCK_ADMIN_ACCOUNT,
  MOCK_USER_ACCOUNT,
} from "./data";
import type { MockAiMessage, MockAiSession, MockFridgeRecord } from "./data";
import type { ImportantNoticeVO } from "../services/admin";
import { MOCK_CAPTCHA_CODE, MOCK_CAPTCHA_ID } from "../services/admin";
import type { ItemCategoryVO, ItemUnitVO, ItemVO, UnitTypeVO } from "../services/item";
import type { NotificationVO } from "../services/notification";
import type { AchievementSettingsVO, MonthlyReportVO } from "../services/gamification";
import type {
  PurchasePlanItemVO,
  PurchasePlanTemplateItemVO,
  PurchasePlanTemplateVO,
  PurchasePlanVO,
  PurchaseRecommendItemVO,
} from "../services/purchase";
import { getFridgeTypeName } from "../utils/fridgeTypes";

/** Mock 请求参数 */
export interface MockRequestOptions {
  url: string;
  method: string;
  data?: unknown;
}

/** Mock 响应（模拟 wx.request 返回） */
export interface MockResponse {
  statusCode: number;
  data: unknown;
}

let fridgeRecords: MockFridgeRecord[] = createInitialFridgeRecords();
let itemRecords: ItemVO[] = createInitialItemRecords();
let notificationRecords: NotificationVO[] = createInitialNotificationRecords();
let purchasePlanRecords: PurchasePlanVO[] = createInitialPurchasePlanRecords();
let purchaseTemplateRecords: PurchasePlanTemplateVO[] = createInitialPurchaseTemplateRecords();
let categoryRecords: ItemCategoryVO[] = createMockItemCategories();
let unitTypeRecords: UnitTypeVO[] = createMockUnitTypes();
let unitRecords: ItemUnitVO[] = createMockItemUnits();
let achievementSettings: AchievementSettingsVO = {
  panelHidden: false,
  autoStreakProtect: true,
  streakProtectNotify: true,
};
let monthlyReportRecords: MonthlyReportVO[] = createMockMonthlyReports();
/** 数据中心当日是否已结算过经验 */
let dataCenterEnteredDate = "";
let aiSessionRecords: MockAiSession[] = [];
let aiMessageRecords: Record<string, MockAiMessage[]> = {};
resetAiRecords();
let mockUserInfo = createMockUserInfo();
let importantNoticeRecords: ImportantNoticeVO[] = createInitialImportantNotices();

/**
 * 重置 Mock 冰箱、物品、消息、用户与采购方案数据为初始状态。
 */
export function resetMockData(): void {
  fridgeRecords = createInitialFridgeRecords();
  itemRecords = createInitialItemRecords();
  notificationRecords = createInitialNotificationRecords();
  purchasePlanRecords = createInitialPurchasePlanRecords();
  purchaseTemplateRecords = createInitialPurchaseTemplateRecords();
  categoryRecords = createMockItemCategories();
  unitTypeRecords = createMockUnitTypes();
  unitRecords = createMockItemUnits();
  achievementSettings = {
    panelHidden: false,
    autoStreakProtect: true,
    streakProtectNotify: true,
  };
  monthlyReportRecords = createMockMonthlyReports();
  dataCenterEnteredDate = "";
  resetAiRecords();
  mockUserInfo = createMockUserInfo();
  importantNoticeRecords = createInitialImportantNotices();
}

function ok(data: unknown): MockResponse {
  return {
    statusCode: 200,
    data: { code: 200, message: "操作成功", data },
  };
}

function fail(statusCode: number, code: number, message: string): MockResponse {
  return {
    statusCode,
    data: { code, message, data: null },
  };
}

function normalizePath(url: string): string {
  let path = url;
  if (/^https?:\/\//.test(path)) {
    const apiIndex = path.indexOf("/api/");
    path = apiIndex >= 0 ? path.slice(apiIndex + 4) : path;
  }
  if (!path.startsWith("/")) {
    path = "/" + path;
  }
  return path;
}

function cloneFridge(record: MockFridgeRecord) {
  return { ...record.fridge };
}

function asRecord(value: unknown): Record<string, unknown> {
  return value && typeof value === "object" ? value as Record<string, unknown> : {};
}

function asOptionalString(value: unknown): string | undefined {
  if (typeof value !== "string") {
    return undefined;
  }
  const trimmed = value.trim();
  return trimmed || undefined;
}

function asOptionalNumber(value: unknown): number | undefined {
  return typeof value === "number" && Number.isFinite(value) ? value : undefined;
}

function asOptionalBoolean(value: unknown): boolean | undefined {
  return typeof value === "boolean" ? value : undefined;
}

function nowText(): string {
  const now = new Date();
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())} ${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}`;
}

function findRecordIndex(id: number): number {
  return fridgeRecords.findIndex((item) => item.fridge.id === id);
}

function handleFridgeRequest(method: string, path: string, data: unknown): MockResponse | null {
  if (method === "GET" && path === "/fridge/list") {
    return ok(fridgeRecords.map(cloneFridge));
  }

  if (method === "GET" && path.startsWith("/fridge/detail/")) {
    const id = Number(path.split("/").pop());
    const record = fridgeRecords.find((item) => item.fridge.id === id);
    if (!record) {
      return fail(404, 404, "资源不存在");
    }
    return ok(cloneFridge(record));
  }

  if (method === "GET" && path === "/fridge/capacity-stats") {
    const totalRate = fridgeRecords.reduce((sum, item) => sum + item.rate, 0);
    const avgRate = fridgeRecords.length > 0 ? Math.round(totalRate / fridgeRecords.length) : 0;
    return ok({
      avgRate,
      fridgeRates: fridgeRecords.map((item) => ({
        fridgeId: item.fridge.id,
        fridgeName: item.fridge.fridgeName,
        rate: item.rate,
        itemCount: item.fridge.itemCount,
        totalCapacity: item.fridge.totalCapacity,
      })),
    });
  }

  if (method === "POST" && path === "/fridge/search") {
    const payload = asRecord(data);
    const keyword = (asOptionalString(payload.keyword) || "").toLowerCase();
    const fridgeTypeId = asOptionalNumber(payload.fridgeTypeId);
    const sortField = payload.sortField === "name" || payload.sortField === "totalCapacity"
      ? payload.sortField
      : "createTime";
    const sortOrder = payload.sortOrder === "asc" ? "asc" : "desc";

    const list = fridgeRecords
      .filter((record) => {
        if (fridgeTypeId !== undefined && record.fridge.fridgeTypeId !== fridgeTypeId) {
          return false;
        }
        if (!keyword) {
          return true;
        }
        const fridge = record.fridge;
        const searchable = `${fridge.fridgeName || ""} ${fridge.fridgeAddress || ""} ${fridge.remark || ""}`.toLowerCase();
        return searchable.includes(keyword);
      })
      .map(cloneFridge);

    list.sort((left, right) => {
      let diff = 0;
      if (sortField === "name") {
        diff = (left.fridgeName || "").localeCompare(right.fridgeName || "");
      } else if (sortField === "totalCapacity") {
        diff = (left.totalCapacity ?? 0) - (right.totalCapacity ?? 0);
      } else {
        diff = (left.createTime || "").localeCompare(right.createTime || "");
      }
      return sortOrder === "asc" ? diff : -diff;
    });
    return ok(list);
  }

  if (method === "GET" && path === "/fridge/default") {
    const record = fridgeRecords.find((item) => item.fridge.isDefault === true);
    return ok(record ? cloneFridge(record) : null);
  }

  if (method === "POST" && path === "/fridge/create") {
    const payload = asRecord(data);
    const fridgeName = typeof payload.fridgeName === "string" ? payload.fridgeName.trim() : "";
    if (!fridgeName) {
      return fail(400, 400, "冰箱名称不能为空");
    }
    if (fridgeName.length > 30) {
      return fail(400, 400, "冰箱名称长度不能超过30");
    }
    if (fridgeRecords.some((item) => item.fridge.fridgeName === fridgeName)) {
      return fail(400, 400, "冰箱已经存在");
    }
    const isDefault = payload.isDefault === true;
    if (isDefault) {
      fridgeRecords.forEach((item) => {
        item.fridge.isDefault = false;
      });
    }
    const maxId = fridgeRecords.reduce((max, item) => Math.max(max, item.fridge.id ?? 0), 100);
    const fridgeTypeId = asOptionalNumber(payload.fridgeTypeId);
    const now = nowText();
    fridgeRecords.unshift({
      fridge: {
        id: maxId + 1,
        fridgeName,
        isDefault,
        fridgeAddress: asOptionalString(payload.fridgeAddress),
        remark: asOptionalString(payload.remark),
        totalCapacity: asOptionalNumber(payload.totalCapacity),
        status: true,
        createTime: now,
        updateTime: now,
        itemCount: 0,
        fridgeTypeId,
        fridgeTypeName: getFridgeTypeName(fridgeTypeId),
      },
      rate: 0,
    });
    return ok({
      fridgeId: maxId + 1,
      expGained: 0,
      leveledUp: false,
      currentLevel: 1,
      level: { currentLevel: 1 },
      badgesUnlocked: [],
    });
  }

  if (method === "PATCH" && path.startsWith("/fridge/update/")) {
    const id = Number(path.split("/").pop());
    const index = findRecordIndex(id);
    if (index < 0) {
      return fail(404, 404, "资源不存在");
    }
    const payload = asRecord(data);
    const fridgeName = typeof payload.fridgeName === "string" ? payload.fridgeName.trim() : "";
    if (!fridgeName) {
      return fail(400, 400, "冰箱名称不能为空");
    }
    if (fridgeName.length > 30) {
      return fail(400, 400, "冰箱名称长度不能超过30");
    }
    if (fridgeRecords.some((item) => item.fridge.id !== id && item.fridge.fridgeName === fridgeName)) {
      return fail(400, 400, "冰箱名称已存在");
    }
    const isDefault = payload.isDefault === true;
    if (isDefault) {
      fridgeRecords.forEach((item) => {
        item.fridge.isDefault = false;
      });
    }
    const record = fridgeRecords[index];
    const fridgeTypeId = asOptionalNumber(payload.fridgeTypeId);
    record.fridge = {
      ...record.fridge,
      fridgeName,
      isDefault,
      fridgeAddress: asOptionalString(payload.fridgeAddress),
      remark: asOptionalString(payload.remark),
      totalCapacity: asOptionalNumber(payload.totalCapacity),
      status: asOptionalBoolean(payload.status) ?? record.fridge.status,
      fridgeTypeId,
      fridgeTypeName: getFridgeTypeName(fridgeTypeId),
      updateTime: nowText(),
    };
    return ok(null);
  }

  if (method === "DELETE" && path.startsWith("/fridge/delete/")) {
    const id = Number(path.split("/").pop());
    const index = findRecordIndex(id);
    if (index < 0) {
      return fail(404, 404, "资源不存在");
    }
    fridgeRecords.splice(index, 1);
    itemRecords = itemRecords.filter((item) => item.fridgeId !== id);
    return ok(null);
  }

  return null;
}

function cloneItem(item: ItemVO): ItemVO {
  return { ...item };
}

function findItemIndex(id: number): number {
  return itemRecords.findIndex((item) => item.id === id);
}

function parsePositiveNumber(value: unknown): number | undefined {
  return typeof value === "number" && Number.isFinite(value) && value > 0 ? value : undefined;
}

function syncFridgeItemStats(fridgeId: number, deltaCount: number): void {
  const record = fridgeRecords.find((item) => item.fridge.id === fridgeId);
  if (!record) {
    return;
  }
  record.fridge.itemCount = itemRecords.filter((item) => item.fridgeId === fridgeId).length;
  if (deltaCount !== 0) {
    record.rate = Math.max(0, Math.min(100, record.rate + deltaCount * 5));
  }
}

function itemResult() {
  return {
    expGained: 5,
    dailyExpToday: 0,
    dailyExpLimit: 150,
    leveledUp: false,
    currentLevel: 1,
    badgesUnlocked: [],
  };
}

function nextMockRecordId(records: Array<{ id?: number }>): number {
  return records.reduce((max, record) => Math.max(max, record.id ?? 0), 0) + 1;
}

function readMockName(value: unknown, label: string, maxLength: number): { name: string; error?: string } {
  const name = typeof value === "string" ? value.trim() : "";
  if (!name) {
    return { name: "", error: `${label}不能为空` };
  }
  if (name.length > maxLength) {
    return { name: "", error: `${label}长度不能超过${maxLength}` };
  }
  return { name };
}

/** Mock 物品 AI 推荐：按名称关键词匹配分类、单位与存放位置 */
function recommendMockItemFields(itemName: string): Record<string, unknown> {
  const invalidWords = ["手机", "电脑", "电视", "汽车", "房子", "书包"];
  if (invalidWords.some((word) => itemName.includes(word))) {
    return { valid: false, itemName, message: "这看起来不是能放进冰箱的物品" };
  }

  const rules: Array<{ match: string[]; categoryName: string; unitName: string; storageLocation: string }> = [
    { match: ["奶", "酸奶", "奶酪"], categoryName: "乳制品", unitName: "盒", storageLocation: "冷藏室上层" },
    { match: ["蛋", "肉", "鸡", "牛", "猪", "鱼", "虾"], categoryName: "肉蛋", unitName: "斤", storageLocation: "冷藏室下层" },
    { match: ["菜", "西红柿", "黄瓜", "西兰花", "白菜", "生菜"], categoryName: "蔬菜", unitName: "个", storageLocation: "果蔬抽屉" },
    { match: ["果", "苹果", "香蕉", "葡萄", "橙"], categoryName: "水果", unitName: "个", storageLocation: "果蔬抽屉" },
    { match: ["可乐", "果汁", "茶", "啤", "饮料"], categoryName: "饮料", unitName: "瓶", storageLocation: "冷藏室门架" },
    { match: ["面包", "饭", "面", "饺", "馒头"], categoryName: "主食熟食", unitName: "袋", storageLocation: "冷藏室中层" },
    { match: ["酱", "盐", "糖", "醋", "油"], categoryName: "调味品", unitName: "瓶", storageLocation: "冷藏室门架" },
  ];

  const rule = rules.find((entry) => entry.match.some((word) => itemName.includes(word)));
  const category = rule ? categoryRecords.find((item) => item.categoryName === rule.categoryName) : undefined;
  const unit = rule ? unitRecords.find((item) => item.unitName === rule.unitName) : undefined;

  return {
    valid: true,
    itemName,
    categoryId: category?.id,
    categoryName: category?.categoryName,
    unitId: unit?.id,
    unitName: unit?.unitName,
    unitTypeName: unit?.unitTypeName,
    storageLocation: rule?.storageLocation,
    storedDate: nowText().slice(0, 10),
    message: rule ? "已按名称推荐分类、单位与存放位置" : "未匹配到合适的分类，请手动选择",
  };
}

/** Mock 图片识别：返回固定的识别结果，方便没有模型密钥时走查 */
function recognizeMockImageItems(): Record<string, unknown> {
  const presets = [
    { itemName: "牛奶", categoryName: "乳制品", unitName: "盒", itemNum: 2, productionDate: nowText().slice(0, 10), shelfLifeDays: 180, storageLocation: "冷藏室上层" },
    { itemName: "鸡蛋", categoryName: "肉蛋", unitName: "个", itemNum: 10, productionDate: null, shelfLifeDays: null, storageLocation: "冷藏室中层" },
    { itemName: "番茄", categoryName: "蔬菜", unitName: "个", itemNum: 4, productionDate: null, shelfLifeDays: null, storageLocation: "果蔬抽屉" },
  ];

  return {
    valid: true,
    message: null,
    items: presets.map((preset) => {
      const category = categoryRecords.find((item) => item.categoryName === preset.categoryName);
      const unit = unitRecords.find((item) => item.unitName === preset.unitName);
      return {
        itemName: preset.itemName,
        categoryId: category?.id,
        categoryName: category?.categoryName,
        unitId: unit?.id,
        unitName: unit?.unitName,
        unitTypeName: unit?.unitTypeName,
        itemNum: preset.itemNum,
        productionDate: preset.productionDate,
        shelfLifeDays: preset.shelfLifeDays,
        storedDate: nowText().slice(0, 10),
        storageLocation: preset.storageLocation,
        remark: null,
      };
    }),
  };
}

function handleItemRequest(method: string, path: string, data: unknown): MockResponse | null {
  if (method === "GET" && path === "/item/category/list") {
    return ok(categoryRecords.map((item) => ({ ...item })));
  }

  if (method === "GET" && path === "/item/unit/list") {
    return ok(unitRecords.map((item) => ({ ...item })));
  }

  if (method === "GET" && path === "/item/unit-type/list") {
    return ok(unitTypeRecords.map((item) => ({ ...item })));
  }

  if (method === "POST" && path === "/item/search") {
    const payload = asRecord(data);
    const fridgeId = asOptionalNumber(payload.fridgeId);
    const keyword = (asOptionalString(payload.keyword) || "").toLowerCase();
    const categoryId = asOptionalNumber(payload.categoryId);
    const sortField = typeof payload.sortField === "string" ? payload.sortField : "storedDate";
    const sortOrder = payload.sortOrder === "asc" ? "asc" : "desc";
    const list = itemRecords.filter((item) => {
      if (fridgeId !== undefined && item.fridgeId !== fridgeId) {
        return false;
      }
      if (categoryId !== undefined && item.categoryId !== categoryId) {
        return false;
      }
      if (keyword && !(item.itemName || "").toLowerCase().includes(keyword)) {
        return false;
      }
      return true;
    }).sort((left, right) => {
      let diff = sortField === "itemNum"
        ? (left.itemNum ?? 0) - (right.itemNum ?? 0)
        : (left.storedDate || "").localeCompare(right.storedDate || "");
      if (diff === 0) {
        diff = (left.id ?? 0) - (right.id ?? 0);
      }
      return sortOrder === "asc" ? diff : -diff;
    });
    return ok(list.map(cloneItem));
  }

  if (method === "POST" && path === "/item/create") {
    const payload = asRecord(data);
    const fridgeId = asOptionalNumber(payload.fridgeId);
    if (fridgeId === undefined || !fridgeRecords.some((item) => item.fridge.id === fridgeId)) {
      return fail(404, 404, "冰箱不存在");
    }
    const itemName = typeof payload.itemName === "string" ? payload.itemName.trim() : "";
    if (!itemName) {
      return fail(400, 400, "物品名称不能为空");
    }
    if (itemName.length > 50) {
      return fail(400, 400, "物品名称长度不能超过50");
    }
    const itemNum = parsePositiveNumber(payload.itemNum);
    if (itemNum === undefined) {
      return fail(400, 400, "数量必须大于0");
    }
    const categoryId = asOptionalNumber(payload.categoryId);
    const itemUnitId = asOptionalNumber(payload.itemUnitId);
    const categories = categoryRecords;
    const units = unitRecords;
    const category = categories.find((item) => item.id === categoryId);
    const unit = units.find((item) => item.id === itemUnitId);
    if (categoryId !== undefined && !category) {
      return fail(400, 400, "分类不存在");
    }
    if (itemUnitId !== undefined && !unit) {
      return fail(400, 400, "单位不存在");
    }
    const maxId = itemRecords.reduce((max, item) => Math.max(max, item.id ?? 0), 1000);
    const now = nowText();
    const newItem: ItemVO = {
      id: maxId + 1,
      fridgeId,
      itemName,
      categoryId,
      categoryName: category?.categoryName,
      itemUnitId,
      unitName: unit?.unitName,
      unitTypeId: unit?.unitTypeId,
      unitTypeName: unit?.unitTypeName,
      itemNum,
      storageLocation: asOptionalString(payload.storageLocation),
      storedDate: asOptionalString(payload.storedDate) || now.slice(0, 10),
      productionDate: asOptionalString(payload.productionDate),
      shelfLifeDays: asOptionalNumber(payload.shelfLifeDays),
      remark: asOptionalString(payload.remark),
      createTime: now,
      updateTime: now,
    };
    itemRecords.unshift(newItem);
    syncFridgeItemStats(fridgeId, 1);
    return ok({ itemId: newItem.id, ...itemResult() });
  }

  if (method === "POST" && path === "/item/update") {
    const payload = asRecord(data);
    const id = asOptionalNumber(payload.id);
    const index = id !== undefined ? findItemIndex(id) : -1;
    if (index < 0) {
      return fail(404, 404, "物品不存在");
    }
    const itemName = typeof payload.itemName === "string" ? payload.itemName.trim() : "";
    if (!itemName) {
      return fail(400, 400, "物品名称不能为空");
    }
    if (itemName.length > 50) {
      return fail(400, 400, "物品名称长度不能超过50");
    }
    const itemNum = parsePositiveNumber(payload.itemNum);
    if (itemNum === undefined) {
      return fail(400, 400, "数量必须大于0");
    }
    const categoryId = asOptionalNumber(payload.categoryId);
    const itemUnitId = asOptionalNumber(payload.itemUnitId);
    const categories = categoryRecords;
    const units = unitRecords;
    const category = categories.find((item) => item.id === categoryId);
    const unit = units.find((item) => item.id === itemUnitId);
    if (categoryId !== undefined && !category) {
      return fail(400, 400, "分类不存在");
    }
    if (itemUnitId !== undefined && !unit) {
      return fail(400, 400, "单位不存在");
    }
    const previous = itemRecords[index];
    itemRecords[index] = {
      ...previous,
      itemName,
      itemNum,
      categoryId,
      categoryName: category?.categoryName,
      itemUnitId,
      unitName: unit?.unitName,
      unitTypeId: unit?.unitTypeId,
      unitTypeName: unit?.unitTypeName,
      storageLocation: asOptionalString(payload.storageLocation),
      storedDate: asOptionalString(payload.storedDate),
      productionDate: asOptionalString(payload.productionDate),
      shelfLifeDays: asOptionalNumber(payload.shelfLifeDays),
      remark: asOptionalString(payload.remark),
      updateTime: nowText(),
    };
    return ok(itemResult());
  }

  if (method === "DELETE" && path.startsWith("/item/delete/")) {
    const id = Number(path.split("/").pop());
    const index = findItemIndex(id);
    if (index < 0) {
      return fail(404, 404, "物品不存在");
    }
    const fridgeId = itemRecords[index].fridgeId;
    itemRecords.splice(index, 1);
    if (fridgeId !== undefined) {
      syncFridgeItemStats(fridgeId, -1);
    }
    return ok(null);
  }

  if (method === "POST" && path === "/item/take-out") {
    const payload = asRecord(data);
    const id = asOptionalNumber(payload.id);
    const index = id !== undefined ? findItemIndex(id) : -1;
    if (index < 0) {
      return fail(404, 404, "物品不存在");
    }
    const takeOutNum = parsePositiveNumber(payload.takeOutNum);
    if (takeOutNum === undefined) {
      return fail(400, 400, "取出数量必须大于0");
    }
    const item = itemRecords[index];
    const current = item.itemNum ?? 0;
    if (takeOutNum > current) {
      return fail(400, 400, "取出数量不能超过现有数量");
    }
    const remaining = Math.round((current - takeOutNum) * 100) / 100;
    if (remaining <= 0) {
      itemRecords.splice(index, 1);
      if (item.fridgeId !== undefined) {
        syncFridgeItemStats(item.fridgeId, -1);
      }
    } else {
      itemRecords[index] = { ...item, itemNum: remaining, updateTime: nowText() };
    }
    return ok(itemResult());
  }

  if (method === "POST" && path === "/item/recommend") {
    const payload = asRecord(data);
    const itemName = typeof payload.itemName === "string" ? payload.itemName.trim() : "";
    if (!itemName) {
      return fail(400, 400, "物品名称不能为空");
    }
    if (itemName.length > 50) {
      return fail(400, 400, "物品名称长度不能超过50");
    }
    return ok(recommendMockItemFields(itemName));
  }

  if (method === "POST" && path === "/item/recognize-image") {
    const payload = asRecord(data);
    if (!asOptionalString(payload.imageBase64)) {
      return fail(400, 400, "图片数据不能为空");
    }
    return ok(recognizeMockImageItems());
  }

  if (method === "POST" && path === "/item/batch/take-out") {
    const payload = asRecord(data);
    const rawItems = payload.items;
    if (!Array.isArray(rawItems) || rawItems.length === 0) {
      return fail(400, 400, "取出列表不能为空");
    }
    if (rawItems.length > 50) {
      return fail(400, 400, "单次最多批量取出50条");
    }

    const requests: Array<{ id: number; takeOutNum: number }> = [];
    for (const rawItem of rawItems) {
      const entry = asRecord(rawItem);
      const id = asOptionalNumber(entry.id);
      if (id === undefined || findItemIndex(id) < 0) {
        return fail(404, 404, "物品不存在");
      }
      const takeOutNum = parsePositiveNumber(entry.takeOutNum);
      if (takeOutNum === undefined) {
        return fail(400, 400, "取出数量必须大于0");
      }
      if (takeOutNum > (itemRecords[findItemIndex(id)].itemNum ?? 0)) {
        return fail(400, 400, "取出数量不能超过现有数量");
      }
      requests.push({ id, takeOutNum });
    }

    for (const request of requests) {
      const index = findItemIndex(request.id);
      if (index < 0) {
        continue;
      }
      const item = itemRecords[index];
      const remaining = Math.round(((item.itemNum ?? 0) - request.takeOutNum) * 100) / 100;
      if (remaining <= 0) {
        itemRecords.splice(index, 1);
        if (item.fridgeId !== undefined) {
          syncFridgeItemStats(item.fridgeId, -1);
        }
      } else {
        itemRecords[index] = { ...item, itemNum: remaining, updateTime: nowText() };
      }
    }
    return ok(itemResult());
  }

  if (method === "GET" && (path === "/item/add/statistics/recent-30-days" || path === "/item/take-out/statistics/recent-30-days")) {
    const payload = asRecord(data);
    const fridgeId = asOptionalNumber(payload.fridgeId);
    const isAdd = path.indexOf("/item/add/") === 0;
    const list: Array<{ date: string; count: number }> = [];
    const now = new Date();
    for (let offset = 29; offset >= 0; offset--) {
      const date = new Date(now.getFullYear(), now.getMonth(), now.getDate() - offset);
      const dateText = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
      let count = 0;
      if (isAdd) {
        count = itemRecords.filter((item) => (
          (fridgeId === undefined || item.fridgeId === fridgeId) && item.storedDate === dateText
        )).length;
      } else {
        const seed = date.getFullYear() * 10000 + (date.getMonth() + 1) * 100 + date.getDate();
        count = seed % 5 === 0 ? 0 : (seed % 3) + 1;
      }
      list.push({ date: dateText, count });
    }
    return ok(list);
  }

  if (method === "POST" && path === "/item/category/create") {
    const nameResult = readMockName(asRecord(data).categoryName, "分类名称", 30);
    if (nameResult.error) {
      return fail(400, 400, nameResult.error);
    }
    const id = nextMockRecordId(categoryRecords);
    categoryRecords.push({ id, categoryName: nameResult.name, isSystemDefault: false });
    return ok(id);
  }

  if (method === "POST" && path === "/item/category/update") {
    const payload = asRecord(data);
    const id = asOptionalNumber(payload.id);
    const index = categoryRecords.findIndex((item) => item.id === id);
    if (index < 0) {
      return fail(404, 404, "分类不存在");
    }
    if (categoryRecords[index].isSystemDefault === true) {
      return fail(400, 400, "系统默认分类不可修改");
    }
    const nameResult = readMockName(payload.categoryName, "分类名称", 30);
    if (nameResult.error) {
      return fail(400, 400, nameResult.error);
    }
    categoryRecords[index] = { ...categoryRecords[index], categoryName: nameResult.name };
    return ok(null);
  }

  if (method === "DELETE" && path.startsWith("/item/category/delete/")) {
    const id = Number(path.split("/").pop());
    const index = categoryRecords.findIndex((item) => item.id === id);
    if (index < 0) {
      return fail(404, 404, "分类不存在");
    }
    if (categoryRecords[index].isSystemDefault === true) {
      return fail(400, 400, "系统默认分类不可删除");
    }
    categoryRecords.splice(index, 1);
    return ok(null);
  }

  if (method === "POST" && path === "/item/unit-type/create") {
    const nameResult = readMockName(asRecord(data).typeName, "单位类型名称", 20);
    if (nameResult.error) {
      return fail(400, 400, nameResult.error);
    }
    const id = nextMockRecordId(unitTypeRecords);
    unitTypeRecords.push({ id, unitTypeName: nameResult.name, isSystemDefault: false });
    return ok(id);
  }

  if (method === "POST" && path === "/item/unit-type/update") {
    const payload = asRecord(data);
    const id = asOptionalNumber(payload.id);
    const index = unitTypeRecords.findIndex((item) => item.id === id);
    if (index < 0) {
      return fail(404, 404, "单位类型不存在");
    }
    if (unitTypeRecords[index].isSystemDefault === true) {
      return fail(400, 400, "系统默认单位类型不可修改");
    }
    const nameResult = readMockName(payload.typeName, "单位类型名称", 20);
    if (nameResult.error) {
      return fail(400, 400, nameResult.error);
    }
    unitTypeRecords[index] = { ...unitTypeRecords[index], unitTypeName: nameResult.name };
    for (let position = 0; position < unitRecords.length; position++) {
      if (unitRecords[position].unitTypeId === id) {
        unitRecords[position] = { ...unitRecords[position], unitTypeName: nameResult.name };
      }
    }
    return ok(null);
  }

  if (method === "DELETE" && path.startsWith("/item/unit-type/delete/")) {
    const id = Number(path.split("/").pop());
    const index = unitTypeRecords.findIndex((item) => item.id === id);
    if (index < 0) {
      return fail(404, 404, "单位类型不存在");
    }
    if (unitTypeRecords[index].isSystemDefault === true) {
      return fail(400, 400, "系统默认单位类型不可删除");
    }
    unitTypeRecords.splice(index, 1);
    unitRecords = unitRecords.filter((item) => item.unitTypeId !== id);
    return ok(null);
  }

  if (method === "POST" && path === "/item/unit/create") {
    const payload = asRecord(data);
    const nameResult = readMockName(payload.unitName, "单位名称", 20);
    if (nameResult.error) {
      return fail(400, 400, nameResult.error);
    }
    const unitTypeId = asOptionalNumber(payload.unitTypeId);
    const unitType = unitTypeRecords.find((item) => item.id === unitTypeId);
    if (!unitType) {
      return fail(400, 400, "单位类型ID不能为空");
    }
    const id = nextMockRecordId(unitRecords);
    unitRecords.push({
      id,
      unitName: nameResult.name,
      unitTypeId,
      unitTypeName: unitType.unitTypeName,
      isSystemDefault: false,
    });
    return ok(id);
  }

  if (method === "POST" && path === "/item/unit/update") {
    const payload = asRecord(data);
    const id = asOptionalNumber(payload.id);
    const index = unitRecords.findIndex((item) => item.id === id);
    if (index < 0) {
      return fail(404, 404, "单位不存在");
    }
    if (unitRecords[index].isSystemDefault === true) {
      return fail(400, 400, "系统默认单位不可修改");
    }
    const nameResult = readMockName(payload.unitName, "单位名称", 20);
    if (nameResult.error) {
      return fail(400, 400, nameResult.error);
    }
    const unitTypeId = asOptionalNumber(payload.unitTypeId) ?? unitRecords[index].unitTypeId;
    const unitType = unitTypeRecords.find((item) => item.id === unitTypeId);
    if (!unitType) {
      return fail(400, 400, "单位类型不存在");
    }
    unitRecords[index] = {
      ...unitRecords[index],
      unitName: nameResult.name,
      unitTypeId,
      unitTypeName: unitType.unitTypeName,
    };
    return ok(null);
  }

  if (method === "DELETE" && path.startsWith("/item/unit/delete/")) {
    const id = Number(path.split("/").pop());
    const index = unitRecords.findIndex((item) => item.id === id);
    if (index < 0) {
      return fail(404, 404, "单位不存在");
    }
    if (unitRecords[index].isSystemDefault === true) {
      return fail(400, 400, "系统默认单位不可删除");
    }
    unitRecords.splice(index, 1);
    return ok(null);
  }

  return null;
}

function countUnreadByType(type: string): number {
  return notificationRecords.filter((item) => item.status === "UNREAD" && item.type === type).length;
}

function buildNotificationSummary() {
  return {
    totalUnread: notificationRecords.filter((item) => item.status === "UNREAD").length,
    expiredCount: countUnreadByType("EXPIRED"),
    expiringCriticalCount: countUnreadByType("EXPIRING_CRITICAL"),
    expiringWarningCount: countUnreadByType("EXPIRING_WARNING"),
    expiringNoticeCount: countUnreadByType("EXPIRING_NOTICE"),
    capacityWarningCount: countUnreadByType("CAPACITY_WARNING"),
    importantNoticeCount: countUnreadByType("IMPORTANT_NOTICE"),
    bindEmailReminderCount: countUnreadByType("BIND_EMAIL_REMINDER"),
    systemNotificationCount: countUnreadByType("SYSTEM"),
  };
}

function cloneNotification(item: NotificationVO): NotificationVO {
  return {
    ...item,
    actionPayload: item.actionPayload ? { ...item.actionPayload } : undefined,
  };
}

function sortedNotificationRecords(): NotificationVO[] {
  return [...notificationRecords].sort((left, right) => {
    const timeCompare = (right.createTime || "").localeCompare(left.createTime || "");
    return timeCompare !== 0 ? timeCompare : (right.id ?? 0) - (left.id ?? 0);
  });
}

function handleNotificationRequest(method: string, path: string, data: unknown): MockResponse | null {
  if (method === "GET" && path === "/notification/list") {
    const payload = asRecord(data);
    const type = asOptionalString(payload.type);
    const status = asOptionalNumber(payload.status);
    const page = Math.max(1, Math.floor(asOptionalNumber(payload.page) ?? 1));
    const size = Math.min(100, Math.max(1, Math.floor(asOptionalNumber(payload.size) ?? 20)));
    const filtered = sortedNotificationRecords().filter((item) => {
      if (type && item.type !== type) {
        return false;
      }
      if (status === 0 && item.status !== "UNREAD") {
        return false;
      }
      if (status === 1 && item.status !== "READ") {
        return false;
      }
      return true;
    });
    const start = (page - 1) * size;
    return ok(filtered.slice(start, start + size).map(cloneNotification));
  }

  if (method === "GET" && path === "/notification/unread-count") {
    return ok(notificationRecords.filter((item) => item.status === "UNREAD").length);
  }

  if (method === "GET" && path === "/notification/summary") {
    return ok(buildNotificationSummary());
  }

  if (method === "GET" && path === "/notification/poll") {
    const summary = buildNotificationSummary();
    const latestImportant = sortedNotificationRecords().find(
      (item) => item.status === "UNREAD" && item.type === "IMPORTANT_NOTICE",
    );
    return ok({
      unreadCount: summary.totalUnread,
      summary,
      latestImportantNotice: latestImportant ? cloneNotification(latestImportant) : null,
    });
  }

  if (method === "GET" && path === "/notification/latest-important") {
    const latest = sortedNotificationRecords().find(
      (item) => item.status === "UNREAD" && item.type === "IMPORTANT_NOTICE",
    );
    return ok(latest ? cloneNotification(latest) : null);
  }

  if (method === "PATCH" && path === "/notification/read-all") {
    const now = nowText();
    notificationRecords = notificationRecords.map((item) => (
      item.status === "UNREAD" ? { ...item, status: "READ", readTime: now } : item
    ));
    return ok(null);
  }

  if (method === "PATCH" && path.startsWith("/notification/read/")) {
    const id = Number(path.split("/").pop());
    const index = notificationRecords.findIndex((item) => item.id === id);
    if (index < 0) {
      return fail(404, 404, "消息不存在");
    }
    if (notificationRecords[index].status === "UNREAD") {
      notificationRecords[index] = {
        ...notificationRecords[index],
        status: "READ",
        readTime: nowText(),
      };
    }
    return ok(null);
  }

  if (method === "DELETE" && path.startsWith("/notification/")) {
    const id = Number(path.split("/").pop());
    const index = notificationRecords.findIndex((item) => item.id === id);
    if (index < 0) {
      return fail(404, 404, "消息不存在");
    }
    notificationRecords.splice(index, 1);
    return ok(null);
  }

  return null;
}

const MOCK_EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function normalizeEmail(email: string): string {
  return email.trim().toLowerCase();
}

function handleUserRequest(method: string, path: string, data: unknown): MockResponse | null {
  if (method === "GET" && path === "/user/info") {
    return ok({ ...mockUserInfo });
  }

  if (method === "GET" && path === "/user/email/bound") {
    return ok(Boolean(mockUserInfo.email && MOCK_EMAIL_PATTERN.test(mockUserInfo.email)));
  }

  if (method === "POST" && path === "/user/email/captcha") {
    const payload = asRecord(data);
    const email = typeof payload.email === "string" ? normalizeEmail(payload.email) : "";
    if (!email || !MOCK_EMAIL_PATTERN.test(email)) {
      return fail(400, 400, "邮箱格式不正确");
    }
    return ok(null);
  }

  if (method === "POST" && path === "/user/email") {
    const payload = asRecord(data);
    const email = typeof payload.email === "string" ? normalizeEmail(payload.email) : "";
    const captcha = typeof payload.captcha === "string" ? payload.captcha.trim() : "";
    if (!email || !MOCK_EMAIL_PATTERN.test(email)) {
      return fail(400, 400, "邮箱格式不正确");
    }
    if (!/^\d{6}$/.test(captcha)) {
      return fail(400, 400, "验证码错误或已过期");
    }
    const previousEmail = mockUserInfo.email;
    mockUserInfo = { ...mockUserInfo, email };
    if (previousEmail !== email) {
      const now = nowText();
      notificationRecords = notificationRecords.map((item) => (
        item.type === "BIND_EMAIL_REMINDER" && item.status === "UNREAD"
          ? { ...item, status: "READ", readTime: now } : item
      ));
    }
    return ok({ expGained: 20, leveledUp: false, currentLevel: 1 });
  }

  if (method === "PATCH" && path === "/user/update-info") {
    const payload = asRecord(data);
    const username = typeof payload.username === "string" ? payload.username.trim() : "";
    if (!username) {
      return fail(400, 400, "用户名不能为空");
    }
    if (username.length > 50) {
      return fail(400, 400, "用户名长度不能超过50");
    }
    mockUserInfo = { ...mockUserInfo, username };
    return ok(null);
  }

  if (method === "PATCH" && path === "/user/update-avatar") {
    const payload = asRecord(data);
    const avatar = typeof payload.avatar === "string" ? payload.avatar.trim() : "";
    if (!avatar) {
      return fail(400, 400, "头像不能为空");
    }
    mockUserInfo = { ...mockUserInfo, avatar };
    return ok(null);
  }

  return null;
}

const PURCHASE_ITEM_STATUS_DESC: Record<number, string> = {
  1: "待采购",
  2: "已入库",
  3: "跳过",
  4: "已采购不入库",
};

function toPurchasePlanVO(plan: PurchasePlanVO): PurchasePlanVO {
  const items = (plan.items || []).map((item) => ({
    ...item,
    statusDesc: PURCHASE_ITEM_STATUS_DESC[item.status ?? 1] || "待采购",
  }));
  const fridge = fridgeRecords.find((record) => record.fridge.id === plan.fridgeId);
  return {
    ...plan,
    fridgeName: fridge?.fridge.fridgeName,
    items,
    totalItems: items.length,
    completedItems: items.filter((item) => item.status !== 1).length,
    storedCount: items.filter((item) => item.status === 2).length,
    notStoredCount: items.filter((item) => item.status === 4).length,
    skippedCount: items.filter((item) => item.status === 3).length,
    expGained: 0,
    leveledUp: false,
    currentLevel: 1,
    badgesUnlocked: [],
  };
}

function sortedPurchasePlanRecords(): PurchasePlanVO[] {
  return [...purchasePlanRecords].sort((left, right) => {
    const timeCompare = (right.createTime || "").localeCompare(left.createTime || "");
    return timeCompare !== 0 ? timeCompare : (right.id ?? 0) - (left.id ?? 0);
  });
}

function validatePurchasePlanName(value: unknown): { planName?: string; error?: string } {
  const planName = typeof value === "string" ? value.trim() : "";
  if (!planName) {
    return { error: "方案名称不能为空" };
  }
  if (planName.length > 100) {
    return { error: "方案名称长度不能超过100" };
  }
  return { planName };
}

function buildPurchasePlanItems(rawItems: unknown): { items?: PurchasePlanItemVO[]; error?: string } {
  if (!Array.isArray(rawItems) || rawItems.length === 0) {
    return { error: "物品清单不能为空" };
  }
  const categories = categoryRecords;
  const units = unitRecords;
  const items: PurchasePlanItemVO[] = [];
  for (const rawItem of rawItems) {
    const item = asRecord(rawItem);
    const itemName = typeof item.itemName === "string" ? item.itemName.trim() : "";
    if (!itemName) {
      return { error: "物品名称不能为空" };
    }
    const plannedNum = parsePositiveNumber(item.plannedNum);
    if (plannedNum === undefined) {
      return { error: "计划数量必须大于0" };
    }
    const itemUnitId = asOptionalNumber(item.itemUnitId);
    if (itemUnitId === undefined) {
      return { error: "单位ID不能为空" };
    }
    const categoryId = asOptionalNumber(item.categoryId);
    const category = categories.find((entry) => entry.id === categoryId);
    const unit = units.find((entry) => entry.id === itemUnitId);
    items.push({
      itemName,
      categoryId,
      categoryName: category?.categoryName,
      plannedNum,
      itemUnitId,
      itemUnitName: unit?.unitName,
      unitTypeId: unit?.unitTypeId,
      unitTypeName: unit?.unitTypeName,
      storeInFridge: asOptionalBoolean(item.storeInFridge) ?? true,
      status: 1,
    });
  }
  return { items };
}

function assignPurchaseItemIds(plan: PurchasePlanVO): void {
  const planId = plan.id ?? 0;
  (plan.items || []).forEach((item, index) => {
    item.id = planId * 100 + index + 1;
    item.planId = planId;
  });
}

function parsePurchasePlanPath(path: string): { id: number; action?: string } | null {
  const match = /^\/purchase\/plan\/(\d+)(?:\/(cancel|send-email|settle))?$/.exec(path);
  if (!match) {
    return null;
  }
  return { id: Number(match[1]), action: match[2] };
}

/** 每个用户最多保存的模板数量（与后端一致） */
const MAX_PURCHASE_TEMPLATES = 10;

function toPurchaseTemplateVO(template: PurchasePlanTemplateVO): PurchasePlanTemplateVO {
  const items = (template.items || []).map((item) => {
    const category = categoryRecords.find((entry) => entry.id === item.categoryId);
    const unit = unitRecords.find((entry) => entry.id === item.itemUnitId);
    return {
      ...item,
      categoryName: category?.categoryName ?? item.categoryName,
      itemUnitName: unit?.unitName ?? item.itemUnitName,
      unitTypeId: unit?.unitTypeId ?? item.unitTypeId,
      unitTypeName: unit?.unitTypeName ?? item.unitTypeName,
    };
  });
  return { ...template, items, itemCount: items.length };
}

function sortedPurchaseTemplateRecords(): PurchasePlanTemplateVO[] {
  return [...purchaseTemplateRecords].sort((left, right) => {
    const timeCompare = (right.createTime || "").localeCompare(left.createTime || "");
    return timeCompare !== 0 ? timeCompare : (right.id ?? 0) - (left.id ?? 0);
  });
}

function validateTemplateName(value: unknown): { templateName?: string; error?: string } {
  const templateName = typeof value === "string" ? value.trim() : "";
  if (!templateName) {
    return { error: "模板名称不能为空" };
  }
  if (templateName.length > 100) {
    return { error: "模板名称长度不能超过100" };
  }
  return { templateName };
}

function buildTemplateItems(rawItems: unknown): { items?: PurchasePlanTemplateItemVO[]; error?: string } {
  if (!Array.isArray(rawItems) || rawItems.length === 0) {
    return { error: "物品清单不能为空" };
  }
  const items: PurchasePlanTemplateItemVO[] = [];
  for (let index = 0; index < rawItems.length; index++) {
    const item = asRecord(rawItems[index]);
    const itemName = typeof item.itemName === "string" ? item.itemName.trim() : "";
    if (!itemName) {
      return { error: "物品名称不能为空" };
    }
    if (itemName.length > 100) {
      return { error: "物品名称长度不能超过100" };
    }
    const plannedNum = parsePositiveNumber(item.plannedNum);
    if (plannedNum === undefined) {
      return { error: "计划数量必须大于0" };
    }
    const itemUnitId = asOptionalNumber(item.itemUnitId);
    if (itemUnitId === undefined) {
      return { error: "单位ID不能为空" };
    }
    items.push({
      itemName,
      categoryId: asOptionalNumber(item.categoryId),
      plannedNum,
      itemUnitId,
      storeInFridge: asOptionalBoolean(item.storeInFridge) ?? true,
      sortOrder: index,
    });
  }
  return { items };
}

function assignTemplateItemIds(template: PurchasePlanTemplateVO): void {
  const templateId = template.id ?? 0;
  (template.items || []).forEach((item, index) => {
    item.id = templateId * 100 + index + 1;
    item.templateId = templateId;
    item.sortOrder = index;
  });
}

function parsePurchaseTemplatePath(path: string): { id: number } | null {
  const prefix = "/purchase/template/";
  if (!path.startsWith(prefix)) {
    return null;
  }
  const id = Number(path.slice(prefix.length));
  return Number.isInteger(id) && id > 0 ? { id } : null;
}

function validateTemplateCreate(templateName: string, excludeId?: number): string {
  if (purchaseTemplateRecords.length >= MAX_PURCHASE_TEMPLATES) {
    return "模板数量已达上限（最多 10 个）";
  }
  const duplicated = purchaseTemplateRecords.some(
    (template) => template.templateName === templateName && template.id !== excludeId,
  );
  return duplicated ? "模板名称已存在" : "";
}

function buildRecommendItem(
  categories: ItemCategoryVO[],
  units: ItemUnitVO[],
  itemName: string,
  plannedNum: number,
  unitId: number,
  categoryId: number,
  reason: string,
  essential: boolean,
  storeInFridge: boolean,
): PurchaseRecommendItemVO {
  const category = categories.find((entry) => entry.id === categoryId);
  const unit = units.find((entry) => entry.id === unitId);
  return {
    itemName,
    plannedNum,
    unitId,
    unitName: unit?.unitName,
    unitTypeId: unit?.unitTypeId,
    unitTypeName: unit?.unitTypeName,
    categoryId,
    categoryName: category?.categoryName,
    reason,
    essential,
    storeInFridge,
  };
}

function handlePurchaseRecommend(data: unknown): MockResponse {
  const payload = asRecord(data);
  const rawMode = payload.mode === undefined || payload.mode === null
    ? ""
    : String(payload.mode).trim();
  const mode = rawMode.toLowerCase();
  if (mode !== "daily" && mode !== "special") {
    return fail(400, 400, `不支持的推荐模式：${rawMode}`);
  }
  const categories = categoryRecords;
  const units = unitRecords;
  if (mode === "daily") {
    return ok({
      sufficientData: true,
      tips: [
        "根据当前冰箱库存，建议优先补充保质期短、消耗快的生鲜食材。",
        "按 3~5 天的消耗量采购即可，避免囤积导致过期浪费。",
        "入库时补充生产日期和保质期，方便后续接收临期提醒。",
      ],
      items: [
        buildRecommendItem(categories, units, "牛奶", 2, 2, 4, "早餐常用饮品，当前库存消耗较快", true, true),
        buildRecommendItem(categories, units, "鸡蛋", 10, 1, 3, "日常烹饪基础食材，建议保持库存", true, true),
        buildRecommendItem(categories, units, "西红柿", 3, 1, 1, "百搭蔬菜，适合家常菜与汤品", false, true),
        buildRecommendItem(categories, units, "苹果", 4, 1, 2, "补充维生素，适合作为日常水果", false, true),
      ],
    });
  }
  const sceneTemplate = asOptionalString(payload.sceneTemplate);
  const sceneDesc = asOptionalString(payload.sceneDesc);
  if (!sceneTemplate && !sceneDesc) {
    return fail(400, 400, "请选择场景模板或输入场景描述");
  }
  const estimatedPeople = asOptionalNumber(payload.estimatedPeople);
  if (estimatedPeople === undefined || estimatedPeople <= 0) {
    return fail(400, 400, "特殊场景模式下 estimatedPeople 必须大于0");
  }
  return ok({
    sufficientData: true,
    tips: [
      `已按 ${estimatedPeople} 人份的生鲜需求生成本次特殊场景采购清单。`,
      "建议提前采购肉类并冷藏腌制，保证聚餐当天的口感。",
      "可按实际到餐人数适当调整食材数量，避免剩余浪费。",
    ],
    items: [
      buildRecommendItem(categories, units, "肥牛卷", 2, 2, 3, "火锅与烧烤的经典肉类食材", true, true),
      buildRecommendItem(categories, units, "鸡翅", 2, 5, 3, "聚餐烤制主菜，按人数适量准备", true, true),
      buildRecommendItem(categories, units, "金针菇", 2, 4, 1, "吸汁入味的菌菇配菜，适合多人分享", false, true),
      buildRecommendItem(categories, units, "可乐", 4, 3, 5, "聚餐解腻饮品，可按人数准备", false, false),
    ],
  });
}

function handlePurchaseRequest(method: string, path: string, data: unknown): MockResponse | null {
  if (method === "GET" && path === "/purchase/scene-templates") {
    return ok(createMockSceneTemplates());
  }

  if (method === "POST" && path === "/purchase/recommend") {
    return handlePurchaseRecommend(data);
  }

  if (method === "GET" && path === "/purchase/plan") {
    const payload = asRecord(data);
    const planStatus = asOptionalNumber(payload.planStatus);
    const list = sortedPurchasePlanRecords().filter((plan) => (
      planStatus === undefined || plan.planStatus === planStatus
    ));
    return ok(list.map(toPurchasePlanVO));
  }

  if (method === "POST" && path === "/purchase/plan") {
    const payload = asRecord(data);
    const fridgeId = asOptionalNumber(payload.fridgeId);
    if (fridgeId === undefined) {
      return fail(400, 400, "冰箱ID不能为空");
    }
    const nameResult = validatePurchasePlanName(payload.planName);
    if (nameResult.error) {
      return fail(400, 400, nameResult.error);
    }
    const itemsResult = buildPurchasePlanItems(payload.items);
    if (itemsResult.error) {
      return fail(400, 400, itemsResult.error);
    }
    const maxId = purchasePlanRecords.reduce((max, plan) => Math.max(max, plan.id ?? 0), 100);
    const now = nowText();
    const plan: PurchasePlanVO = {
      id: maxId + 1,
      fridgeId,
      planName: nameResult.planName,
      source: "MANUAL_CREATE",
      sourceDesc: "手动创建",
      planStatus: 1,
      sceneDesc: asOptionalString(payload.sceneDesc),
      createTime: now,
      updateTime: now,
      items: itemsResult.items,
    };
    assignPurchaseItemIds(plan);
    purchasePlanRecords.unshift(plan);
    return ok(toPurchasePlanVO(plan));
  }

  if (method === "GET" && path === "/purchase/template") {
    return ok(sortedPurchaseTemplateRecords().map(toPurchaseTemplateVO));
  }

  if (method === "POST" && path === "/purchase/template") {
    const payload = asRecord(data);
    const nameResult = validateTemplateName(payload.templateName);
    if (nameResult.error) {
      return fail(400, 400, nameResult.error);
    }
    const itemsResult = buildTemplateItems(payload.items);
    if (itemsResult.error) {
      return fail(400, 400, itemsResult.error);
    }
    const sceneDesc = asOptionalString(payload.sceneDesc);
    if (sceneDesc && sceneDesc.length > 255) {
      return fail(400, 400, "场景描述长度不能超过255");
    }
    const limitError = validateTemplateCreate(nameResult.templateName as string);
    if (limitError) {
      return fail(400, 400, limitError);
    }
    const maxId = purchaseTemplateRecords.reduce((max, template) => Math.max(max, template.id ?? 0), 200);
    const now = nowText();
    const template: PurchasePlanTemplateVO = {
      id: maxId + 1,
      templateName: nameResult.templateName,
      sceneDesc,
      createTime: now,
      updateTime: now,
      items: itemsResult.items,
    };
    assignTemplateItemIds(template);
    purchaseTemplateRecords.unshift(template);
    return ok(toPurchaseTemplateVO(template));
  }

  if (method === "POST" && path === "/purchase/template/from-plan") {
    const payload = asRecord(data);
    const planId = asOptionalNumber(payload.planId);
    if (planId === undefined) {
      return fail(400, 400, "方案ID不能为空");
    }
    const sourcePlan = purchasePlanRecords.find((entry) => entry.id === planId);
    if (!sourcePlan) {
      return fail(404, 404, "采购方案不存在");
    }
    const planItems = sourcePlan.items || [];
    if (!planItems.length) {
      return fail(400, 400, "采购方案没有物品，无法保存为模板");
    }
    const nameResult = validateTemplateName(payload.templateName);
    if (nameResult.error) {
      return fail(400, 400, nameResult.error);
    }
    const limitError = validateTemplateCreate(nameResult.templateName as string);
    if (limitError) {
      return fail(400, 400, limitError);
    }
    const maxId = purchaseTemplateRecords.reduce((max, template) => Math.max(max, template.id ?? 0), 200);
    const now = nowText();
    const template: PurchasePlanTemplateVO = {
      id: maxId + 1,
      templateName: nameResult.templateName,
      sceneDesc: sourcePlan.sceneDesc,
      createTime: now,
      updateTime: now,
      items: planItems.map((item, index) => ({
        itemName: item.itemName,
        categoryId: item.categoryId,
        plannedNum: item.plannedNum,
        itemUnitId: item.itemUnitId,
        storeInFridge: item.storeInFridge !== false,
        sortOrder: index,
      })),
    };
    assignTemplateItemIds(template);
    purchaseTemplateRecords.unshift(template);
    return ok(toPurchaseTemplateVO(template));
  }

  const templatePath = parsePurchaseTemplatePath(path);
  if (templatePath) {
    const templateIndex = purchaseTemplateRecords.findIndex((template) => template.id === templatePath.id);
    if (templateIndex < 0) {
      return fail(404, 404, "采购模板不存在");
    }
    const template = purchaseTemplateRecords[templateIndex];

    if (method === "GET") {
      return ok(toPurchaseTemplateVO(template));
    }

    if (method === "PUT") {
      const payload = asRecord(data);
      const nameResult = validateTemplateName(payload.templateName);
      if (nameResult.error) {
        return fail(400, 400, nameResult.error);
      }
      const itemsResult = buildTemplateItems(payload.items);
      if (itemsResult.error) {
        return fail(400, 400, itemsResult.error);
      }
      const sceneDesc = asOptionalString(payload.sceneDesc);
      if (sceneDesc && sceneDesc.length > 255) {
        return fail(400, 400, "场景描述长度不能超过255");
      }
      const limitError = validateTemplateCreate(nameResult.templateName as string, template.id);
      if (limitError) {
        return fail(400, 400, limitError);
      }
      const updated: PurchasePlanTemplateVO = {
        ...template,
        templateName: nameResult.templateName,
        sceneDesc,
        items: itemsResult.items,
        updateTime: nowText(),
      };
      assignTemplateItemIds(updated);
      purchaseTemplateRecords[templateIndex] = updated;
      return ok(toPurchaseTemplateVO(updated));
    }

    if (method === "DELETE") {
      purchaseTemplateRecords.splice(templateIndex, 1);
      return ok(null);
    }
  }

  const planPath = parsePurchasePlanPath(path);
  if (!planPath) {
    return null;
  }

  const index = purchasePlanRecords.findIndex((plan) => plan.id === planPath.id);
  if (index < 0) {
    return fail(404, 404, "采购方案不存在");
  }
  const plan = purchasePlanRecords[index];

  if (!planPath.action && method === "GET") {
    return ok(toPurchasePlanVO(plan));
  }

  if (!planPath.action && method === "PUT") {
    if (plan.planStatus !== 1) {
      return fail(400, 400, "只有待采购状态的计划可以修改");
    }
    const payload = asRecord(data);
    const nameResult = validatePurchasePlanName(payload.planName);
    if (nameResult.error) {
      return fail(400, 400, nameResult.error);
    }
    const itemsResult = buildPurchasePlanItems(payload.items);
    if (itemsResult.error) {
      return fail(400, 400, itemsResult.error);
    }
    const updated: PurchasePlanVO = {
      ...plan,
      planName: nameResult.planName,
      sceneDesc: asOptionalString(payload.sceneDesc),
      items: itemsResult.items,
      updateTime: nowText(),
    };
    assignPurchaseItemIds(updated);
    purchasePlanRecords[index] = updated;
    return ok(toPurchasePlanVO(updated));
  }

  if (!planPath.action && method === "DELETE") {
    if (plan.planStatus !== 1 && plan.planStatus !== 3) {
      return fail(400, 400, "只有待采购或已取消状态的计划可以删除");
    }
    purchasePlanRecords.splice(index, 1);
    return ok(null);
  }

  if (planPath.action === "cancel" && method === "POST") {
    if (plan.planStatus !== 1) {
      return fail(400, 400, "只有待采购状态的计划可以取消");
    }
    purchasePlanRecords[index] = { ...plan, planStatus: 3, updateTime: nowText() };
    return ok(null);
  }

  if (planPath.action === "send-email" && method === "POST") {
    if (plan.planStatus !== 1) {
      return fail(400, 400, "只有待采购状态的计划可以发送邮件");
    }
    return ok(null);
  }

  if (planPath.action === "settle" && method === "POST") {
    if (plan.planStatus !== 1) {
      return fail(400, 400, "只有待采购状态的计划可以入库结算");
    }
    const payload = asRecord(data);
    const rawItems = payload.items;
    if (!Array.isArray(rawItems) || rawItems.length === 0) {
      return fail(400, 400, "核对列表不能为空");
    }

    const categories = categoryRecords;
    const units = unitRecords;
    const existingItems = plan.items || [];
    const existingMap = new Map<number, PurchasePlanItemVO>();
    for (const item of existingItems) {
      if (item.id !== undefined) {
        existingMap.set(item.id, item);
      }
    }

    const coveredIds = new Set<number>();
    const settledItems: PurchasePlanItemVO[] = [];
    let maxItemId = existingItems.reduce((max, item) => Math.max(max, item.id ?? 0), 0);
    let settledCount = 0;
    let notStoredCount = 0;
    let skippedCount = 0;

    for (const rawItem of rawItems) {
      const entry = asRecord(rawItem);
      const planItemId = asOptionalNumber(entry.planItemId);
      const skip = entry.skip === true;
      const itemName = typeof entry.itemName === "string" ? entry.itemName.trim() : "";
      const categoryId = asOptionalNumber(entry.categoryId);
      const itemUnitId = asOptionalNumber(entry.itemUnitId);
      const actualNum = parsePositiveNumber(entry.actualNum);
      const category = categories.find((item) => item.id === categoryId);
      const unit = units.find((item) => item.id === itemUnitId);
      const forceStore = asOptionalBoolean(entry.forceStoreInFridge);

      if (planItemId !== undefined) {
        const existing = existingMap.get(planItemId);
        if (!existing) {
          return fail(404, 404, "采购方案物品不存在");
        }
        coveredIds.add(planItemId);
        if (!skip) {
          if (actualNum === undefined) {
            return fail(400, 400, "非跳过项的实际数量必须大于0");
          }
          if (categoryId !== undefined && !category) {
            return fail(400, 400, "分类不存在");
          }
          if (itemUnitId !== undefined && !unit) {
            return fail(400, 400, "单位不存在");
          }
        }
        const shouldStore = forceStore !== undefined ? forceStore : existing.storeInFridge !== false;
        settledItems.push({
          ...existing,
          itemName: itemName || existing.itemName,
          categoryId: categoryId ?? existing.categoryId,
          categoryName: category?.categoryName ?? existing.categoryName,
          itemUnitId: itemUnitId ?? existing.itemUnitId,
          itemUnitName: unit?.unitName ?? existing.itemUnitName,
          unitTypeId: unit?.unitTypeId ?? existing.unitTypeId,
          unitTypeName: unit?.unitTypeName ?? existing.unitTypeName,
          actualNum: skip ? undefined : actualNum,
          productionDate: asOptionalString(entry.productionDate),
          shelfLifeDays: asOptionalNumber(entry.shelfLifeDays),
          storageLocation: asOptionalString(entry.storageLocation),
          remark: asOptionalString(entry.remark),
          storeInFridge: shouldStore,
          status: skip ? 3 : shouldStore ? 2 : 4,
        });
        if (skip) {
          skippedCount += 1;
        } else if (shouldStore) {
          settledCount += 1;
        } else {
          notStoredCount += 1;
        }
        continue;
      }

      if (skip) {
        return fail(400, 400, "新增物品不能跳过");
      }
      if (!itemName) {
        return fail(400, 400, "新增物品名称不能为空");
      }
      if (categoryId === undefined || !category) {
        return fail(400, 400, "新增物品分类不能为空");
      }
      if (itemUnitId === undefined || !unit) {
        return fail(400, 400, "新增物品单位不能为空");
      }
      if (actualNum === undefined) {
        return fail(400, 400, "新增物品实际数量必须大于0");
      }
      const shouldStore = forceStore !== undefined ? forceStore : true;
      maxItemId += 1;
      settledItems.push({
        id: maxItemId,
        planId: plan.id,
        itemName,
        categoryId,
        categoryName: category.categoryName,
        plannedNum: actualNum,
        itemUnitId,
        itemUnitName: unit.unitName,
        unitTypeId: unit.unitTypeId,
        unitTypeName: unit.unitTypeName,
        actualNum,
        productionDate: asOptionalString(entry.productionDate),
        shelfLifeDays: asOptionalNumber(entry.shelfLifeDays),
        storageLocation: asOptionalString(entry.storageLocation),
        remark: asOptionalString(entry.remark),
        storeInFridge: shouldStore,
        status: shouldStore ? 2 : 4,
      });
      if (shouldStore) {
        settledCount += 1;
      } else {
        notStoredCount += 1;
      }
    }

    for (const item of existingItems) {
      if (item.id !== undefined && !coveredIds.has(item.id)) {
        return fail(400, 400, "请完成所有物品的核对");
      }
    }

    const now = nowText();
    const today = now.slice(0, 10);
    let maxFridgeItemId = itemRecords.reduce((max, item) => Math.max(max, item.id ?? 0), 1000);
    for (const item of settledItems) {
      if (item.status !== 2) {
        continue;
      }
      maxFridgeItemId += 1;
      itemRecords.unshift({
        id: maxFridgeItemId,
        fridgeId: plan.fridgeId,
        itemName: item.itemName,
        categoryId: item.categoryId,
        categoryName: item.categoryName,
        itemUnitId: item.itemUnitId,
        unitName: item.itemUnitName,
        unitTypeId: item.unitTypeId,
        unitTypeName: item.unitTypeName,
        itemNum: item.actualNum,
        storageLocation: item.storageLocation,
        storedDate: today,
        productionDate: item.productionDate,
        shelfLifeDays: item.shelfLifeDays,
        remark: item.remark,
        createTime: now,
        updateTime: now,
      });
      if (plan.fridgeId !== undefined) {
        syncFridgeItemStats(plan.fridgeId, 1);
      }
    }

    purchasePlanRecords[index] = {
      ...plan,
      planStatus: 2,
      items: settledItems,
      updateTime: now,
    };

    return ok({
      planId: plan.id,
      settledCount,
      notStoredCount,
      skippedCount,
      expGained: 20,
      badgeExpTotal: 0,
      dailyExpToday: 20,
      dailyExpLimit: 150,
      leveledUp: false,
      currentLevel: 1,
      badgesUnlocked: [],
    });
  }

  return null;
}

// ======================== AI 对话 ========================

function mockAiFreshness(item: ItemVO): { label: string; type: string; remainingDays: number | null } {
  const shelfLifeDays = typeof item.shelfLifeDays === "number" ? item.shelfLifeDays : 0;
  if (shelfLifeDays > 30) {
    return { label: "长保质期", type: "info", remainingDays: null };
  }
  if (!item.productionDate || !shelfLifeDays) {
    return { label: "-", type: "info", remainingDays: null };
  }
  const productionDate = new Date(item.productionDate.replace(/-/g, "/"));
  const diffDays = Math.floor((Date.now() - productionDate.getTime()) / 86400000);
  const remainingDays = shelfLifeDays - diffDays;
  const ratio = (remainingDays / shelfLifeDays) * 100;
  if (ratio <= 0) {
    return { label: "已过期", type: "danger", remainingDays };
  }
  if (ratio < 20) {
    return { label: "临期", type: "warning", remainingDays };
  }
  if (ratio < 50) {
    return { label: "一般", type: "primary", remainingDays };
  }
  return { label: "新鲜", type: "success", remainingDays };
}

function mockAiFridgeName(fridgeId?: number): string {
  const record = fridgeRecords.find((item) => item.fridge.id === fridgeId);
  return record?.fridge.fridgeName || "未知冰箱";
}

function mockAiFridgeListReply(): { messageType: string; text: string; data: unknown } {
  const fridges = fridgeRecords.map((record) => ({
    id: record.fridge.id,
    name: record.fridge.fridgeName,
    itemCount: record.fridge.itemCount ?? 0,
    isDefault: record.fridge.isDefault === true,
  }));
  return {
    messageType: "fridge_list",
    text: fridges.length ? "你目前有 " + fridges.length + " 个冰箱：" : "你目前还没有创建冰箱，快去添加一个吧！",
    data: { fridges },
  };
}

function mockAiItemListReply(): { messageType: string; text: string; data: unknown } {
  const items = itemRecords.slice(0, 8).map((item) => {
    const freshness = mockAiFreshness(item);
    return {
      id: item.id,
      name: item.itemName,
      num: item.itemNum,
      unit: item.unitName || "",
      fridgeName: mockAiFridgeName(item.fridgeId),
      freshnessLabel: freshness.label,
      freshnessType: freshness.type,
    };
  });
  return {
    messageType: "item_list",
    text: items.length ? "找到 " + items.length + " 个物品：" : "你的冰箱里暂时没有物品。",
    data: { items },
  };
}

function mockAiExpiringReply(): { messageType: string; text: string; data: unknown } {
  const candidates = itemRecords
    .map((item) => ({ item, freshness: mockAiFreshness(item) }))
    .filter((entry) => entry.freshness.label === "临期" || entry.freshness.label === "已过期");
  const expiringCount = candidates.filter((entry) => entry.freshness.label === "临期").length;
  const expiredCount = candidates.length - expiringCount;
  const items = candidates.map((entry) => ({
    id: entry.item.id,
    name: entry.item.itemName,
    num: entry.item.itemNum,
    unit: entry.item.unitName || "",
    fridgeName: mockAiFridgeName(entry.item.fridgeId),
    remainingDays: entry.freshness.remainingDays ?? 0,
    freshnessType: entry.freshness.type,
  }));
  return {
    messageType: "expiring_alert",
    text: items.length
      ? "⚠️ 发现 " + items.length + " 件需要关注的物品（" + expiringCount + " 件临期，" + expiredCount + " 件已过期）："
      : "🎉 没有发现临期或过期的物品，继续保持！",
    data: { expiringCount, expiredCount, total: items.length, items },
  };
}

function mockAiRecipeReply(itemNames: string[]): { messageType: string; text: string; data: unknown } {
  const matched = itemNames.length ? itemNames : ["西红柿", "鸡蛋"];
  return {
    messageType: "recipe_recommend",
    text: itemNames.length
      ? "根据你引用的「" + itemNames.join("、") + "」推荐这几道菜："
      : "根据你冰箱里的食材，推荐这几道菜：",
    data: {
      recipes: [
        {
          name: "番茄炒蛋",
          description: "酸甜开胃，10 分钟出锅",
          difficulty: "简单",
          cookTime: "10 分钟",
          matchedItems: matched,
          missingItems: ["小葱"],
        },
        {
          name: "西兰花炒虾仁",
          description: "高蛋白低脂，适合晚餐",
          difficulty: "中等",
          cookTime: "15 分钟",
          matchedItems: itemNames.length ? itemNames.slice(0, 1) : ["西兰花"],
          missingItems: ["虾仁", "蒜"],
        },
      ],
    },
  };
}

function mockAiCalorieReply(itemNames: string[]): { messageType: string; text: string; data: unknown } {
  const table: Record<string, number> = {
    鸡蛋: 143,
    牛奶: 124,
    西红柿: 38,
    全麦面包: 160,
    苹果: 95,
    鸡胸肉: 165,
    黄瓜: 16,
    西兰花: 34,
  };
  const names = itemNames.length ? itemNames : ["鸡蛋", "西红柿", "全麦面包", "牛奶"];
  const items = names.map((name) => ({
    name,
    amount: "1 份",
    calories: table[name] ?? 120,
    icon: "🥗",
  }));
  const total = items.reduce((sum, item) => sum + item.calories, 0);
  return {
    messageType: "calorie_calculation",
    text: itemNames.length
      ? "按你引用的食材估算，总热量约 " + total + " 千卡"
      : "这顿饭的总热量约 " + total + " 千卡",
    data: {
      totalCalories: total,
      unit: "千卡",
      serving: "1 人份",
      items,
      nutrition: { protein: "24g", fat: "18g", carbs: "48g" },
      summary: itemNames.length
        ? "以上按引用食材的常见份量估算，实际数值会随做法波动。"
        : "蛋白质充足，主食略多，可以再配一份绿叶菜。",
    },
  };
}

function mockAiTrendReply(): { messageType: string; text: string; data: unknown } {
  const dates: string[] = [];
  const takeOut: number[] = [];
  const add: number[] = [];
  const now = new Date();
  for (let offset = 6; offset >= 0; offset--) {
    const date = new Date(now.getFullYear(), now.getMonth(), now.getDate() - offset);
    const seed = date.getFullYear() * 10000 + (date.getMonth() + 1) * 100 + date.getDate();
    dates.push(String(date.getMonth() + 1).padStart(2, "0") + "-" + String(date.getDate()).padStart(2, "0"));
    takeOut.push(seed % 4);
    add.push(seed % 3);
  }
  return {
    messageType: "trend_chart",
    text: "这是你近 7 天的取出/入库趋势：",
    data: {
      chartType: "line",
      title: "近7天趋势",
      dates,
      series: [
        { name: "取出", color: "#64B5F6", counts: takeOut },
        { name: "入库", color: "#81C784", counts: add },
      ],
    },
  };
}

function buildMockAiReply(
  message: string,
  attachments: Array<{ type: string; id: number; name: string }>,
): { messageType: string; text: string; data: unknown } {
  const text = message.trim();
  const itemNames = attachments.filter((item) => item.type === "item").map((item) => item.name);
  if (/临期|过期/.test(text)) {
    return mockAiExpiringReply();
  }
  if (/菜谱|做法|吃什么|推荐一道/.test(text)) {
    return mockAiRecipeReply(itemNames);
  }
  if (/热量|卡路里/.test(text)) {
    return mockAiCalorieReply(itemNames);
  }
  if (/趋势/.test(text)) {
    return mockAiTrendReply();
  }
  if (/物品|有什么/.test(text)) {
    return mockAiItemListReply();
  }
  if (/冰箱/.test(text)) {
    return mockAiFridgeListReply();
  }
  if (attachments.length) {
    return {
      messageType: "text",
      text: "我已收到你引用的 " + attachments.length + " 项（" + attachments.map((item) => item.name).join("、") + "），可以让我推荐菜谱或估算热量。",
      data: null,
    };
  }
  return {
    messageType: "text",
    text: "我可以帮你查看冰箱和物品、提醒临期食材、推荐菜谱、估算热量，还能看近几天的出入库趋势。",
    data: null,
  };
}

function mockAiSuggestions(messageType: string): string[] {
  switch (messageType) {
    case "fridge_list":
      return ["查看物品", "临期提醒", "推荐菜谱"];
    case "item_list":
      return ["查看冰箱", "临期提醒", "推荐菜谱"];
    case "expiring_alert":
      return ["查看冰箱", "推荐菜谱处理临期食材"];
    case "recipe_recommend":
      return ["查看冰箱", "还有什么菜谱"];
    case "calorie_calculation":
      return ["查看冰箱", "推荐菜谱", "临期提醒"];
    case "trend_chart":
      return ["查看冰箱", "临期提醒"];
    default:
      return ["我的冰箱里有什么", "临期提醒", "推荐一道菜"];
  }
}

function resetAiRecords(): void {
  const fridgeReply = mockAiFridgeListReply();
  const expiringReply = mockAiExpiringReply();
  const recipeReply = mockAiRecipeReply([]);
  aiSessionRecords = [
    { sessionId: "mock-session-1", title: "我的冰箱里有什么", lastActiveTime: "2026-12-24 20:15:00" },
    { sessionId: "mock-session-2", title: "推荐一道菜", lastActiveTime: "2026-12-23 18:40:00" },
  ];
  aiMessageRecords = {
    "mock-session-1": [
      { role: "user", content: "我的冰箱里有什么", createTime: "2026-12-24 20:14:20" },
      { role: "assistant", content: fridgeReply.text, messageType: fridgeReply.messageType, data: fridgeReply.data, createTime: "2026-12-24 20:14:22" },
      { role: "user", content: "临期提醒", createTime: "2026-12-24 20:15:00" },
      { role: "assistant", content: expiringReply.text, messageType: expiringReply.messageType, data: expiringReply.data, createTime: "2026-12-24 20:15:02" },
    ],
    "mock-session-2": [
      { role: "user", content: "推荐一道菜", createTime: "2026-12-23 18:39:10" },
      { role: "assistant", content: recipeReply.text, messageType: recipeReply.messageType, data: recipeReply.data, createTime: "2026-12-23 18:39:12" },
    ],
  };
}

function handleAiRequest(method: string, path: string, data: unknown): MockResponse | null {
  if (method === "POST" && path === "/ai/chat") {
    const payload = asRecord(data);
    const message = typeof payload.message === "string" ? payload.message.trim() : "";
    if (message.length > 2000) {
      return fail(400, 400, "消息内容长度不能超过2000个字符");
    }
    const rawAttachments = Array.isArray(payload.attachments) ? payload.attachments : [];
    const attachments = rawAttachments
      .map((entry) => asRecord(entry))
      .filter((entry) => typeof entry.type === "string" && typeof entry.id === "number")
      .slice(0, 10)
      .map((entry) => ({
        type: entry.type as string,
        id: entry.id as number,
        name: typeof entry.name === "string" ? entry.name : "",
      }));
    let sessionId = typeof payload.sessionId === "string" ? payload.sessionId.trim() : "";
    let session = aiSessionRecords.find((item) => item.sessionId === sessionId);
    if (!session) {
      sessionId = "mock-session-" + (aiSessionRecords.length + 1);
      session = { sessionId, title: (message || "新对话").slice(0, 20), lastActiveTime: nowText() };
      aiSessionRecords.unshift(session);
      aiMessageRecords[sessionId] = [];
    }
    const list = aiMessageRecords[sessionId] || [];
    list.push({
      role: "user",
      content: message,
      attachments: attachments.length ? attachments : undefined,
      createTime: nowText(),
    });
    const reply = buildMockAiReply(message, attachments);
    list.push({ role: "assistant", content: reply.text, messageType: reply.messageType, data: reply.data, createTime: nowText() });
    aiMessageRecords[sessionId] = list;
    session.lastActiveTime = nowText();
    return ok({
      sessionId,
      reply,
      suggestions: mockAiSuggestions(reply.messageType),
      expGained: 5,
      dailyExpToday: 40,
      dailyExpLimit: 150,
      leveledUp: false,
      currentLevel: 3,
      badgesUnlocked: [],
    });
  }

  if (method === "GET" && path === "/ai/chat/sessions") {
    return ok(aiSessionRecords.map((item) => ({ ...item })));
  }

  const sessionMatch = /^\/ai\/chat\/session\/([^/]+)(\/messages)?$/.exec(path);
  if (sessionMatch) {
    const sessionId = decodeURIComponent(sessionMatch[1]);
    const session = aiSessionRecords.find((item) => item.sessionId === sessionId);
    if (!session) {
      return fail(404, 404, "会话不存在");
    }
    if (sessionMatch[2] && method === "GET") {
      return ok((aiMessageRecords[sessionId] || []).map((item) => ({ ...item })));
    }
    if (!sessionMatch[2] && method === "DELETE") {
      aiSessionRecords = aiSessionRecords.filter((item) => item.sessionId !== sessionId);
      delete aiMessageRecords[sessionId];
      return ok(null);
    }
  }

  return null;
}

/**
 * Mock 管理员登录：校验固定验证码，admin 账号返回超级管理员登录信息，
 * user 账号返回普通用户登录信息（用于走查"不是管理员"的提示）。
 */
function handleAuthLogin(data: unknown): MockResponse {
  const payload = asRecord(data);
  const account = asOptionalString(payload.account) || "";
  const password = typeof payload.password === "string" ? payload.password : "";
  const captcha = typeof payload.captcha === "string" ? payload.captcha.trim() : "";
  const captchaId = asOptionalString(payload.captchaId) || "";

  if (captchaId !== MOCK_CAPTCHA_ID || captcha.toLowerCase() !== MOCK_CAPTCHA_CODE) {
    return fail(400, 400, "验证码错误或已过期");
  }
  if (account === MOCK_ADMIN_ACCOUNT.account && password === MOCK_ADMIN_ACCOUNT.password) {
    return ok(createMockAdminLoginVO());
  }
  if (account === MOCK_USER_ACCOUNT.account && password === MOCK_USER_ACCOUNT.password) {
    return ok(createMockLoginVO());
  }
  return fail(400, 400, "账号或密码错误");
}

/**
 * Mock 管理端接口：数据看板、系统健康与重要通知。
 */
function handleAdminRequest(method: string, path: string, data: unknown): MockResponse | null {
  if (method === "GET" && path === "/admin/dashboard/stats") {
    return ok(createMockAdminDashboardStats());
  }

  if (method === "GET" && path === "/admin/dashboard/trend") {
    const payload = asRecord(data);
    const days = Math.min(90, Math.max(1, Math.floor(asOptionalNumber(payload.days) ?? 7)));
    return ok(createMockAdminTrend(days));
  }

  if (method === "GET" && path === "/admin/health/overview") {
    return ok(createMockAdminHealthOverview());
  }

  if (method === "GET" && path === "/admin/notification/important") {
    const payload = asRecord(data);
    const page = Math.max(1, Math.floor(asOptionalNumber(payload.page) ?? 1));
    const size = Math.min(100, Math.max(1, Math.floor(asOptionalNumber(payload.size) ?? 10)));
    const start = (page - 1) * size;
    return ok({
      list: importantNoticeRecords.slice(start, start + size).map((item) => ({ ...item })),
      total: importantNoticeRecords.length,
    });
  }

  if (method === "POST" && path === "/admin/notification/broadcast") {
    const payload = asRecord(data);
    const title = asOptionalString(payload.title) || "";
    const content = asOptionalString(payload.content) || "";
    if (!title || !content) {
      return fail(400, 400, "通知标题与内容不能为空");
    }
    const now = nowText();
    const nextId = importantNoticeRecords.reduce((max, item) => Math.max(max, Number(item.id) || 0), 0) + 1;
    importantNoticeRecords = [
      {
        id: nextId,
        title,
        content,
        priority: 0,
        status: "ACTIVE",
        broadcastCount: 1,
        broadcastTime: now,
        createTime: now,
      },
      ...importantNoticeRecords,
    ];
    return ok(null);
  }

  const rebroadcastMatch = /^\/admin\/notification\/important\/(\d+)\/broadcast$/.exec(path);
  if (method === "POST" && rebroadcastMatch) {
    const id = Number(rebroadcastMatch[1]);
    const index = importantNoticeRecords.findIndex((item) => item.id === id);
    if (index < 0) {
      return fail(404, 404, "通知不存在");
    }
    const target = importantNoticeRecords[index];
    importantNoticeRecords[index] = {
      ...target,
      status: "ACTIVE",
      broadcastCount: (Number(target.broadcastCount) || 0) + 1,
      broadcastTime: nowText(),
    };
    return ok(null);
  }

  const closeMatch = /^\/admin\/notification\/important\/(\d+)\/close$/.exec(path);
  if (method === "PATCH" && closeMatch) {
    const id = Number(closeMatch[1]);
    const index = importantNoticeRecords.findIndex((item) => item.id === id);
    if (index < 0) {
      return fail(404, 404, "通知不存在");
    }
    importantNoticeRecords[index] = { ...importantNoticeRecords[index], status: "CLOSED" };
    return ok(null);
  }

  return null;
}

function buildMockResponse(method: string, rawUrl: string, data: unknown): MockResponse {
  const path = normalizePath(rawUrl);

  const fridgeResponse = handleFridgeRequest(method, path, data);
  if (fridgeResponse) {
    return fridgeResponse;
  }

  const itemResponse = handleItemRequest(method, path, data);
  if (itemResponse) {
    return itemResponse;
  }

  const notificationResponse = handleNotificationRequest(method, path, data);
  if (notificationResponse) {
    return notificationResponse;
  }

  const userResponse = handleUserRequest(method, path, data);
  if (userResponse) {
    return userResponse;
  }

  const purchaseResponse = handlePurchaseRequest(method, path, data);
  if (purchaseResponse) {
    return purchaseResponse;
  }

  const aiResponse = handleAiRequest(method, path, data);
  if (aiResponse) {
    return aiResponse;
  }

  const adminResponse = handleAdminRequest(method, path, data);
  if (adminResponse) {
    return adminResponse;
  }

  if (method === "GET" && path === "/item/expiring/summary") {
    return ok(createMockExpiringSummary());
  }

  if (method === "POST" && path === "/auth/login") {
    return handleAuthLogin(data);
  }

  if (method === "POST" && path === "/auth/wechat/login") {
    const login = createMockLoginVO();
    return ok({ needBindAccount: false, bindTicket: null, bindTicketExpireTime: null, login });
  }

  if (method === "POST" && path === "/auth/wechat/bind-email/captcha") {
    return ok(null);
  }

  if (method === "POST" && (path === "/auth/wechat/bind-email" || path === "/auth/wechat/register")) {
    return ok(createMockLoginVO());
  }

  if (method === "POST" && path === "/activation-key/verify") {
    return ok(createMockLoginVO());
  }

  if (method === "GET" && path === "/daily-tip/today") {
    return ok({
      id: 1,
      type: "RIDDLE",
      typeLabel: "冰箱谜语",
      emoji: "🧊",
      title: "今日小贴士",
      content: "什么东西越冷越爱出来，越热越爱躲起来？",
      date: "2026-12-24",
      answer: "冰箱里的冰块",
    });
  }

  if (method === "GET" && path === "/system/build-time") {
    return ok("2026-12-18 10:00:00");
  }

  if (method === "GET" && path === "/system/public-config") {
    return ok({
      announcement: "<p>欢迎体验智鲜·引擎小程序，采购与成就模块已上线。</p>",
      adminEmail: "admin@example.com",
    });
  }

  if (method === "GET" && path === "/system/info") {
    return ok({
      systemName: "智鲜·引擎",
      systemVersion: "release 1.0.0",
      slogan: "智能管理冰箱食材，让新鲜触手可及",
      features: [
        { title: "冰箱管理", description: "轻松管理多台冰箱，实时掌握冰箱状态，让食材存储井然有序", icon: "icon-fridge-line" },
        { title: "物品分类", description: "自定义物品分类体系，支持多级分类，让食材归类更清晰", icon: "icon-label" },
        { title: "过期提醒", description: "智能识别食材保质期，及时提醒即将过期的食材，有效减少浪费", icon: "icon-notification" },
        { title: "数据统计", description: "可视化数据报表，直观了解食材消耗情况，助您科学管理家庭饮食", icon: "icon-chart-bar" },
      ],
      updates: [
        {
          version: "release 1.0.0",
          date: "2026-12-18",
          summary: "正式版本：架构重构完成，新增系统健康度与多项体验升级",
          changes: [
            "系统健康度页面上线：展示整体状态、健康评分与各组件状态",
            "项目完成前端 TypeScript 化、SpringDoc + Orval 接口契约化与整体架构重构",
            "采购助手体验升级：采购模板支持整页编辑与从方案另存为模板",
          ],
          isMajor: true,
        },
        {
          version: "release 0.5.0",
          date: "2026-6-24",
          summary: "重要更新：游戏化系统、采购助手与 AI 智能推荐全新上线",
          changes: [
            "游戏化系统正式上线：等级经验、徽章成就、连续冰鲜、新鲜度评分、月度报告",
            "采购助手全新上线：制定采购方案、管理采购任务、核对入库结算",
            "物品智能推荐：输入物品名称即可 AI 推荐分类、单位、存储位置与存放日期",
          ],
          isMajor: true,
        },
      ],
      about: [
        { label: "问题反馈", value: "https://github.com/YXandImmortal/fridge-butler/issues/", type: "url", icon: "icon-debug" },
        { label: "Github", value: "https://github.com/YXandImmortal/fridge-butler/", type: "url", icon: "icon-github" },
        { label: "版权所有", value: "© 2026 智鲜引擎团队 版权所有", type: "text", icon: "icon-attachment" },
        { label: "开源协议", value: "AGPL-3.0", type: "text", icon: "icon-script-text" },
      ],
    });
  }

  if (method === "GET" && path === "/gamification/badges") {
    return ok(createMockBadges());
  }

  if (method === "GET" && path === "/gamification/exp-log") {
    const payload = asRecord(data);
    const page = Math.max(1, Math.floor(Number(payload.page) || 1));
    const size = Math.max(1, Math.min(100, Math.floor(Number(payload.size) || 20)));
    const all = createMockExpLogs();
    const start = (page - 1) * size;
    return ok({ list: all.slice(start, start + size), total: all.length });
  }

  if (method === "GET" && path === "/gamification/overview") {
    return ok({
      level: {
        currentLevel: 3,
        title: "冰鲜达人",
        currentExp: 120,
        requiredExp: 200,
        totalExp: 620,
        icons: { snowman: 0, iceCream: 0, ice: 1, snowflake: 2 },
        progressPercent: 60,
        nextLevel: { level: 4, title: "保鲜高手", requiredExp: 300, icons: { snowman: 0, iceCream: 1, ice: 0, snowflake: 3 } },
      },
      streak: {
        currentStreak: 6,
        maxStreak: 12,
        protectRemaining: 2,
        protectTotal: 3,
        protectAutoEnabled: achievementSettings.autoStreakProtect === true,
        meltWarning: false,
      },
      badges: [
        { code: "first_item", name: "初出茅庐", iconClass: "icon-a-Number1Badge", description: "首次添加食材", unlocked: true, unlockedAt: "2026-12-01 10:00:00", expReward: 50, unlockConditionDesc: "添加第一个食材" },
        { code: "fridge_master", name: "冰箱达人", iconClass: "icon-a-AcademyAward", description: "管理冰箱数达到3个", unlocked: true, unlockedAt: "2026-12-10 09:20:00", expReward: 50, unlockConditionDesc: "管理3个冰箱" },
        { code: "first_purchase_plan", name: "采购新手", iconClass: "icon-a-MedallionAward1", description: "首次创建采购方案", unlocked: true, unlockedAt: "2026-12-20 18:40:00", expReward: 50, unlockConditionDesc: "首次创建采购方案" },
        { code: "security_expert", name: "安全达人", iconClass: "icon-a-AwardShield", description: "完成邮箱绑定", unlocked: false, expReward: 50, unlockConditionDesc: "绑定邮箱" },
      ],
      todayExp: 35,
      todayExpLimit: 150,
      freshnessScore: 82,
      scoreGrade: "A",
      freshnessDimensions: [
        { label: "新鲜度", score: 86 },
        { label: "过期控制", score: 78 },
        { label: "周转效率", score: 80 },
        { label: "空间利用", score: 84 },
      ],
      settings: { ...achievementSettings },
      expGained: 0,
      leveledUp: false,
      badgesUnlocked: [],
    });
  }

  if (method === "GET" && path === "/gamification/heatmap") {
    const payload = asRecord(data);
    const rawDays = Number(payload.days);
    const days = rawDays === 180 || rawDays === 365 ? rawDays : 90;
    return ok(createMockHeatmap(days));
  }

  if (method === "POST" && path === "/gamification/data-center/enter") {
    const today = nowText().slice(0, 10);
    const firstToday = dataCenterEnteredDate !== today;
    if (firstToday) {
      dataCenterEnteredDate = today;
    }
    return ok({
      expGained: firstToday ? 10 : 0,
      dailyExpToday: firstToday ? 45 : 35,
      dailyExpLimit: 150,
      leveledUp: false,
      currentLevel: 3,
      level: {
        currentLevel: 3,
        title: "冰鲜达人",
        currentExp: 120,
        requiredExp: 200,
        totalExp: 620,
        icons: { snowman: 0, iceCream: 0, ice: 1, snowflake: 2 },
        progressPercent: 60,
        nextLevel: { level: 4, title: "保鲜高手", requiredExp: 300, icons: { snowman: 0, iceCream: 1, ice: 0, snowflake: 3 } },
      },
      badgesUnlocked: [],
    });
  }

  if (method === "GET" && path === "/gamification/freshness-score") {
    return ok({
      score: 82,
      grade: "A",
      freshnessScore: 86,
      turnoverScore: 80,
      expiredControlScore: 78,
      capacityScore: 84,
    });
  }

  if (method === "GET" && path === "/gamification/settings") {
    return ok({ ...achievementSettings });
  }

  if (method === "POST" && path === "/gamification/settings/update") {
    const payload = asRecord(data);
    const panelHidden = typeof payload.panelHidden === "boolean" ? payload.panelHidden : undefined;
    const autoStreakProtect = typeof payload.autoStreakProtect === "boolean" ? payload.autoStreakProtect : undefined;
    const streakProtectNotify = typeof payload.streakProtectNotify === "boolean" ? payload.streakProtectNotify : undefined;
    if (panelHidden === undefined && autoStreakProtect === undefined && streakProtectNotify === undefined) {
      return fail(400, 400, "至少需要设置一项成就设置");
    }
    achievementSettings = {
      panelHidden: panelHidden ?? achievementSettings.panelHidden,
      autoStreakProtect: autoStreakProtect ?? achievementSettings.autoStreakProtect,
      streakProtectNotify: streakProtectNotify ?? achievementSettings.streakProtectNotify,
    };
    return ok(null);
  }

  if (method === "GET" && path === "/gamification/monthly-report") {
    const payload = asRecord(data);
    const yearMonth = typeof payload.yearMonth === "string" ? payload.yearMonth.trim() : "";
    if (!yearMonth) {
      return fail(400, 400, "年月不能为空");
    }
    const report = monthlyReportRecords.find((item) => item.yearMonth === yearMonth);
    return ok(report ? { ...report } : null);
  }

  if (method === "POST" && path === "/gamification/monthly-report/view") {
    const payload = asRecord(data);
    const yearMonth = typeof payload.yearMonth === "string" ? payload.yearMonth.trim() : "";
    if (!yearMonth) {
      return fail(400, 400, "年月不能为空");
    }
    const report = monthlyReportRecords.find((item) => item.yearMonth === yearMonth);
    const level = {
      currentLevel: 3,
      title: "冰鲜达人",
      currentExp: 120,
      requiredExp: 200,
      totalExp: 620,
      icons: { snowman: 0, iceCream: 0, ice: 1, snowflake: 2 },
      progressPercent: 60,
      nextLevel: { level: 4, title: "保鲜高手", requiredExp: 300, icons: { snowman: 0, iceCream: 1, ice: 0, snowflake: 3 } },
    };
    if (!report || report.viewed === true) {
      return ok({
        firstView: false,
        expGained: 0,
        dailyExpToday: 35,
        dailyExpLimit: 150,
        leveledUp: false,
        level,
        badgesUnlocked: [],
      });
    }
    report.viewed = true;
    report.expGained = 20;
    report.dailyExpToday = 55;
    return ok({
      firstView: true,
      expGained: 20,
      dailyExpToday: 55,
      dailyExpLimit: 150,
      leveledUp: false,
      level,
      badgesUnlocked: [],
    });
  }

  return fail(404, 404, `Mock 模式暂未覆盖接口：${method} ${path}`);
}

/**
 * 模拟一次请求，带少量延迟以展示加载态。
 */
export function mockRequest(options: MockRequestOptions): Promise<MockResponse> {
  const method = (options.method || "GET").toUpperCase();
  const response = buildMockResponse(method, options.url, options.data);
  return new Promise((resolve) => {
    setTimeout(() => resolve(response), 140);
  });
}
