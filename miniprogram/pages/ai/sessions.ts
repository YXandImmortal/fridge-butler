import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { deleteChatSession, listChatSessions } from "../../services/ai";
import type { AIChatSessionVO } from "../../services/ai";
import { formatDateTime } from "../../utils/date";

interface SessionItem {
  sessionId: string;
  title: string;
  timeText: string;
}

interface SessionsData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  sessions: SessionItem[];
  hasSessions: boolean;
}

interface OpenerEventChannel {
  emit(name: string, data: unknown): void;
}

function toItem(session: AIChatSessionVO): SessionItem {
  return {
    sessionId: session.sessionId || "",
    title: session.title || "未命名会话",
    timeText: formatDateTime(session.lastActiveTime),
  };
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    sessions: [],
    hasSessions: false,
  } as SessionsData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadSessions();
  },

  handleRetry() {
    void this.loadSessions();
  },

  async loadSessions() {
    this.setData({ loading: true, loadError: "" });
    try {
      const list = await listChatSessions();
      const sessions = (Array.isArray(list) ? list : [])
        .map(toItem)
        .filter((item) => item.sessionId.length > 0);
      this.setData({
        loading: false,
        loaded: true,
        sessions,
        hasSessions: sessions.length > 0,
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "会话列表加载失败，请重试"),
      });
    }
  },

  handleSelect(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: string };
    const sessionId = dataset.id || "";
    if (!sessionId) {
      return;
    }
    this.emitSelection(sessionId);
  },

  handleCreate() {
    this.emitSelection("");
  },

  /** 把选中的会话回传给对话页；没有打开者时直接跳转对话页 */
  emitSelection(sessionId: string) {
    const channel = (this as unknown as { getOpenerEventChannel?: () => OpenerEventChannel })
      .getOpenerEventChannel?.();
    if (channel) {
      channel.emit("selectSession", { sessionId });
    }
    wx.navigateBack({
      fail: () => {
        wx.redirectTo({
          url: sessionId
            ? "/pages/ai/chat?sessionId=" + encodeURIComponent(sessionId)
            : "/pages/ai/chat",
        });
      },
    });
  },

  handleDelete(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: string; title?: string };
    const sessionId = dataset.id || "";
    if (!sessionId) {
      return;
    }
    wx.showModal({
      title: "删除会话",
      content: "确定要删除会话「" + (dataset.title || "") + "」吗？",
      confirmText: "删除",
      confirmColor: "#e05353",
      success: (res) => {
        if (res.confirm) {
          void this.runDelete(sessionId);
        }
      },
    });
  },

  async runDelete(sessionId: string) {
    try {
      await deleteChatSession(sessionId);
      wx.showToast({ title: "已删除", icon: "success", duration: 1000 });
      await this.loadSessions();
    } catch (error) {
      if (handleAuthError(error)) {
        return;
      }
      wx.showToast({ title: this.resolveErrorMessage(error, "删除失败，请重试"), icon: "none" });
    }
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
