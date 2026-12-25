import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getCapacityStats, listMyFridges } from "../../services/fridge";
import type { CapacityStatsVO, FridgeVO } from "../../services/fridge";
import {
  getRecent30DaysAddStats,
  getRecent30DaysTakeOutStats,
  searchItems,
} from "../../services/item";
import type { DailyStatisticsVO, ItemVO } from "../../services/item";
import { enterDataCenter } from "../../services/gamification";
import { showActionResult, showLevelUpModal } from "../../utils/expFeedback";

interface BarItem {
  key: string;
  name: string;
  value: number;
  percent: number;
  tone: string;
}

interface ShelfBar {
  key: string;
  name: string;
  value: number;
  height: number;
}

interface GaugeItem {
  key: string;
  name: string;
  rate: number;
  rateText: string;
  width: number;
  warning: boolean;
  itemCount: number;
  capacityText: string;
}

interface ExpiringRow {
  key: string;
  name: string;
  fridgeName: string;
  label: string;
  tone: string;
  remainingText: string;
}

interface DataCenterData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  fridgeCount: number;
  totalItems: number;
  capacityRateText: string;
  expiringCount: number;
  fridgeBars: BarItem[];
  categoryBars: BarItem[];
  freshnessBars: BarItem[];
  shelfBars: ShelfBar[];
  gauges: GaugeItem[];
  expiringRows: ExpiringRow[];
  hasExpiringRows: boolean;
  trendEmpty: boolean;
}

interface FreshnessStatus {
  label: string;
  tone: string;
  remainingDays: number | null;
}

interface TrendCanvasContext {
  scale(x: number, y: number): void;
  clearRect(x: number, y: number, width: number, height: number): void;
  beginPath(): void;
  moveTo(x: number, y: number): void;
  lineTo(x: number, y: number): void;
  stroke(): void;
  fillText(text: string, x: number, y: number): void;
  strokeStyle: string;
  fillStyle: string;
  lineWidth: number;
  font: string;
}

interface TrendCanvasNode {
  width: number;
  height: number;
  getContext(type: "2d"): TrendCanvasContext | null;
}

const SHELF_RANGES: Array<{ name: string; min: number; max: number }> = [
  { name: "已过期", min: -Infinity, max: 0 },
  { name: "1~3天", min: 1, max: 3 },
  { name: "4~7天", min: 4, max: 7 },
  { name: "8~15天", min: 8, max: 15 },
  { name: "16~30天", min: 16, max: 30 },
  { name: ">30天", min: 31, max: Infinity },
];

const FRESHNESS_TONES: Record<string, string> = {
  新鲜: "success",
  一般: "primary",
  临期: "warning",
  已过期: "danger",
  长保质期: "info",
};

function parseDate(text: string): Date {
  return new Date(text.replace(/-/g, "/"));
}

function dateText(date: Date): string {
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return date.getFullYear() + "-" + month + "-" + day;
}

/** 物品新鲜度状态（与 Web 端 data-analysis.ts 保持一致） */
function getFreshnessStatus(item: ItemVO): FreshnessStatus {
  const shelfLifeDays = typeof item.shelfLifeDays === "number" ? item.shelfLifeDays : 0;
  if (shelfLifeDays > 30) {
    return { label: "长保质期", tone: "info", remainingDays: null };
  }
  if (!item.productionDate || !shelfLifeDays) {
    return { label: "-", tone: "info", remainingDays: null };
  }
  const productionDate = parseDate(item.productionDate);
  const diffDays = Math.floor((Date.now() - productionDate.getTime()) / 86400000);
  const remainingDays = shelfLifeDays - diffDays;
  const ratio = (remainingDays / shelfLifeDays) * 100;
  if (ratio <= 0) {
    return { label: "已过期", tone: "danger", remainingDays };
  }
  if (ratio < 20) {
    return { label: "临期", tone: "warning", remainingDays };
  }
  if (ratio < 50) {
    return { label: "一般", tone: "primary", remainingDays };
  }
  return { label: "新鲜", tone: "success", remainingDays };
}

