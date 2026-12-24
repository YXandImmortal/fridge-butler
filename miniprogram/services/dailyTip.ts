import { http } from "./request";

/** 每日小贴士 */
export interface DailyTipVO {
  id?: number;
  /** FACT / TIP / JOKE / RIDDLE */
  type?: string;
  typeLabel?: string;
  emoji?: string;
  title?: string;
  content?: string;
  date?: string;
  /** 谜语类小贴士的答案 */
  answer?: string;
}

/**
 * 查询今日小贴士（公开接口，无需登录）。
 */
export function getTodayTip(): Promise<DailyTipVO> {
  return http.get<DailyTipVO>("/daily-tip/today");
}
