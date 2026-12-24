import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { listBadges } from "../../services/gamification";
import type { BadgeVO } from "../../services/gamification";
import { formatDateTime } from "../../utils/date";

interface BadgeItem {
  code: string;
  name: string;
  iconClass: string;
  desc: string;
  expReward: number;
  unlocked: boolean;
  timeText: string;
}

interface BadgesData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  items: BadgeItem[];
  totalCount: number;
  unlockedCount: number;
  unlockedPercent: number;
}

function toItem(badge: BadgeVO, index: number): BadgeItem {
  const unlocked = badge.unlocked === true;
  const desc = unlocked
    ? (badge.description || "").trim()
    : (badge.unlockConditionDesc || badge.description || "").trim();
  return {
    code: badge.code || `badge-${index}`,
    name: badge.name || "未命名徽章",
    iconClass: badge.iconClass || "icon-star",
    desc: desc || (unlocked ? "已解锁" : "暂未解锁"),
    expReward: Number(badge.expReward) || 0,
    unlocked,
    timeText: formatDateTime(badge.unlockedAt).slice(0, 10),
  };
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    items: [],
    totalCount: 0,
    unlockedCount: 0,
    unlockedPercent: 0,
  } as BadgesData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadBadges(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadBadges(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadBadges(false);
  },

  async loadBadges(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "" });
    try {
      const list = await listBadges();
      const items = (Array.isArray(list) ? list : []).map(toItem);
      items.sort((left, right) => {
        if (left.unlocked !== right.unlocked) {
          return left.unlocked ? -1 : 1;
        }
        if (left.unlocked) {
          return right.timeText.localeCompare(left.timeText);
        }
        return left.code.localeCompare(right.code);
      });
      const unlockedCount = items.filter((item) => item.unlocked).length;
      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        items,
        totalCount: items.length,
        unlockedCount,
        unlockedPercent: items.length > 0 ? Math.round((unlockedCount / items.length) * 100) : 0,
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "徽章加载失败，请重试"),
      });
    }
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