function toBars(entries: Array<{ name: string; value: number }>, tone: string): BarItem[] {
  const max = entries.reduce((peak, entry) => Math.max(peak, entry.value), 0);
  return entries.map((entry, index) => ({
    key: entry.name + "-" + index,
    name: entry.name,
    value: entry.value,
    percent: max > 0 ? Math.round((entry.value / max) * 100) : 0,
    tone,
  }));
}

function toShelfBars(items: ItemVO[]): ShelfBar[] {
  const counts = SHELF_RANGES.map((range) => ({ ...range, value: 0 }));
  for (const item of items) {
    const status = getFreshnessStatus(item);
    if (status.remainingDays === null) {
      if (typeof item.shelfLifeDays === "number" && item.shelfLifeDays > 30) {
        const longRange = counts.find((entry) => entry.name === ">30天");
        if (longRange) {
          longRange.value += 1;
        }
      }
      continue;
    }
    const range = counts.find((entry) => (
      status.remainingDays !== null
      && status.remainingDays >= entry.min
      && status.remainingDays <= entry.max
    ));
    if (range) {
      range.value += 1;
    }
  }
  const max = counts.reduce((peak, entry) => Math.max(peak, entry.value), 0);
  return counts.map((entry) => ({
    key: entry.name,
    name: entry.name,
    value: entry.value,
    height: max > 0 ? Math.round((entry.value / max) * 100) : 0,
  }));
}

function toExpiringRows(items: ItemVO[], fridges: FridgeVO[]): ExpiringRow[] {
  const fridgeMap = new Map<number, string>();
  for (const fridge of fridges) {
    if (typeof fridge.id === "number") {
      fridgeMap.set(fridge.id, fridge.fridgeName || "未命名冰箱");
    }
  }
  return items
    .map((item, index) => {
      const status = getFreshnessStatus(item);
      return {
        key: String(item.id ?? index),
        name: item.itemName || "未命名物品",
        fridgeName: typeof item.fridgeId === "number" ? fridgeMap.get(item.fridgeId) || "未知冰箱" : "未知冰箱",
        label: status.label,
        tone: status.tone,
        remainingDays: status.remainingDays,
      };
    })
    .filter((row) => row.label === "临期" || row.label === "已过期")
    .sort((left, right) => (left.remainingDays ?? 0) - (right.remainingDays ?? 0))
    .map((row) => ({
      key: row.key,
      name: row.name,
      fridgeName: row.fridgeName,
      label: row.label,
      tone: row.tone,
      remainingText: row.remainingDays === null
        ? ""
        : row.remainingDays <= 0
          ? "已过期 " + Math.abs(row.remainingDays) + " 天"
          : "剩余 " + row.remainingDays + " 天",
    }));
}

