import { http } from "./request";

/** 每日冰箱报告设置 */
export interface DailyReportSettingVO {
  enabled?: boolean;
}

/**
 * 查询当前用户的每日冰箱报告设置。
 */
export function getDailyReportSetting(): Promise<DailyReportSettingVO> {
  return http.get<DailyReportSettingVO>("/report/setting");
}

/**
 * 更新当前用户的每日冰箱报告设置。
 * @param enabled 是否开启每日冰箱报告邮件推送
 */
export function updateDailyReportSetting(enabled: boolean): Promise<void> {
  return http.put<void>("/report/setting", { enabled });
}
