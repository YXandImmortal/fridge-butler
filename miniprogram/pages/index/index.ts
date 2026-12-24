import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { listMyFridges } from "../../services/fridge";
import type { FridgeVO } from "../../services/fridge";
import { getExpiringSummary } from "../../services/item";
import { getNotificationPoll } from "../../services/notification";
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
}

const NOTIFICATION_TAB_INDEX = 3;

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

    const [fridgeResult, expiringResult, pollResult] = results;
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

    const sortedFridges = [...fridgeList].sort(
      (left, right) => Number(Boolean(right.isDefault)) - Number(Boolean(left.isDefault)),
    );
    const fridges: FridgePreview[] = sortedFridges.slice(0, 3).map((fridge) => ({
      id: fridge.id ?? 0,
      name: fridge.fridgeName || "未命名冰箱",
      typeName: fridge.fridgeTypeName || "冰箱",
      itemCount: fridge.itemCount ?? 0,
      isDefault: fridge.isDefault === true,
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
