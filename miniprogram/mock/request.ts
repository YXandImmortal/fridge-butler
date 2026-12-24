import {
  createInitialFridgeRecords,
  createInitialItemRecords,
  createInitialNotificationRecords,
  createMockExpiringSummary,
  createMockItemCategories,
  createMockItemUnits,
  createMockLoginVO,
  createMockUserInfo,
} from "./data";
import type { MockFridgeRecord } from "./data";
import type { ItemVO } from "../services/item";
import type { NotificationVO } from "../services/notification";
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
let mockUserInfo = createMockUserInfo();

/**
 * 重置 Mock 冰箱、物品、消息与用户数据为初始状态。
 */
export function resetMockData(): void {
  fridgeRecords = createInitialFridgeRecords();
  itemRecords = createInitialItemRecords();
  notificationRecords = createInitialNotificationRecords();
  mockUserInfo = createMockUserInfo();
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

function handleItemRequest(method: string, path: string, data: unknown): MockResponse | null {
  if (method === "GET" && path === "/item/category/list") {
    return ok(createMockItemCategories());
  }

  if (method === "GET" && path === "/item/unit/list") {
    return ok(createMockItemUnits());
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
    const categories = createMockItemCategories();
    const units = createMockItemUnits();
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
    const categories = createMockItemCategories();
    const units = createMockItemUnits();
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

  if (method === "GET" && path === "/item/expiring/summary") {
    return ok(createMockExpiringSummary());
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
