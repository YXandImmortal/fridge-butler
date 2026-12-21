import { API_BASE_URL, REQUEST_TIMEOUT_MS, TOKEN_STORAGE_KEY } from "../config/index";
import { isMockEnabled } from "../mock/mode";
import { mockRequest } from "../mock/request";

/** 支持的 HTTP 方法 */
export type HttpMethod = "GET" | "POST" | "PUT" | "PATCH" | "DELETE";

/** 后端统一响应结构 */
export interface ApiResponse<T = unknown> {
  code: number;
  message: string;
  data: T;
}

/** 请求配置 */
export interface RequestOptions {
  /** 请求路径（相对 API_BASE_URL）或完整 URL */
  url: string;
  /** HTTP 方法，默认 GET */
  method?: HttpMethod;
  /** 请求数据，GET 时会拼接到查询参数 */
  data?: unknown;
  /** 自定义请求头 */
  header?: Record<string, string>;
  /** 请求超时时间（毫秒） */
  timeout?: number;
  /** 是否携带本地 JWT，默认 true */
  withToken?: boolean;
}

/** 网络或业务错误 */
export class ApiError extends Error {
  /** 业务错误码；网络错误为 -1 */
  readonly code: number;
  /** HTTP 状态码；网络错误为 0 */
  readonly httpStatus: number;
  /** 错误响应附带的数据 */
  readonly data: unknown;

  constructor(code: number, message: string, httpStatus = 0, data: unknown = null) {
    super(message);
    this.name = "ApiError";
    this.code = code;
    this.httpStatus = httpStatus;
    this.data = data;
  }
}

/**
 * 读取本地保存的登录令牌。
 */
export function getToken(): string {
  const token = wx.getStorageSync(TOKEN_STORAGE_KEY);
  return typeof token === "string" ? token : "";
}

/**
 * 保存登录令牌。
 */
export function setToken(token: string): void {
  wx.setStorageSync(TOKEN_STORAGE_KEY, token);
}

/**
 * 清除本地登录令牌。
 */
export function clearToken(): void {
  wx.removeStorageSync(TOKEN_STORAGE_KEY);
}

/**
 * 发起统一请求，自动拼接 API 地址、携带 JWT，并解析后端 Result 结构。
 * <p>开发环境开启 Mock 走查模式时，请求由本地 Mock 路由响应，不访问真实后端。</p>
 *
 * @param options 请求配置
 * @returns 后端 Result.data
 */
export function request<T = unknown>(options: RequestOptions): Promise<T> {
  const {
    url,
    method = "GET",
    data,
    header = {},
    timeout = REQUEST_TIMEOUT_MS,
    withToken = true,
  } = options;

  if (isMockEnabled()) {
    return mockRequest({ url, method, data })
      .then((res) => resolveResponse<T>(res.statusCode, res.data))
      .catch((error) => {
        if (error instanceof ApiError) {
          throw error;
        }
        throw new ApiError(-1, "Mock 请求处理异常", 0);
      });
  }

  const requestHeader: Record<string, string> = {
    "Content-Type": "application/json",
    ...header,
  };
  if (withToken) {
    const token = getToken();
    if (token) {
      requestHeader.Authorization = `Bearer ${token}`;
    }
  }

  const requestUrl = /^https?:\/\//.test(url)
    ? url
    : `${API_BASE_URL}${url.startsWith("/") ? url : `/${url}`}`;

  return new Promise<T>((resolve, reject) => {
    wx.request({
      url: requestUrl,
      method: method as WechatMiniprogram.RequestOption["method"],
      data: data as WechatMiniprogram.RequestOption["data"],
      header: requestHeader,
      timeout,
      success: (res) => {
        try {
          resolve(resolveResponse<T>(res.statusCode, res.data));
        } catch (error) {
          reject(error);
        }
      },
      fail: (err) => {
        reject(new ApiError(-1, err.errMsg || "网络请求失败，请稍后重试", 0));
      },
    });
  });
}

function resolveResponse<T>(statusCode: number, rawData: unknown): T {
  const body = parseResponseBody<T>(rawData);
  if (statusCode >= 200 && statusCode < 300) {
    if (body && typeof body.code === "number") {
      if (body.code === 200) {
        return body.data as T;
      }
      throw new ApiError(body.code, body.message || "请求失败", statusCode, body.data);
    }
    return rawData as T;
  }

  const errorCode = body && typeof body.code === "number" ? body.code : statusCode;
  const errorMessage = body && typeof body.message === "string" && body.message
    ? body.message
    : `请求失败（HTTP ${statusCode}）`;
  throw new ApiError(errorCode, errorMessage, statusCode, body?.data);
}

function parseResponseBody<T>(data: unknown): Partial<ApiResponse<T>> | null {
  if (typeof data === "string") {
    try {
      return JSON.parse(data) as Partial<ApiResponse<T>>;
    } catch {
      return null;
    }
  }
  if (data && typeof data === "object") {
    return data as Partial<ApiResponse<T>>;
  }
  return null;
}

type RequestExtras = Omit<RequestOptions, "url" | "method" | "data">;

/**
 * 常用请求方法封装。
 */
export const http = {
  get<T = unknown>(url: string, data?: unknown, options?: RequestExtras): Promise<T> {
    return request<T>({ ...options, url, method: "GET", data });
  },
  post<T = unknown>(url: string, data?: unknown, options?: RequestExtras): Promise<T> {
    return request<T>({ ...options, url, method: "POST", data });
  },
  put<T = unknown>(url: string, data?: unknown, options?: RequestExtras): Promise<T> {
    return request<T>({ ...options, url, method: "PUT", data });
  },
  patch<T = unknown>(url: string, data?: unknown, options?: RequestExtras): Promise<T> {
    return request<T>({ ...options, url, method: "PATCH", data });
  },
  del<T = unknown>(url: string, data?: unknown, options?: RequestExtras): Promise<T> {
    return request<T>({ ...options, url, method: "DELETE", data });
  },
};
