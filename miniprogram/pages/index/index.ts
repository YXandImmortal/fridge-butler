import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getDefaultFridge, listMyFridges } from "../../services/fridge";
import type { FridgeVO } from "../../services/fridge";
import { getExpiringSummary } from "../../services/item";
import { getNotificationPoll } from "../../services/notification";
import { getTodayTip } from "../../services/dailyTip";
import type { DailyTipVO } from "../../services/dailyTip";
import { getChatSessionMessages, listChatSessions } from "../../services/ai";
import { isMockEnabled } from "../../mock/mode";
import { getAvatarSrc } from "../../utils/avatars";
import { exitMockMode } from "../../mock/session";

interface FridgePreview {
  id: number;
  name: string;
  typeName: string;
  itemCount: number;
  isDefault: boolean;
}

interface HomePageData {
  greeting: string;
  username: string;
  avatarSrc: string;
  loading: boolean;
  loaded: boolean;
  loadError: string;
  partialError: boolean;
  fridgeCount: number;
  itemCount: number;
  expiringCount: number;
  expiredCount: number;
  totalExpiring: number;
  expiringAlert: boolean;
  expiringFoot: string;
  unreadCount: number;
  fridges: FridgePreview[];
  hasFridges: boolean;
  showNotice: boolean;
  noticeTitle: string;
  mockMode: boolean;
  tip: DailyTipVO | null;
  tipLoading: boolean;
  tipLoaded: boolean;
  tipExpanded: boolean;
  tipShowAnswer: boolean;
  tipEmoji: string;
  tipTitle: string;
  aiPreview: string;
  aiQuickQuestions: string[];
}

const NOTIFICATION_TAB_INDEX = 3;
const DAILY_TIP_CACHE_KEY = "daily-tip-cache";
const AI_GUIDE_TEXT = "问我冰箱里有什么、哪些快过期，或者让我推荐一道菜";
const AI_QUICK_QUESTIONS = ["我的冰箱里有什么", "临期提醒", "推荐一道菜"];
const AI_PREVIEW_MAX = 42;

