import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import {
  deleteNotification,
  getNotificationSummary,
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from "../../services/notification";
import type { NotificationListQuery, NotificationVO } from "../../services/notification";

type StatusFilter = "all" | "unread" | "read";

interface NotificationCard {
  id: number;
  title: string;
  content: string;
  type: string;
  typeLabel: string;
  priority: number;
  priorityLabel: string;
  priorityClass: string;
  isUnread: boolean;
  status: string;
  actionType: string;
  actionPayload: Record<string, unknown>;
  createTime: string;
  hasAction: boolean;
  actionText: string;
}

interface NotificationPageData {
  loading: boolean;
  loadingMore: boolean;
  loaded: boolean;
  loadError: string;
  items: NotificationCard[];
  hasItems: boolean;
  hasMore: boolean;
  page: number;
  unreadCount: number;
  unreadText: string;
  statusFilter: StatusFilter;
  statusTabs: Array<{ label: string; value: StatusFilter }>;
  typeOptions: string[];
  typeCodes: string[];
  typeIndex: number;
  typeLabel: string;
  hasFilter: boolean;
  markingAllRead: boolean;
  deletingId: number;
}

const PAGE_SIZE = 20;
const NOTIFICATION_TAB_INDEX = 3;
const STATUS_TABS: Array<{ label: string; value: StatusFilter }> = [
  { label: "全部", value: "all" },
  { label: "未读", value: "unread" },
  { label: "已读", value: "read" },
];
const TYPE_OPTIONS = [
  { code: "", label: "全部类型" },
  { code: "IMPORTANT_NOTICE", label: "重要通知" },
  { code: "EXPIRED", label: "已过期" },
  { code: "EXPIRING_CRITICAL", label: "1天内过期" },
  { code: "EXPIRING_WARNING", label: "3天内过期" },
  { code: "EXPIRING_NOTICE", label: "7天内过期" },
  { code: "CAPACITY_WARNING", label: "容量预警" },
  { code: "BIND_EMAIL_REMINDER", label: "绑定邮箱提醒" },
  { code: "SYSTEM", label: "系统通知" },
];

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
    // TabBar 角标不可用时忽略
  }
}

function formatUnreadText(unreadCount: number): string {
  return unreadCount > 0 ? `有 ${unreadCount} 条未读消息` : "全部消息已读";
}

function resolveActionText(actionType: string): string {
  switch (actionType) {
    case "BIND_EMAIL":
      return "绑定邮箱";
    case "VIEW_FRIDGE":
      return "查看冰箱";
    case "VIEW_ITEM":
      return "查看物品";
    case "VIEW_GUIDE":
      return "查看指引";
    case "VIEW_MONTHLY_REPORT":
      return "查看月报";
    default:
      return "";
  }
}

function buildCard(notification: NotificationVO): NotificationCard {
  const priority = notification.priority ?? 0;
  const priorityLabel = priority >= 2 ? "紧急" : priority === 1 ? "提醒" : "";
  const priorityClass = priority >= 2 ? "priority-urgent" : priority === 1 ? "priority-warning" : "priority-normal";
  const actionType = notification.actionType && notification.actionType !== "NONE"
    ? notification.actionType
    : "";
  const actionText = resolveActionText(actionType);
  const payload = notification.actionPayload && typeof notification.actionPayload === "object"
    ? notification.actionPayload
    : {};
  return {
    id: notification.id ?? 0,
    title: notification.title || "未命名消息",
    content: notification.content || "",
    type: notification.type || "",
    typeLabel: notification.typeLabel || "消息",
    priority,
    priorityLabel,
    priorityClass,
    isUnread: notification.status !== "READ",
    status: notification.status || "UNREAD",
    actionType,
    actionPayload: payload as Record<string, unknown>,
    createTime: notification.createTime || "",
    hasAction: Boolean(actionText),
    actionText,
  };
}

