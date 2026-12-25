import {
  broadcastImportantNotice,
  closeImportantNotice,
  listImportantNotices,
  rebroadcastImportantNotice,
} from "../../services/admin";
import type { ImportantNoticeVO } from "../../services/admin";
import { getLoginSession } from "../../services/session";
import { handleAuthError } from "../../services/auth-guard";

interface NoticeItem {
  id: number;
  title: string;
  contentPreview: string;
  priorityText: string;
  status: string;
  statusClass: string;
  statusText: string;
  broadcastCount: number;
  timeText: string;
}

interface AdminNoticesData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  notices: NoticeItem[];
  page: number;
  total: number;
  hasMore: boolean;
  loadingMore: boolean;
  composeVisible: boolean;
  composeTitle: string;
  composeContent: string;
  composeError: string;
  submitting: boolean;
  actingId: number;
}

const PAGE_SIZE = 10;

const PRIORITY_TEXT: Record<number, string> = {
  0: "普通",
  1: "警告",
  2: "紧急",
};

function buildItem(notice: ImportantNoticeVO): NoticeItem {
  const content = (notice.content || "").trim();
  const status = notice.status || "";
  return {
    id: Number(notice.id) || 0,
    title: notice.title || "未命名通知",
    contentPreview: content.length > 120 ? `${content.slice(0, 120)}…` : content,
    priorityText: PRIORITY_TEXT[Number(notice.priority) || 0] || "普通",
    status,
    statusClass: status === "ACTIVE" ? "up" : "disabled",
    statusText: status === "ACTIVE" ? "广播中" : "已关闭",
    broadcastCount: Number(notice.broadcastCount) || 0,
    timeText: notice.broadcastTime || notice.createTime || "",
  };
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    notices: [] as NoticeItem[],
    page: 1,
    total: 0,
    hasMore: false,
    loadingMore: false,
    composeVisible: false,
    composeTitle: "",
    composeContent: "",
    composeError: "",
    submitting: false,
    actingId: 0,
  } as AdminNoticesData,

  onShow() {
    if (!this.ensureAdmin()) {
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

  ensureAdmin(): boolean {
    const session = getLoginSession();
    if (!session || session.user.roleCode !== "SUPER_ADMIN") {
      wx.reLaunch({ url: "/pages/admin/login" });
      return false;
    }
    if (session.user.requirePasswordChange === true) {
      wx.reLaunch({ url: "/pages/admin/login" });
      return false;
    }
    return true;
  },

  async loadList(reset: boolean) {
    if (this.data.loading || this.data.loadingMore) {
      return;
    }
    const page = reset ? 1 : this.data.page + 1;
    this.setData(reset ? { loading: true, loadError: "" } : { loadingMore: true });
    try {
      const result = await listImportantNotices(page, PAGE_SIZE);
      const list = (result.list || []).map(buildItem);
      const total = Number(result.total) || 0;
      const notices = reset ? list : [...this.data.notices, ...list];
      this.setData({
        loading: false,
        loadingMore: false,
        loaded: true,
        loadError: "",
        notices,
        page,
        total,
        hasMore: notices.length < total,
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false, loadingMore: false });
        return;
      }
      this.setData({
        loading: false,
        loadingMore: false,
        loadError: this.resolveErrorMessage(error, "通知列表加载失败，请重试"),
      });
    }
  },

  handleRetry() {
    void this.loadList(true);
  },

  handleLoadMore() {
    void this.loadList(false);
  },

  handleOpenCompose() {
    this.setData({
      composeVisible: true,
      composeTitle: "",
      composeContent: "",
      composeError: "",
    });
  },

  handleCloseCompose() {
    if (this.data.submitting) {
      return;
    }
    this.setData({ composeVisible: false });
  },

  handleTitleInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ composeTitle: event.detail.value || "", composeError: "" });
  },

  handleContentInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ composeContent: event.detail.value || "", composeError: "" });
  },

  async handleSubmitCompose() {
    if (this.data.submitting) {
      return;
    }
    const title = this.data.composeTitle.trim();
    const content = this.data.composeContent.trim();
    if (!title) {
      this.setData({ composeError: "请输入通知标题" });
      return;
    }
    if (!content) {
      this.setData({ composeError: "请输入通知内容" });
      return;
    }

    const preview = content.length > 60 ? `${content.slice(0, 60)}…` : content;
    const confirmed = await this.confirmAction(
      "确认广播",
      `将向全体用户推送「${title}」\n${preview}`,
      "确认广播",
    );
    if (!confirmed) {
      return;
    }

    this.setData({ submitting: true, composeError: "" });
    try {
      await broadcastImportantNotice(title, content);
      this.setData({ submitting: false, composeVisible: false });
      wx.showToast({ title: "已广播", icon: "success", duration: 1200 });
      await this.loadList(true);
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ submitting: false });
        return;
      }
      this.setData({
        submitting: false,
        composeError: this.resolveErrorMessage(error, "广播失败，请重试"),
      });
    }
  },

  async handleRebroadcast(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const id = Number(event.currentTarget.dataset.id) || 0;
    if (!id || this.data.actingId) {
      return;
    }
    const confirmed = await this.confirmAction("重新广播", "将向全体用户再次推送这条通知。", "重新广播");
    if (!confirmed) {
      return;
    }
    await this.runAction(id, () => rebroadcastImportantNotice(id), "已重新广播");
  },

  async handleClose(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const id = Number(event.currentTarget.dataset.id) || 0;
    if (!id || this.data.actingId) {
      return;
    }
    const confirmed = await this.confirmAction(
      "关闭广播",
      "关闭后新注册用户不再收到这条通知，已收到的用户不受影响。",
      "关闭广播",
    );
    if (!confirmed) {
      return;
    }
    await this.runAction(id, () => closeImportantNotice(id), "已关闭广播");
  },

  async runAction(id: number, action: () => Promise<void>, successText: string) {
    this.setData({ actingId: id });
    try {
      await action();
      wx.showToast({ title: successText, icon: "success", duration: 1200 });
      await this.loadList(true);
    } catch (error) {
      if (!handleAuthError(error)) {
        wx.showToast({ title: this.resolveErrorMessage(error, "操作失败，请重试"), icon: "none" });
      }
    } finally {
      this.setData({ actingId: 0 });
    }
  },

  confirmAction(title: string, content: string, confirmText: string): Promise<boolean> {
    return new Promise((resolve) => {
      wx.showModal({
        title,
        content,
        confirmText,
        cancelText: "取消",
        success: (res) => resolve(res.confirm === true),
        fail: () => resolve(false),
      });
    });
  },

  noop() {},

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
