/**
 * 带经验结算信息的响应（物品新增 / 取出、冰箱创建、采购结算等）。
 */
export interface ExpFeedbackResult {
  expGained?: number;
  leveledUp?: boolean;
  currentLevel?: number;
  badgesUnlocked?: Array<{ name?: string }>;
}

function readBadgeNames(result?: ExpFeedbackResult | null): string[] {
  return (result?.badgesUnlocked || [])
    .map((badge) => (badge?.name || "").trim())
    .filter((name) => name.length > 0);
}

/**
 * 升级时弹出提示，返回是否弹出了弹窗。
 */
export function showLevelUpModal(result?: ExpFeedbackResult | null): boolean {
  if (!result || result.leveledUp !== true) {
    return false;
  }
  const lines = [`恭喜升级到 Lv.${result.currentLevel ?? ""}`];
  if (typeof result.expGained === "number" && result.expGained > 0) {
    lines.push(`本次获得经验 +${result.expGained}`);
  }
  const names = readBadgeNames(result);
  if (names.length > 0) {
    lines.push(`解锁徽章：${names.join("、")}`);
  }
  wx.showModal({
    title: "升级啦",
    content: lines.join("\n"),
    showCancel: false,
    confirmText: "太棒了",
  });
  return true;
}

/**
 * 操作成功后的统一提示：基础文案 + 经验 / 徽章；升级时改用弹窗。
 */
export function showActionResult(result: ExpFeedbackResult | null | undefined, baseTitle: string): void {
  if (showLevelUpModal(result)) {
    return;
  }
  const exp = typeof result?.expGained === "number" ? result.expGained : 0;
  const names = readBadgeNames(result);
  const parts = [baseTitle];
  if (exp > 0) {
    parts.push(`经验 +${exp}`);
  }
  if (names.length > 0) {
    parts.push(`解锁徽章：${names.join("、")}`);
  }
  const hasExtra = parts.length > 1;
  wx.showToast({
    title: parts.join(" · "),
    icon: hasExtra ? "none" : "success",
    duration: hasExtra ? 2000 : 1200,
  });
}