Page({
  data: {
    loading: false,
    loadingMore: false,
    loaded: false,
    loadError: "",
    items: [],
    hasItems: false,
    hasMore: false,
    page: 1,
    unreadCount: 0,
    unreadText: "全部消息已读",
    statusFilter: "all",
    statusTabs: STATUS_TABS,
    typeOptions: TYPE_OPTIONS.map((item) => item.label),
    typeCodes: TYPE_OPTIONS.map((item) => item.code),
    typeIndex: 0,
    typeLabel: "全部类型",
    hasFilter: false,
    markingAllRead: false,
    deletingId: 0,
  } as NotificationPageData,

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

  buildQuery(page: number): NotificationListQuery {
    const query: NotificationListQuery = {
      page,
      size: PAGE_SIZE,
    };
    const typeCode = this.data.typeCodes[this.data.typeIndex];
    if (typeCode) {
      query.type = typeCode;
    }
    if (this.data.statusFilter === "unread") {
      query.status = 0;
    } else if (this.data.statusFilter === "read") {
      query.status = 1;
    }
    return query;
  },

  async loadList(reset: boolean) {
    if (!reset && this.data.loading) {
      return;
    }
    this.setData({ loading: true, loadError: "" });
    const results = await Promise.allSettled([
      listNotifications(this.buildQuery(1)),
      getNotificationSummary(),
    ]);
    for (const result of results) {
      if (result.status === "rejected" && handleAuthError(result.reason)) {
        this.setData({ loading: false });
        return;
      }
    }

    const [listResult, summaryResult] = results;
    if (listResult.status === "rejected") {
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(listResult.reason, "消息列表加载失败，请重试"),
      });
      return;
    }
    if (!Array.isArray(listResult.value)) {
      this.setData({ loading: false, loadError: "消息列表加载失败，请重试" });
      return;
    }

    const items = listResult.value.map(buildCard);
    const unreadCount = summaryResult.status === "fulfilled"
      && typeof summaryResult.value?.totalUnread === "number"
      ? summaryResult.value.totalUnread
      : this.data.unreadCount;
    updateUnreadBadge(unreadCount);
    this.setData({
      loading: false,
      loaded: true,
      loadError: "",
      items,
      hasItems: items.length > 0,
      hasMore: listResult.value.length >= PAGE_SIZE,
      page: 1,
      unreadCount,
      unreadText: formatUnreadText(unreadCount),
    });
  },

  async loadMore() {
    if (this.data.loading || this.data.loadingMore || !this.data.hasMore) {
      return;
    }
    const nextPage = this.data.page + 1;
    this.setData({ loadingMore: true });
    try {
      const result = await listNotifications(this.buildQuery(nextPage));
      const rawList = Array.isArray(result) ? result : [];
      const existingIds = new Set(this.data.items.map((item) => item.id));
      const moreCards = rawList.map(buildCard).filter((card) => !existingIds.has(card.id));
      const items = [...this.data.items, ...moreCards];
      this.setData({
        loadingMore: false,
        items,
        hasItems: items.length > 0,
        hasMore: rawList.length >= PAGE_SIZE,
        page: nextPage,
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

  applyFilterChange(statusFilter: StatusFilter, typeIndex: number) {
    const safeIndex = Math.max(0, Math.min(this.data.typeOptions.length - 1, typeIndex));
    this.setData({
      statusFilter,
      typeIndex: safeIndex,
      typeLabel: this.data.typeOptions[safeIndex] || "全部类型",
      hasFilter: statusFilter !== "all" || safeIndex > 0,
      items: [],
      hasItems: false,
      hasMore: false,
      loaded: false,
      page: 1,
    });
    void this.loadList(true);
  },

  handleStatusTab(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { status?: string };
    const status = dataset.status as StatusFilter;
    if (!status || status === this.data.statusFilter) {
      return;
    }
    this.applyFilterChange(status, this.data.typeIndex);
  },

  handleTypeChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.detail.value || 0);
    const typeIndex = Number.isFinite(index) ? index : 0;
    this.applyFilterChange(this.data.statusFilter, typeIndex);
  },

  handleClearFilters() {
    this.applyFilterChange("all", 0);
  },

  findCard(id: number): NotificationCard | undefined {
    return this.data.items.find((item) => item.id === id);
  },

  async handleTapNotification(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: number | string };
    const id = Number(dataset.id);
    const card = this.findCard(id);
    if (!card) {
      return;
    }
    if (card.isUnread) {
      try {
        await markNotificationRead(card.id);
        this.markCardRead(card.id);
      } catch (error) {
        if (handleAuthError(error)) {
          return;
        }
        wx.showToast({ title: this.resolveErrorMessage(error, "标记已读失败"), icon: "none" });
      }
    }
    this.executeAction(card);
  },

  markCardRead(id: number) {
    let changed = false;
    let items = this.data.items.map((item) => {
      if (item.id === id && item.isUnread) {
        changed = true;
        return { ...item, isUnread: false, status: "READ" };
      }
      return item;
    });
    if (!changed) {
      return;
    }
    if (this.data.statusFilter === "unread") {
      items = items.filter((item) => item.id !== id);
    }
    const unreadCount = Math.max(0, this.data.unreadCount - 1);
    updateUnreadBadge(unreadCount);
    this.setData({
      items,
      hasItems: items.length > 0,
      unreadCount,
      unreadText: formatUnreadText(unreadCount),
    });
  },

  executeAction(card: NotificationCard) {
    if (card.actionType === "VIEW_FRIDGE" || card.actionType === "VIEW_ITEM") {
      const rawFridgeId = card.actionPayload.fridgeId;
      const fridgeId = typeof rawFridgeId === "number" ? rawFridgeId : Number(rawFridgeId);
      if (Number.isFinite(fridgeId) && fridgeId > 0) {
        wx.navigateTo({
          url: "/pages/fridge/detail?id=" + fridgeId,
          fail: () => wx.switchTab({ url: "/pages/fridge/list" }),
        });
      } else {
        wx.switchTab({ url: "/pages/fridge/list" });
      }
      return;
    }
    if (card.actionType === "BIND_EMAIL") {
      wx.navigateTo({
        url: "/pages/user/email",
        fail: () => wx.switchTab({ url: "/pages/user/center" }),
      });
      return;
    }
    if (card.actionType === "VIEW_GUIDE") {
      wx.showToast({ title: "新手指引功能建设中", icon: "none" });
      return;
    }
    if (card.actionType === "VIEW_MONTHLY_REPORT") {
      wx.showToast({ title: "月度报告功能建设中", icon: "none" });
    }
  },

  handleDeleteNotification(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: number | string };
    const id = Number(dataset.id);
    const card = this.findCard(id);
    if (!card || this.data.deletingId) {
      return;
    }
    wx.showModal({
      title: "删除消息",
      content: "确定要删除这条消息吗？",
      confirmText: "删除",
      confirmColor: "#e05353",
      success: (res) => {
        if (res.confirm) {
          void this.executeDelete(card);
        }
      },
    });
  },

  async executeDelete(card: NotificationCard) {
    if (this.data.deletingId) {
      return;
    }
    this.setData({ deletingId: card.id });
    try {
      await deleteNotification(card.id);
      const items = this.data.items.filter((item) => item.id !== card.id);
      const unreadCount = card.isUnread ? Math.max(0, this.data.unreadCount - 1) : this.data.unreadCount;
      updateUnreadBadge(unreadCount);
      this.setData({
        deletingId: 0,
        items,
        hasItems: items.length > 0,
        unreadCount,
        unreadText: formatUnreadText(unreadCount),
      });
      wx.showToast({ title: "已删除", icon: "success" });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ deletingId: 0 });
        return;
      }
      this.setData({ deletingId: 0 });
      wx.showToast({ title: this.resolveErrorMessage(error, "删除失败，请重试"), icon: "none" });
    }
  },

  handleMarkAllRead() {
    if (this.data.markingAllRead || this.data.unreadCount <= 0) {
      return;
    }
    wx.showModal({
      title: "全部已读",
      content: "确定将所有未读消息标记为已读吗？",
      confirmText: "全部已读",
      confirmColor: "#1e88e5",
      success: (res) => {
        if (res.confirm) {
          void this.executeMarkAllRead();
        }
      },
    });
  },

  async executeMarkAllRead() {
    if (this.data.markingAllRead) {
      return;
    }
    this.setData({ markingAllRead: true });
    try {
      await markAllNotificationsRead();
      updateUnreadBadge(0);
      this.setData({
        markingAllRead: false,
        unreadCount: 0,
        unreadText: formatUnreadText(0),
        items: this.data.items.map((item) => ({ ...item, isUnread: false, status: "READ" })),
      });
      wx.showToast({ title: "已全部已读", icon: "success" });
      await this.loadList(true);
    } catch (error) {
      this.setData({ markingAllRead: false });
      if (handleAuthError(error)) {
        return;
      }
      wx.showToast({ title: this.resolveErrorMessage(error, "操作失败，请重试"), icon: "none" });
    }
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