function buildTrend(
  addStats: DailyStatisticsVO[],
  takeOutStats: DailyStatisticsVO[],
  items: ItemVO[],
): { dates: string[]; inbound: number[]; takeOut: number[] } {
  const addMap = new Map<string, number>();
  for (const entry of addStats) {
    if (entry.date) {
      addMap.set(entry.date, Number(entry.count) || 0);
    }
  }
  const takeOutMap = new Map<string, number>();
  for (const entry of takeOutStats) {
    if (entry.date) {
      takeOutMap.set(entry.date, Number(entry.count) || 0);
    }
  }

  let dates: string[] = [];
  if (addStats.length > 0) {
    dates = addStats.map((entry) => entry.date || "");
  } else {
    const now = new Date();
    for (let offset = 29; offset >= 0; offset--) {
      dates.push(dateText(new Date(now.getFullYear(), now.getMonth(), now.getDate() - offset)));
    }
  }

  const inbound = dates.map((date) => {
    if (addStats.length > 0) {
      return addMap.get(date) || 0;
    }
    return items.filter((item) => item.storedDate === date).length;
  });
  const takeOut = dates.map((date) => takeOutMap.get(date) || 0);
  return { dates, inbound, takeOut };
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    fridgeCount: 0,
    totalItems: 0,
    capacityRateText: "--",
    expiringCount: 0,
    fridgeBars: [],
    categoryBars: [],
    freshnessBars: [],
    shelfBars: [],
    gauges: [],
    expiringRows: [],
    hasExpiringRows: false,
    trendEmpty: true,
  } as DataCenterData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadData(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadData(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadData(false);
  },

  async loadData(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "" });

    const results = await Promise.allSettled([
      listMyFridges(),
      searchItems({}),
      getRecent30DaysTakeOutStats(),
      getRecent30DaysAddStats(),
      getCapacityStats(),
    ]);
    for (const result of results) {
      if (result.status === "rejected" && handleAuthError(result.reason)) {
        this.setData({ loading: false });
        return;
      }
    }

    const [fridgeResult, itemResult, takeOutResult, addResult, capacityResult] = results;
    const fridges: FridgeVO[] = fridgeResult.status === "fulfilled" && Array.isArray(fridgeResult.value)
      ? fridgeResult.value
      : [];
    const items: ItemVO[] = itemResult.status === "fulfilled" && Array.isArray(itemResult.value)
      ? itemResult.value
      : [];
    const takeOutStats: DailyStatisticsVO[] = takeOutResult.status === "fulfilled" && Array.isArray(takeOutResult.value)
      ? takeOutResult.value
      : [];
    const addStats: DailyStatisticsVO[] = addResult.status === "fulfilled" && Array.isArray(addResult.value)
      ? addResult.value
      : [];
    const capacity: CapacityStatsVO = capacityResult.status === "fulfilled" && capacityResult.value
      ? capacityResult.value
      : {};

    if (!fridges.length && !items.length && fridgeResult.status === "rejected" && itemResult.status === "rejected") {
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(fridgeResult.reason, "数据中心加载失败，请重试"),
      });
      return;
    }

    const fridgeEntries = fridges.map((fridge) => ({
      name: fridge.fridgeName || "未命名冰箱",
      value: fridge.itemCount ?? 0,
    }));
    const categoryMap = new Map<string, number>();
    for (const item of items) {
      const key = item.categoryName || "未分类";
      categoryMap.set(key, (categoryMap.get(key) || 0) + 1);
    }
    const categoryEntries = Array.from(categoryMap.entries())
      .map(([name, value]) => ({ name, value }))
      .sort((left, right) => right.value - left.value);

    const freshnessMap = new Map<string, number>();
    for (const item of items) {
      const status = getFreshnessStatus(item);
      if (status.label === "-") {
        continue;
      }
      freshnessMap.set(status.label, (freshnessMap.get(status.label) || 0) + 1);
    }
    const freshnessEntries = Array.from(freshnessMap.entries())
      .map(([name, value]) => ({ name, value, tone: FRESHNESS_TONES[name] || "primary" }))
      .sort((left, right) => right.value - left.value);

    const expiringRows = toExpiringRows(items, fridges);
    const trend = buildTrend(addStats, takeOutStats, items);
    const trendEmpty = trend.inbound.every((value) => value === 0) && trend.takeOut.every((value) => value === 0);

    const gauges: GaugeItem[] = (capacity.fridgeRates || []).map((rate, index) => {
      const value = typeof rate.rate === "number" ? Math.max(0, Math.min(100, rate.rate)) : 0;
      return {
        key: String(rate.fridgeId ?? index),
        name: rate.fridgeName || "未命名冰箱",
        rate: value,
        rateText: typeof rate.rate === "number" ? value + "%" : "暂无统计",
        width: typeof rate.rate === "number" ? value : 0,
        warning: value >= 80,
        itemCount: rate.itemCount ?? 0,
        capacityText: typeof rate.totalCapacity === "number" ? rate.totalCapacity + " L" : "未设置容量",
      };
    });

    this.setData({
      loading: false,
      loaded: true,
      loadError: "",
      fridgeCount: fridges.length,
      totalItems: items.length,
      capacityRateText: typeof capacity.avgRate === "number" ? capacity.avgRate + "%" : "--",
      expiringCount: expiringRows.length,
      fridgeBars: toBars(fridgeEntries, "primary"),
      categoryBars: toBars(categoryEntries, "primary"),
      freshnessBars: freshnessEntries.map((entry, index) => {
        const max = freshnessEntries.reduce((peak, item) => Math.max(peak, item.value), 0);
        return {
          key: entry.name + "-" + index,
          name: entry.name,
          value: entry.value,
          percent: max > 0 ? Math.round((entry.value / max) * 100) : 0,
          tone: entry.tone,
        };
      }),
      shelfBars: toShelfBars(items),
      gauges,
      expiringRows,
      hasExpiringRows: expiringRows.length > 0,
      trendEmpty,
    });

    if (!trendEmpty) {
      setTimeout(() => {
        this.drawTrend(trend.dates, trend.inbound, trend.takeOut);
      }, 60);
    }

    void this.settleEnter();
  },

  /** 进入数据中心后结算经验与徽章，失败不阻断浏览 */
  async settleEnter() {
    try {
      const result = await enterDataCenter();
      const feedback = {
        expGained: result.expGained,
        leveledUp: result.leveledUp,
        currentLevel: result.level ? result.level.currentLevel : result.currentLevel,
        badgesUnlocked: result.badgesUnlocked,
      };
      if (showLevelUpModal(feedback)) {
        return;
      }
      const hasReward = (result.expGained || 0) > 0 || (result.badgesUnlocked || []).length > 0;
      if (hasReward) {
        showActionResult(feedback, "查看数据中心");
      }
    } catch (error) {
      // 结算失败时保持页面可用
    }
  },

  drawTrend(dates: string[], inbound: number[], takeOut: number[]) {
    wx.createSelectorQuery()
      .in(this)
      .select("#trendCanvas")
      .fields({ node: true, size: true })
      .exec((result: unknown) => {
        const list = Array.isArray(result) ? result : [];
        const info = list[0] as { node?: TrendCanvasNode; width?: number; height?: number } | undefined;
        const canvas = info ? info.node : undefined;
        const width = info && typeof info.width === "number" ? info.width : 0;
        const height = info && typeof info.height === "number" ? info.height : 0;
        if (!canvas || !width || !height) {
          return;
        }
        const ctx = canvas.getContext("2d");
        if (!ctx) {
          return;
        }

        const dpr = wx.getSystemInfoSync().pixelRatio || 2;
        canvas.width = width * dpr;
        canvas.height = height * dpr;
        ctx.scale(dpr, dpr);
        ctx.clearRect(0, 0, width, height);

        const paddingLeft = 8;
        const paddingRight = 8;
        const paddingTop = 12;
        const paddingBottom = 22;
        const plotWidth = width - paddingLeft - paddingRight;
        const plotHeight = height - paddingTop - paddingBottom;
        const maxValue = Math.max(1, ...inbound, ...takeOut);

        ctx.strokeStyle = "rgba(0, 0, 0, 0.06)";
        ctx.lineWidth = 1;
        for (let step = 0; step <= 2; step++) {
          const y = paddingTop + (plotHeight / 2) * step;
          ctx.beginPath();
          ctx.moveTo(paddingLeft, y);
          ctx.lineTo(paddingLeft + plotWidth, y);
          ctx.stroke();
        }

        const drawSeries = (values: number[], color: string) => {
          if (!values.length) {
            return;
          }
          ctx.strokeStyle = color;
          ctx.lineWidth = 2;
          ctx.beginPath();
          values.forEach((value, index) => {
            const x = paddingLeft + (values.length === 1
              ? plotWidth / 2
              : (plotWidth * index) / (values.length - 1));
            const y = paddingTop + plotHeight - (value / maxValue) * plotHeight;
            if (index === 0) {
              ctx.moveTo(x, y);
            } else {
              ctx.lineTo(x, y);
            }
          });
          ctx.stroke();
        };

        drawSeries(inbound, "#64B5F6");
        drawSeries(takeOut, "#FFB74D");

        if (dates.length > 0) {
          ctx.fillStyle = "#718096";
          ctx.font = "10px sans-serif";
          ctx.fillText(dates[0].slice(5), paddingLeft, height - 6);
          ctx.fillText(dates[Math.floor(dates.length / 2)].slice(5), paddingLeft + plotWidth / 2 - 16, height - 6);
          ctx.fillText(dates[dates.length - 1].slice(5), paddingLeft + plotWidth - 32, height - 6);
        }
      });
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
