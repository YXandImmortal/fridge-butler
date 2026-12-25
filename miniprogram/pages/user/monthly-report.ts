import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getMonthlyReport, viewMonthlyReport } from "../../services/gamification";
import type { BadgeVO, MonthlyReportVO } from "../../services/gamification";
import { showActionResult, showLevelUpModal } from "../../utils/expFeedback";

interface StatItem {
  key: string;
  label: string;
  value: string;
  unit: string;
  iconClass: string;
  tone: string;
}

interface BadgeItem {
  code: string;
  name: string;
  iconClass: string;
  expReward: string;
}

interface MonthlyReportData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  yearMonth: string;
  displayMonth: string;
  canGoPrev: boolean;
  canGoNext: boolean;
  hasReport: boolean;
  viewed: boolean;
  avgScoreText: string;
  scoreGrade: string;
  scoreGradeClass: string;
  maxScoreText: string;
  minScoreText: string;
  levelChangeText: string;
  stats: StatItem[];
  newBadges: BadgeItem[];
}

/** 最早可回溯的月份 */
const MIN_YEAR_MONTH = "2024-01";

/** 本会话内已结算过奖励的月份，避免重复调用结算接口 */
const settledMonths = new Set<string>();

function currentYearMonth(): string {
  const now = new Date();
  return String(now.getFullYear()) + "-" + String(now.getMonth() + 1).padStart(2, "0");
}

function shiftYearMonth(yearMonth: string, delta: number): string {
  const parts = yearMonth.split("-");
  const year = Number(parts[0]);
  const month = Number(parts[1]);
  if (!Number.isFinite(year) || !Number.isFinite(month)) {
    return currentYearMonth();
  }
  const date = new Date(year, month - 1 + delta, 1);
  return String(date.getFullYear()) + "-" + String(date.getMonth() + 1).padStart(2, "0");
}

function formatMonth(yearMonth: string): string {
  const parts = yearMonth.split("-");
  if (parts.length < 2) {
    return yearMonth;
  }
  return parts[0] + "年" + Number(parts[1]) + "月";
}

function toScoreGrade(score: number): string {
  if (score >= 90) {
    return "S";
  }
  if (score >= 80) {
    return "A";
  }
  if (score >= 70) {
    return "B";
  }
  if (score >= 60) {
    return "C";
  }
  return "D";
}

function formatAmount(value: unknown): string {
  const num = Number(value);
  if (!Number.isFinite(num)) {
    return "0";
  }
  return num.toFixed(1);
}

function toStats(report: MonthlyReportVO): StatItem[] {
  return [
    { key: "expired", label: "过期食材", value: String(Number(report.expiredCount) || 0), unit: "件", iconClass: "icon-warning-box", tone: "danger" },
    { key: "expiring", label: "临期食材", value: String(Number(report.expiringCount) || 0), unit: "件", iconClass: "icon-calendar-alert", tone: "warn" },
    { key: "wasted", label: "浪费金额估算", value: "¥" + formatAmount(report.wastedAmount), unit: "", iconClass: "icon-money", tone: "danger" },
    { key: "co2", label: "减少碳排放", value: formatAmount(report.co2Saved), unit: "kg", iconClass: "icon-leaf", tone: "eco" },
    { key: "added", label: "入库次数", value: String(Number(report.itemsAdded) || 0), unit: "次", iconClass: "icon-add-box", tone: "primary" },
    { key: "taken", label: "取出次数", value: String(Number(report.itemsTakenOut) || 0), unit: "次", iconClass: "icon-logout", tone: "primary" },
    { key: "streak", label: "本月最高连续", value: String(Number(report.streakMax) || 0), unit: "天", iconClass: "icon-calendar-month", tone: "primary" },
  ];
}

