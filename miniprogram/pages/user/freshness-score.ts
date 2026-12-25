import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getFreshnessScore } from "../../services/gamification";
import type { FreshnessScoreVO } from "../../services/gamification";

interface DimensionItem {
  key: string;
  label: string;
  weight: string;
  score: number;
  width: number;
}

interface GradeItem {
  grade: string;
  classKey: string;
  range: string;
  desc: string;
}

interface ScoreData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  refreshing: boolean;
  noData: boolean;
  scoreDisplay: string;
  scoreGrade: string;
  scoreGradeClass: string;
  scoreDesc: string;
  dimensions: DimensionItem[];
  grades: GradeItem[];
}

const SCORE_DESC: Record<string, string> = {
  S: "状态极佳，继续保持！",
  A: "表现优秀，还有提升空间",
  B: "状态良好，注意临期食材",
  C: "需要关注，建议整理冰箱",
  D: "状态较差，请尽快处理",
  "-": "暂无评分",
};

const DIMENSION_CONFIG: Array<{ key: "freshnessScore" | "turnoverScore" | "expiredControlScore" | "capacityScore"; label: string; weight: string }> = [
  { key: "freshnessScore", label: "新鲜度", weight: "40%" },
  { key: "turnoverScore", label: "周转效率", weight: "30%" },
  { key: "expiredControlScore", label: "过期控制", weight: "20%" },
  { key: "capacityScore", label: "空间利用", weight: "10%" },
];

const GRADES: GradeItem[] = [
  { grade: "S", classKey: "s", range: "90 分及以上", desc: "状态极佳" },
  { grade: "A", classKey: "a", range: "80 - 89 分", desc: "表现优秀" },
  { grade: "B", classKey: "b", range: "70 - 79 分", desc: "状态良好" },
  { grade: "C", classKey: "c", range: "60 - 69 分", desc: "需要关注" },
  { grade: "D", classKey: "d", range: "60 分以下", desc: "状态较差" },
];

function toDimensions(score: FreshnessScoreVO): DimensionItem[] {
  return DIMENSION_CONFIG.map((config) => {
    const value = Math.round(Number(score[config.key]) || 0);
    return {
      key: config.key,
      label: config.label,
      weight: config.weight,
      score: value,
      width: Math.max(0, Math.min(100, value)),
    };
  });
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    refreshing: false,
    noData: true,
    scoreDisplay: "--",
    scoreGrade: "-",
    scoreGradeClass: "none",
    scoreDesc: SCORE_DESC["-"],
    dimensions: [],
    grades: GRADES,
  } as ScoreData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadScore(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadScore(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadScore(false);
  },

  handleRefresh() {
    if (this.data.refreshing) {
      return;
    }
    void this.loadScore(false);
  },

  async loadScore(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "", refreshing: !fromPullDown });
    try {
      const score = await getFreshnessScore();
      this.applyScore(score);
      this.setData({ loading: false, loaded: true, loadError: "", refreshing: false });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false, refreshing: false });
        return;
      }
      this.setData({
        loading: false,
        refreshing: false,
        loadError: this.resolveErrorMessage(error, "保鲜评分加载失败，请重试"),
      });
    }
  },

  applyScore(score: FreshnessScoreVO) {
    const raw = Number(score.score);
    const rawGrade = (score.grade || "").trim().toUpperCase();
    const noData = raw === -1 || !rawGrade || rawGrade === "-";
    const grade = noData ? "-" : rawGrade;
    this.setData({
      noData,
      scoreDisplay: noData ? "--" : String(Math.round(raw)),
      scoreGrade: grade,
      scoreGradeClass: noData ? "none" : grade.toLowerCase(),
      scoreDesc: SCORE_DESC[grade] || "",
      dimensions: toDimensions(score),
    });
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
