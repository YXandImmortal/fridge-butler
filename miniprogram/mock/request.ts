import {
  createInitialFridgeRecords,
  createMockExpiringSummary,
  createMockLoginVO,
  createMockNotificationPoll,
  createMockUserInfo,
} from "./data";
import type { MockFridgeRecord } from "./data";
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

/**
 * 重置 Mock 冰箱数据为初始状态。
 */
export function resetMockData(): void {
  fridgeRecords = createInitialFridgeRecords();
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

  if (method === "GET" && path === "/item/expiring/summary") {
    return ok(createMockExpiringSummary());
  }

  if (method === "GET" && path === "/notification/poll") {
    return ok(createMockNotificationPoll());
  }

  if (method === "GET" && path === "/user/info") {
    return ok(createMockUserInfo());
  }

  if (
    (method === "POST" && (path === "/auth/wechat/login" || path === "/auth/wechat/bind-phone"))
    || (method === "POST" && path === "/activation-key/verify")
  ) {
    const login = createMockLoginVO();
    if (path === "/auth/wechat/login") {
      return ok({ needBindPhone: false, bindTicket: null, bindTicketExpireTime: null, login });
    }
    return ok(login);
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