function toBadges(list?: BadgeVO[]): BadgeItem[] {
  return (list || []).map((badge, index) => ({
    code: badge.code || "badge-" + index,
    name: badge.name || "未命名徽章",
    iconClass: badge.iconClass || "icon-Medal",
    expReward: "+" + (Number(badge.expReward) || 0) + " EXP",
  }));
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    yearMonth: currentYearMonth(),
    displayMonth: "",
    canGoPrev: false,
    canGoNext: false,
    hasReport: false,
    viewed: false,
    avgScoreText: "--",
    scoreGrade: "-",
    scoreGradeClass: "none",
    maxScoreText: "--",
    minScoreText: "--",
    levelChangeText: "",
    stats: [],
    newBadges: [],
  } as MonthlyReportData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadReport(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadReport(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadReport(false);
  },

  handlePrevMonth() {
    if (!this.data.canGoPrev) {
      return;
    }
    this.switchMonth(shiftYearMonth(this.data.yearMonth, -1));
  },

  handleNextMonth() {
    if (!this.data.canGoNext) {
      return;
    }
    this.switchMonth(shiftYearMonth(this.data.yearMonth, 1));
  },

  switchMonth(yearMonth: string) {
    this.setData({ yearMonth });
    void this.loadReport(false);
  },

  async loadReport(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    const yearMonth = this.data.yearMonth;
    this.setData({
      loading: true,
      loadError: "",
      displayMonth: formatMonth(yearMonth),
      canGoPrev: yearMonth > MIN_YEAR_MONTH,
      canGoNext: yearMonth < currentYearMonth(),
    });
    try {
      const report = await getMonthlyReport(yearMonth);
      this.applyReport(report);
      this.setData({ loading: false, loaded: true, loadError: "" });
      if (report) {
        void this.settleView(yearMonth);
      }
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "月度报告加载失败，请重试"),
      });
    }
  },

  applyReport(report: MonthlyReportVO | null) {
    if (!report) {
      this.setData({
        hasReport: false,
        viewed: false,
        avgScoreText: "--",
        scoreGrade: "-",
        scoreGradeClass: "none",
        maxScoreText: "--",
        minScoreText: "--",
        levelChangeText: "",
        stats: [],
        newBadges: [],
      });
      return;
    }
    const avgScore = Number(report.avgScore) || 0;
    const grade = toScoreGrade(avgScore);
    const levelStart = Number(report.levelStart) || 0;
    const levelEnd = Number(report.levelEnd) || 0;
    let levelChangeText = "";
    if (levelStart > 0 && levelEnd > 0 && levelEnd !== levelStart) {
      levelChangeText = levelEnd > levelStart
        ? "本月等级提升至 Lv." + levelEnd
        : "本月等级由 Lv." + levelStart + " 变为 Lv." + levelEnd;
    }
    this.setData({
      hasReport: true,
      viewed: report.viewed === true,
      avgScoreText: String(avgScore),
      scoreGrade: grade,
      scoreGradeClass: grade.toLowerCase(),
      maxScoreText: String(Number(report.maxScore) || 0),
      minScoreText: String(Number(report.minScore) || 0),
      levelChangeText,
      stats: toStats(report),
      newBadges: toBadges(report.newBadges),
    });
  },

  /** 首次查看发放经验，同一月份本会话只结算一次 */
  async settleView(yearMonth: string) {
    if (settledMonths.has(yearMonth)) {
      return;
    }
    settledMonths.add(yearMonth);
    try {
      const reward = await viewMonthlyReport(yearMonth);
      if (!reward || reward.firstView !== true) {
        return;
      }
      this.setData({ viewed: true });
      const feedback = {
        expGained: reward.expGained,
        leveledUp: reward.leveledUp,
        currentLevel: reward.level ? reward.level.currentLevel : undefined,
        badgesUnlocked: reward.badgesUnlocked,
      };
      if (!showLevelUpModal(feedback)) {
        showActionResult(feedback, "首次查看");
      }
    } catch (error) {
      // 结算失败不打断阅读，下次进入该月份时重试
      settledMonths.delete(yearMonth);
    }
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
