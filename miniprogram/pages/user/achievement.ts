import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getAchievementOverview } from "../../services/gamification";
import type {
  BadgeVO,
  FreshnessDimensionVO,
  LevelIconsVO,
  UserAchievementOverviewVO,
} from "../../services/gamification";

interface LevelIconItem {
  key: string;
  iconClass: string;
  countArray: number[];
}

interface DimensionItem {
  label: string;
  score: number;
  width: number;
}

interface BadgeItem {
  code: string;
  name: string;
  iconClass: string;
}

interface AchievementData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  level: {
    currentLevel: number;
    title: string;
    currentExp: number;
    requiredExp: number;
    totalExp: number;
  };
  levelIcons: LevelIconItem[];
  expPercent: number;
  todayExp: number;
  todayExpLimit: number;
  todayFull: boolean;
  nextLevelText: string;
  streak: {
    currentStreak: number;
    maxStreak: number;
    protectRemaining: number;
    protectTotal: number;
    protectAutoEnabled: boolean;
    meltWarning: boolean;
  };
  scoreDisplay: string;
  scoreGrade: string;
  scoreGradeClass: string;
  scoreDesc: string;
  scoreNoData: boolean;
  dimensions: DimensionItem[];
  recentBadges: BadgeItem[];
  badgeCount: number;
  unlockedCount: number;
}

const LEVEL_ICON_CONFIG: Array<{ key: keyof LevelIconsVO; iconClass: string }> = [
  { key: "snowman", iconClass: "icon-level-snowman" },
  { key: "iceCream", iconClass: "icon-level-ice-cream" },
  { key: "ice", iconClass: "icon-level-ice" },
  { key: "snowflake", iconClass: "icon-level-snowflakes" },
];

const SCORE_DESC: Record<string, string> = {
  S: "状态极佳，继续保持！",
  A: "表现优秀，还有提升空间",
  B: "状态良好，注意临期食材",
  C: "需要关注，建议整理冰箱",
  D: "状态较差，请尽快处理",
  "-": "暂无评分",
};

function toLevelIcons(icons?: LevelIconsVO): LevelIconItem[] {
  const result: LevelIconItem[] = [];
  for (const config of LEVEL_ICON_CONFIG) {
    const raw = icons ? icons[config.key] : undefined;
    const count = Math.max(0, Math.floor(Number(raw) || 0));
    if (count <= 0) {
      continue;
    }
    result.push({
      key: config.key,
      iconClass: config.iconClass,
      countArray: Array.from({ length: count }, (_, index) => index),
    });
  }
  return result;
}

function toDimensions(list?: FreshnessDimensionVO[]): DimensionItem[] {
  return (list || [])
    .map((item) => {
      const score = Number(item.score) || 0;
      return {
        label: item.label || "",
        score,
        width: Math.max(0, Math.min(100, score)),
      };
    })
    .filter((item) => item.label.length > 0);
}

function toRecentBadges(list?: BadgeVO[]): BadgeItem[] {
  return (list || [])
    .filter((badge) => badge.unlocked === true)
    .slice()
    .sort((left, right) => (right.unlockedAt || "").localeCompare(left.unlockedAt || ""))
    .slice(0, 6)
    .map((badge, index) => ({
      code: badge.code || `badge-${index}`,
      name: badge.name || "未命名徽章",
      iconClass: badge.iconClass || "",
    }));
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    level: { currentLevel: 1, title: "", currentExp: 0, requiredExp: 0, totalExp: 0 },
    levelIcons: [],
    expPercent: 0,
    todayExp: 0,
    todayExpLimit: 0,
    todayFull: false,
    nextLevelText: "",
    streak: {
      currentStreak: 0,
      maxStreak: 0,
      protectRemaining: 0,
      protectTotal: 0,
      protectAutoEnabled: false,
      meltWarning: false,
    },
    scoreDisplay: "--",
    scoreGrade: "",
    scoreGradeClass: "none",
    scoreDesc: SCORE_DESC["-"],
    scoreNoData: true,
    dimensions: [],
    recentBadges: [],
    badgeCount: 0,
    unlockedCount: 0,
  } as AchievementData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadOverview(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadOverview(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadOverview(false);
  },

  async loadOverview(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "" });
    try {
      const overview = await getAchievementOverview();
      this.applyOverview(overview);
      this.setData({ loading: false, loaded: true, loadError: "" });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "成就信息加载失败，请重试"),
      });
    }
  },

  applyOverview(overview: UserAchievementOverviewVO) {
    const level = overview.level || {};
    const streak = overview.streak || {};
    const currentExp = Number(level.currentExp) || 0;
    const requiredExp = Number(level.requiredExp) || 0;
    const expPercent = requiredExp > 0
      ? Math.max(0, Math.min(100, Math.round((currentExp / requiredExp) * 100)))
      : 0;
    const todayExp = Number(overview.todayExp) || 0;
    const todayExpLimit = Number(overview.todayExpLimit) || 0;

    const next = level.nextLevel;
    const nextLevelText = next && next.level !== undefined
      ? `距离 Lv.${next.level} ${next.title || ""} 还差 ${Math.max(0, (Number(next.requiredExp) || 0) - currentExp)} EXP`
      : "";

    const score = Number(overview.freshnessScore);
    const rawGrade = (overview.scoreGrade || "").trim().toUpperCase();
    const scoreNoData = score === -1 || !rawGrade || rawGrade === "-";
    const scoreGrade = scoreNoData ? "-" : rawGrade;

    this.setData({
      level: {
        currentLevel: Number(level.currentLevel) || 1,
        title: level.title || "",
        currentExp,
        requiredExp,
        totalExp: Number(level.totalExp) || 0,
      },
      levelIcons: toLevelIcons(level.icons),
      expPercent,
      todayExp,
      todayExpLimit,
      todayFull: todayExpLimit > 0 && todayExp >= todayExpLimit,
      nextLevelText,
      streak: {
        currentStreak: Number(streak.currentStreak) || 0,
        maxStreak: Number(streak.maxStreak) || 0,
        protectRemaining: Number(streak.protectRemaining) || 0,
        protectTotal: Number(streak.protectTotal) || 0,
        protectAutoEnabled: streak.protectAutoEnabled === true,
        meltWarning: streak.meltWarning === true,
      },
      scoreDisplay: scoreNoData ? "--" : String(Math.round(score)),
      scoreGrade,
      scoreGradeClass: scoreNoData ? "none" : scoreGrade.toLowerCase(),
      scoreDesc: SCORE_DESC[scoreGrade] || "",
      scoreNoData,
      dimensions: toDimensions(overview.freshnessDimensions),
      recentBadges: toRecentBadges(overview.badges),
      badgeCount: (overview.badges || []).length,
      unlockedCount: (overview.badges || []).filter((badge) => badge.unlocked === true).length,
    });
  },

  handleOpenBadges() {
    wx.navigateTo({ url: "/pages/user/badges" });
  },

  handleOpenExpLog() {
    wx.navigateTo({ url: "/pages/user/exp-log" });
  },

  handleOpenMonthlyReport() {
    wx.navigateTo({ url: "/pages/user/monthly-report" });
  },

  handleOpenSettings() {
    wx.navigateTo({ url: "/pages/user/achievement-settings" });
  },

  handleOpenScore() {
    wx.navigateTo({ url: "/pages/user/freshness-score" });
  },

  handleOpenHeatmap() {
    wx.navigateTo({ url: "/pages/user/heatmap" });
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
