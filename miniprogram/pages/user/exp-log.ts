import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getExpLog } from "../../services/gamification";
import type { ExpLogVO } from "../../services/gamification";
import { formatDateTime } from "../../utils/date";

interface LogItem {
  id: number;
  actionLabel: string;
  actionDesc: string;
  iconClass: string;
  expGained: number;
  expBalance: number;
  timeText: string;
}

interface ExpLogData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  loadingMore: boolean;
  hasMore: boolean;
  page: number;
  items: LogItem[];
}

const PAGE_SIZE = 20;

const ACTION_LABELS: Record<string, string> = {
  LOGIN: "每日登录",
  NO_EXPIRE: "今日无过期",
  CONSUME_EXPIRING: "消耗临期食材",
  ADD_ITEM: "添加食材",
  ORGANIZE: "整理冰箱",
  VIEW_DATA_CENTER: "查看数据中心",
  AI_CHAT: "与 AI 对话",
  BADGE: "获得徽章",
  STREAK_BONUS: "冰鲜连续加成",
  SCORE_BREAKTHROUGH: "评分突破",
  MONTHLY_REPORT: "查看月度报告",
  BIND_EMAIL: "绑定邮箱",
  GUIDE: "完成新手指引",
  SHARE: "分享成就卡片",
};

const ACTION_ICONS: Record<string, string> = {
  LOGIN: "icon-login",
  NO_EXPIRE: "icon-calendar-check",
  CONSUME_EXPIRING: "icon-logout",
  ADD_ITEM: "icon-add-box",
  ORGANIZE: "icon-inbox-all",
  VIEW_DATA_CENTER: "icon-chart-bar",
  AI_CHAT: "icon-chat",
  BADGE: "icon-a-GuaranteeBadge",
  STREAK_BONUS: "icon-level-ice",
  SCORE_BREAKTHROUGH: "icon-trending",
  MONTHLY_REPORT: "icon-calendar-month",
  BIND_EMAIL: "icon-mail",
  GUIDE: "icon-teach",
  SHARE: "icon-external-link",
};

function todayText(): string {
  const now = new Date();
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

function formatLogTime(value?: string): string {
  const text = formatDateTime(value);
  if (!text) {
    return "";
  }
  if (text.slice(0, 10) === todayText()) {
    return `今天 ${text.slice(11)}`;
  }
  return text;
}

function toItem(log: ExpLogVO, index: number): LogItem {
  const actionType = log.actionType || "";
  const actionLabel = ACTION_LABELS[actionType] || log.actionDesc || actionType || "获得经验";
  const rawDesc = (log.actionDesc || "").trim();
  return {
    id: log.id ?? index,
    actionLabel,
    actionDesc: rawDesc && rawDesc !== actionLabel ? rawDesc : "",
    iconClass: ACTION_ICONS[actionType] || "icon-star",
    expGained: Number(log.expGained) || 0,
    expBalance: Number(log.expBalance) || 0,
    timeText: formatLogTime(log.createdAt),
  };
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    loadingMore: false,
    hasMore: false,
    page: 1,
    items: [],
  } as ExpLogData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadList(true);
  },

  async onPullDownRefresh() {
    try {
      await this.loadList(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  onReachBottom() {
    void this.loadMore();
  },

  handleRetry() {
    void this.loadList(true);
  },

  async loadList(reset: boolean) {
    if (!reset && this.data.loading) {
      return;
    }
    this.setData({ loading: true, loadError: "" });
    try {
      const result = await getExpLog(1, PAGE_SIZE);
      const rawList = Array.isArray(result?.list) ? result.list : [];
      const items = rawList.map(toItem);
      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        items,
        page: 1,
        hasMore: rawList.length >= PAGE_SIZE,
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "经验记录加载失败，请重试"),
      });
    }
  },

  async loadMore() {
    if (this.data.loading || this.data.loadingMore || !this.data.hasMore) {
      return;
    }
    const nextPage = this.data.page + 1;
    this.setData({ loadingMore: true });
    try {
      const result = await getExpLog(nextPage, PAGE_SIZE);
      const rawList = Array.isArray(result?.list) ? result.list : [];
      const existingIds = new Set(this.data.items.map((item) => item.id));
      const moreItems = rawList.map(toItem).filter((item) => !existingIds.has(item.id));
      this.setData({
        loadingMore: false,
        items: [...this.data.items, ...moreItems],
        page: nextPage,
        hasMore: rawList.length >= PAGE_SIZE,
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loadingMore: false });
        return;
      }
      this.setData({ loadingMore: false });
      wx.showToast({ title: this.resolveErrorMessage(error, "加载失败，请重试"), icon: "none" });
    }
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
