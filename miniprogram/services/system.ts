import { http } from "./request";

/** 功能特性 */
export interface FeatureVO {
  title?: string;
  description?: string;
  icon?: string;
}

/** 更新日志 */
export interface UpdateLogVO {
  version?: string;
  date?: string;
  summary?: string;
  changes?: string[];
  isMajor?: boolean;
}

/** 关于项 */
export interface AboutItemVO {
  label?: string;
  value?: string;
  /** url / email / text */
  type?: string;
  icon?: string;
}

/** 系统信息 */
export interface SystemInfoVO {
  systemName?: string;
  systemVersion?: string;
  slogan?: string;
  features?: FeatureVO[];
  updates?: UpdateLogVO[];
  about?: AboutItemVO[];
}

/** 公开配置 */
export interface PublicConfigVO {
  /** 公告，内容为 HTML */
  announcement?: string;
  adminEmail?: string;
}

/**
 * 查询系统信息（名称、版本、标语、功能特性、更新日志、关于项）。
 */
export function getSystemInfo(): Promise<SystemInfoVO> {
  return http.get<SystemInfoVO>("/system/info");
}

/**
 * 查询后端构建时间。
 */
export function getBuildTime(): Promise<string> {
  return http.get<string>("/system/build-time");
}

/**
 * 查询公开配置（公告、管理员邮箱）。
 */
export function getPublicConfig(): Promise<PublicConfigVO> {
  return http.get<PublicConfigVO>("/system/public-config");
}
