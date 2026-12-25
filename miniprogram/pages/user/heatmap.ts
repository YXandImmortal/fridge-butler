import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getHeatmap } from "../../services/gamification";
import type { HeatmapDayVO } from "../../services/gamification";

interface HeatmapCell {
  id: string;
  date: string;
  score: number;
  grade: string;
  gradeClass: string;
  hasData: boolean;
  hasExpired: boolean;
  isPadding: boolean;
}

interface MonthLabel {
  key: string;
  label: string;
  left: number;
}

interface DayOption {
  days: number;
  label: string;
}

interface HeatmapData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  days: number;
  dayOptions: DayOption[];
  weekdayLabels: string[];
  cells: HeatmapCell[];
  gridWidth: number;
  monthLabels: MonthLabel[];
  hasData: boolean;
  avgScoreText: string;
  dataDays: number;
  expiredDays: number;
  selected: HeatmapCell | null;
}

/** 单元格尺寸与间距（rpx），与 WXSS 保持一致 */
const CELL_SIZE = 28;
const CELL_GAP = 6;
const CELL_PITCH = CELL_SIZE + CELL_GAP;

const WEEKDAY_LABELS = ["一", "二", "三", "四", "五", "六", "日"];
const DAY_OPTIONS: DayOption[] = [
  { days: 90, label: "近 90 天" },
  { days: 180, label: "近 180 天" },
  { days: 365, label: "近 1 年" },
];

function parseDate(text: string): Date {
  return new Date(text.replace(/-/g, "/"));
}

/** 按周一对齐补空白，再按日期升序填充单元格 */
function buildGrid(list: HeatmapDayVO[]): { cells: HeatmapCell[]; monthLabels: MonthLabel[]; weeks: number } {
  const sorted = list
    .filter((item) => typeof item.date === "string" && item.date.length > 0)
    .slice()
    .sort((left, right) => (left.date || "").localeCompare(right.date || ""));

  const cells: HeatmapCell[] = [];
  const monthLabels: MonthLabel[] = [];

  if (sorted.length > 0) {
    const firstDate = parseDate(sorted[0].date as string);
    const startDay = firstDate.getDay() || 7;
    for (let index = 0; index < startDay - 1; index++) {
      cells.push({
        id: "padding-" + index,
        date: "",
        score: -1,
        grade: "-",
        gradeClass: "empty",
        hasData: false,
        hasExpired: false,
        isPadding: true,
      });
    }
  }

  let lastMonth = "";
  for (const item of sorted) {
    const date = item.date as string;
    const score = typeof item.score === "number" ? item.score : -1;
    const rawGrade = (item.grade || "").trim().toUpperCase();
    const hasData = score >= 0 && rawGrade.length > 0 && rawGrade !== "-";
    const cellIndex = cells.length;
    cells.push({
      id: date,
      date,
      score,
      grade: hasData ? rawGrade : "-",
      gradeClass: hasData ? rawGrade.toLowerCase() : "empty",
      hasData,
      hasExpired: item.hasExpired === true,
      isPadding: false,
    });

    const monthKey = date.slice(0, 7);
    if (monthKey !== lastMonth) {
      lastMonth = monthKey;
      monthLabels.push({
        key: monthKey,
        label: Number(date.slice(5, 7)) + "月",
        left: Math.floor(cellIndex / 7) * CELL_PITCH,
      });
    }
  }

  return { cells, monthLabels, weeks: Math.ceil(cells.length / 7) };
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    days: 90,
    dayOptions: DAY_OPTIONS,
    weekdayLabels: WEEKDAY_LABELS,
    cells: [],
    gridWidth: 0,
    monthLabels: [],
    hasData: false,
    avgScoreText: "--",
    dataDays: 0,
    expiredDays: 0,
    selected: null,
  } as HeatmapData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadHeatmap(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadHeatmap(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadHeatmap(false);
  },

  handleDaysChange(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { days?: number | string };
    const days = Number(dataset.days);
    if (!Number.isFinite(days) || days === this.data.days) {
      return;
    }
    this.setData({ days });
    void this.loadHeatmap(false);
  },

  async loadHeatmap(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "" });
    try {
      const list = await getHeatmap(this.data.days);
      const { cells, monthLabels, weeks } = buildGrid(Array.isArray(list) ? list : []);
      const dataCells = cells.filter((cell) => cell.hasData);
      const avg = dataCells.length > 0
        ? Math.round(dataCells.reduce((sum, cell) => sum + cell.score, 0) / dataCells.length)
        : null;
      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        cells,
        monthLabels,
        gridWidth: weeks > 0 ? weeks * CELL_PITCH - CELL_GAP : 0,
        hasData: dataCells.length > 0,
        avgScoreText: avg === null ? "--" : String(avg),
        dataDays: dataCells.length,
        expiredDays: cells.filter((cell) => cell.hasExpired).length,
        selected: null,
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "热力图加载失败，请重试"),
      });
    }
  },

  handleSelectCell(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: string };
    const id = typeof dataset.id === "string" ? dataset.id : "";
    if (!id) {
      return;
    }
    const cell = this.data.cells.find((item) => item.id === id);
    if (!cell || cell.isPadding) {
      return;
    }
    this.setData({ selected: cell });
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
