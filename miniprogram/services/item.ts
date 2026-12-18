import { http } from "./request";

/** 临期与过期物品统计摘要 */
export interface ExpiringSummaryVO {
  expiringCount?: number;
  expiredCount?: number;
  totalExpiring?: number;
}

/**
 * 查询当前用户的临期/过期物品统计。
 */
export function getExpiringSummary(): Promise<ExpiringSummaryVO> {
  return http.get<ExpiringSummaryVO>("/item/expiring/summary");
}