function todayText(): string {
  const now = new Date();
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

function readTipCache(): DailyTipVO | null {
  try {
    const cached = wx.getStorageSync(DAILY_TIP_CACHE_KEY) as { date?: string; tip?: DailyTipVO } | "";
    if (cached && cached.date === todayText() && cached.tip) {
      return cached.tip;
    }
  } catch {
    // 缓存读取失败时按未缓存处理
  }
  return null;
}

function writeTipCache(tip: DailyTipVO): void {
  try {
    wx.setStorageSync(DAILY_TIP_CACHE_KEY, { date: todayText(), tip });
  } catch {
    // 缓存写入失败不影响展示
  }
}

function getGreeting(): string {
  const hour = new Date().getHours();
  if (hour < 5) {
    return "夜深了";
  }
  if (hour < 11) {
    return "早上好";
  }
  if (hour < 14) {
    return "中午好";
  }
  if (hour < 18) {
    return "下午好";
  }
  return "晚上好";
}

function updateUnreadBadge(unreadCount: number): void {
  try {
    if (unreadCount > 0) {
      wx.setTabBarBadge({
        index: NOTIFICATION_TAB_INDEX,
        text: unreadCount > 99 ? "99+" : String(unreadCount),
      });
    } else {
      wx.removeTabBarBadge({
        index: NOTIFICATION_TAB_INDEX,
        fail: () => undefined,
      });
    }
  } catch {
    // TabBar 角标不可用时忽略，不影响首页数据展示
  }
}

Page({
  data: {
    greeting: getGreeting(),
    username: "朋友",
    avatarSrc: getAvatarSrc(""),
    loading: false,
    loaded: false,
    loadError: "",
    partialError: false,
    fridgeCount: 0,
    itemCount: 0,
    expiringCount: 0,
    expiredCount: 0,
    totalExpiring: 0,
    expiringAlert: false,
    expiringFoot: "暂无临期过期",
    unreadCount: 0,
    fridges: [],
    hasFridges: false,
    showNotice: false,
    noticeTitle: "",
    mockMode: false,
    tip: null,
    tipLoading: false,
    tipLoaded: false,
    tipExpanded: false,
    tipShowAnswer: false,
    tipEmoji: "💡",
    tipTitle: "今日小贴士",
    aiPreview: AI_GUIDE_TEXT,
    aiQuickQuestions: AI_QUICK_QUESTIONS,
  } as HomePageData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    const username = session.user.username || "朋友";
    this.setData({
      greeting: getGreeting(),
      username,
      avatarSrc: getAvatarSrc(session.user.avatar),
      mockMode: isMockEnabled(),
    });
    void this.loadHomeData(false);
    void this.loadDailyTip();
    void this.loadAiPreview();
  },

  /** 读取最近一次 AI 回复作为卡片预览，失败时保持引导语 */
  async loadAiPreview() {
    try {
      const sessions = await listChatSessions();
      const latest = Array.isArray(sessions) ? sessions[0] : undefined;
      if (!latest || !latest.sessionId) {
        return;
      }
      const messages = await getChatSessionMessages(latest.sessionId);
      const list = Array.isArray(messages) ? messages : [];
      for (let index = list.length - 1; index >= 0; index--) {
        const message = list[index];
        if (message.role === "assistant" && message.content) {
          const text = message.content.trim();
          if (text) {
            this.setData({
              aiPreview: text.length > AI_PREVIEW_MAX ? text.slice(0, AI_PREVIEW_MAX) + "…" : text,
            });
          }
          return;
        }
      }
    } catch (error) {
      // 预览失败不影响首页其他内容
    }
  },

  handleOpenChat() {
    wx.navigateTo({ url: "/pages/ai/chat" });
  },

  handleQuickQuestion(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { text?: string };
    const text = dataset.text || "";
    wx.navigateTo({
      url: text
        ? "/pages/ai/chat?initialMessage=" + encodeURIComponent(text)
        : "/pages/ai/chat",
    });
  },

  async onPullDownRefresh() {
    try {
      await this.loadHomeData(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadHomeData(false);
  },

  async loadHomeData(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "", partialError: false });

    const results = await Promise.allSettled([
      listMyFridges(),
      getDefaultFridge(),
      getExpiringSummary(),
      getNotificationPoll(),
    ]);

    let authHandled = false;
    for (const result of results) {
      if (result.status === "rejected" && handleAuthError(result.reason)) {
        authHandled = true;
      }
    }
    if (authHandled) {
      this.setData({ loading: false });
      return;
    }

    const [fridgeResult, defaultResult, expiringResult, pollResult] = results;
    let failedCount = 0;

    let fridgeList: FridgeVO[] = [];
    if (fridgeResult.status === "fulfilled" && Array.isArray(fridgeResult.value)) {
      fridgeList = fridgeResult.value;
    } else {
      failedCount += 1;
    }

    let expiringCount = 0;
    let expiredCount = 0;
    let totalExpiring = 0;
    if (expiringResult.status === "fulfilled" && expiringResult.value) {
      expiringCount = expiringResult.value.expiringCount ?? 0;
      expiredCount = expiringResult.value.expiredCount ?? 0;
      totalExpiring = expiringResult.value.totalExpiring ?? 0;
    } else {
      failedCount += 1;
    }

    let unreadCount = 0;
    let noticeTitle = "";
    if (pollResult.status === "fulfilled" && pollResult.value) {
      unreadCount = pollResult.value.unreadCount ?? 0;
      noticeTitle = pollResult.value.latestImportantNotice?.title || "";
      updateUnreadBadge(unreadCount);
    } else {
      failedCount += 1;
    }

    const defaultId = defaultResult.status === "fulfilled" && defaultResult.value && defaultResult.value.id !== undefined
      ? defaultResult.value.id
      : undefined;
    const isDefaultFridge = (fridge: FridgeVO): boolean => (
      defaultId !== undefined ? fridge.id === defaultId : fridge.isDefault === true
    );
    const sortedFridges = [...fridgeList].sort(
      (left, right) => Number(isDefaultFridge(right)) - Number(isDefaultFridge(left)),
    );
    const fridges: FridgePreview[] = sortedFridges.slice(0, 3).map((fridge) => ({
      id: fridge.id ?? 0,
      name: fridge.fridgeName || "未命名冰箱",
      typeName: fridge.fridgeTypeName || "冰箱",
      itemCount: fridge.itemCount ?? 0,
      isDefault: isDefaultFridge(fridge),
    }));
    const itemCount = fridgeList.reduce(
      (sum, fridge) => sum + (typeof fridge.itemCount === "number" ? fridge.itemCount : 0),
      0,
    );

    const allFailed = failedCount === 3;
    this.setData({
      loading: false,
      loaded: !allFailed || this.data.loaded,
      loadError: allFailed ? "首页数据加载失败，请检查网络后重试" : "",
      partialError: failedCount > 0 && !allFailed,
      fridgeCount: fridgeList.length,
      itemCount,
      expiringCount,
      expiredCount,
      totalExpiring,
      expiringAlert: totalExpiring > 0,
      expiringFoot: totalExpiring > 0
        ? `临期 ${expiringCount} · 过期 ${expiredCount}`
        : "暂无临期过期",
      unreadCount,
      fridges,
      hasFridges: fridges.length > 0,
      showNotice: Boolean(noticeTitle),
      noticeTitle,
    });
  },

  async loadDailyTip() {
    const cached = readTipCache();
    if (cached) {
      this.applyTip(cached);
      return;
    }
    this.setData({ tipLoading: true });
    try {
      const tip = await getTodayTip();
      writeTipCache(tip);
      this.applyTip(tip);
    } catch {
      this.setData({ tipLoading: false, tipLoaded: false, tipEmoji: "💡", tipTitle: "今日小贴士" });
    }
  },

  applyTip(tip: DailyTipVO) {
    this.setData({
      tip,
      tipLoading: false,
      tipLoaded: true,
      tipShowAnswer: false,
      tipEmoji: tip.emoji || "💡",
      tipTitle: tip.title || "今日小贴士",
    });
  },

  handleToggleTip() {
    this.setData({ tipExpanded: !this.data.tipExpanded });
  },

  handleShowAnswer() {
    this.setData({ tipShowAnswer: true });
  },

  handleViewFridges() {
    wx.switchTab({ url: "/pages/fridge/list" });
  },

  handleOpenFridge(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: number | string };
    const id = Number(dataset.id);
    if (!id) {
      wx.switchTab({ url: "/pages/fridge/list" });
      return;
    }
    wx.navigateTo({ url: `/pages/fridge/detail?id=${id}` });
  },

  handleNoticeTap() {
    wx.switchTab({ url: "/pages/notification/list" });
  },

  handleMockExit() {
    if (!this.data.mockMode) {
      return;
    }
    wx.showModal({
      title: "Mock 走查模式",
      content: "是否退出 Mock 模式并返回登录页？",
      confirmText: "退出",
      confirmColor: "#e05353",
      success: (res) => {
        if (res.confirm) {
          exitMockMode();
          wx.reLaunch({ url: "/pages/login/login" });
        }
      },
    });
  },
});
