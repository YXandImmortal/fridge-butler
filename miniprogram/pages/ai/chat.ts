import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getChatSessionMessages, sendChatMessage } from "../../services/ai";
import type { AIChatAttachment, AIChatDataVO, AIChatMessageVO } from "../../services/ai";
import { listMyFridges } from "../../services/fridge";
import { searchItems } from "../../services/item";
import { markdownToHtml } from "../../utils/markdown";
import { showActionResult, showLevelUpModal } from "../../utils/expFeedback";

interface AttachmentChip {
  key: string;
  type: string;
  id: number;
  name: string;
  fridgeId?: number;
  fridgeName?: string;
}

interface PickerRow {
  key: string;
  id: number;
  name: string;
  meta: string;
  fridgeId?: number;
  selected: boolean;
}

interface ChatMessage {
  id: string;
  role: string;
  content: string;
  html: string;
  messageType: string;
  data: Record<string, unknown> | null;
  attachments: AttachmentChip[];
  failed: boolean;
}

interface ChatData {
  loadingHistory: boolean;
  sending: boolean;
  sessionId: string;
  messages: ChatMessage[];
  input: string;
  suggestions: string[];
  scrollTarget: string;
  errorText: string;
  hasMessages: boolean;
  attachments: AttachmentChip[];
  pickerVisible: boolean;
  pickerTab: string;
  pickerLoading: boolean;
  pickerFridges: PickerRow[];
  pickerItems: PickerRow[];
}

const DEFAULT_SUGGESTIONS = ["我的冰箱里有什么", "临期提醒", "推荐一道菜"];
const MAX_ATTACHMENTS = 10;
const PICKER_ITEM_LIMIT = 60;

let messageSeed = 0;

function nextMessageId(): string {
  messageSeed += 1;
  return "m" + Date.now() + "-" + messageSeed;
}

/** 把后端结构化数据整理成模板可直接使用的视图模型 */
function normalizeData(messageType: string, raw: unknown): Record<string, unknown> | null {
  if (!raw || typeof raw !== "object") {
    return null;
  }
  const data = raw as Record<string, unknown>;
  if (messageType === "trend_chart") {
    const dates = Array.isArray(data.dates) ? (data.dates as string[]) : [];
    const series = Array.isArray(data.series)
      ? (data.series as Array<{ name?: string; color?: string; counts?: number[] }>)
      : [];
    const max = Math.max(1, ...series.map((item) => Math.max(0, ...(item.counts || []))));
    return {
      ...data,
      bars: dates.map((date, index) => ({
        date,
        label: date.length > 5 ? date.slice(5) : date,
        columns: series.map((item) => {
          const count = (item.counts || [])[index] || 0;
          return {
            name: item.name || "",
            color: item.color || "#64B5F6",
            count,
            height: Math.round((count / max) * 100),
          };
        }),
      })),
      legend: series.map((item) => ({ name: item.name || "", color: item.color || "#64B5F6" })),
    };
  }
  if (messageType === "expiring_alert" && Array.isArray(data.items)) {
    return {
      ...data,
      items: (data.items as Array<Record<string, unknown>>).map((entry) => {
        const days = typeof entry.remainingDays === "number" ? entry.remainingDays : 0;
        return {
          ...entry,
          remainingText: days >= 0 ? "剩 " + days + " 天" : "已过期 " + Math.abs(days) + " 天",
        };
      }),
    };
  }
  return data;
}

function toAttachmentChips(list?: AIChatAttachment[]): AttachmentChip[] {
  return (list || [])
    .filter((item) => item && typeof item.id === "number")
    .map((item) => ({
      key: (item.type === "fridge" ? "fridge-" : "item-") + item.id,
      type: item.type === "fridge" ? "fridge" : "item",
      id: item.id,
      name: item.name || "",
      fridgeId: item.fridgeId,
      fridgeName: item.fridgeName,
    }));
}

function toChatMessage(message: AIChatMessageVO): ChatMessage {
  const content = message.content || "";
  const role = message.role === "user" ? "user" : "assistant";
  const messageType = message.messageType || "text";
  return {
    id: nextMessageId(),
    role,
    content,
    html: role === "assistant" ? markdownToHtml(content) : "",
    messageType,
    data: normalizeData(messageType, message.data),
    attachments: toAttachmentChips(message.attachments),
    failed: false,
  };
}

Page({
  data: {
    loadingHistory: false,
    sending: false,
    sessionId: "",
    messages: [],
    input: "",
    suggestions: [],
    scrollTarget: "",
    errorText: "",
    hasMessages: false,
    attachments: [],
    pickerVisible: false,
    pickerTab: "fridge",
    pickerLoading: false,
    pickerFridges: [],
    pickerItems: [],
  } as ChatData,

  onLoad(options: Record<string, string | undefined>) {
    const sessionId = options.sessionId ? decodeURIComponent(options.sessionId) : "";
    const initialMessage = options.initialMessage ? decodeURIComponent(options.initialMessage) : "";
    this.setData({ sessionId });
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    if (initialMessage) {
      void this.sendMessage(initialMessage, []);
      return;
    }
    if (sessionId) {
      void this.loadHistory(sessionId);
    } else {
      this.setData({ suggestions: DEFAULT_SUGGESTIONS });
    }
  },

  async loadHistory(sessionId: string) {
    this.setData({ loadingHistory: true, errorText: "" });
    try {
      const list = await getChatSessionMessages(sessionId);
      const messages = (Array.isArray(list) ? list : []).map(toChatMessage);
      this.setData({
        loadingHistory: false,
        messages,
        hasMessages: messages.length > 0,
        suggestions: [],
      });
      this.scrollToBottom(messages);
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loadingHistory: false });
        return;
      }
      this.setData({
        loadingHistory: false,
        errorText: this.resolveErrorMessage(error, "会话记录加载失败，请重试"),
      });
    }
  },

  handleInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ input: event.detail.value || "" });
  },

  handleSuggestion(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { text?: string };
    const text = dataset.text || "";
    if (!text || this.data.sending) {
      return;
    }
    void this.sendMessage(text, this.data.attachments);
  },

  handleSend() {
    const text = this.data.input.trim();
    const attachments = this.data.attachments;
    if (this.data.sending || (!text && !attachments.length)) {
      return;
    }
    void this.sendMessage(text, attachments);
  },

  async sendMessage(text: string, attachments: AttachmentChip[]) {
    const userMessage: ChatMessage = {
      id: nextMessageId(),
      role: "user",
      content: text,
      html: "",
      messageType: "text",
      data: null,
      attachments,
      failed: false,
    };
    const pendingId = nextMessageId();
    const pendingMessage: ChatMessage = {
      id: pendingId,
      role: "assistant",
      content: "",
      html: "",
      messageType: "text",
      data: null,
      attachments: [],
      failed: false,
    };

    const messages = [...this.data.messages, userMessage, pendingMessage];
    this.setData({
      input: "",
      sending: true,
      errorText: "",
      messages,
      hasMessages: true,
      suggestions: [],
      attachments: [],
      pickerFridges: this.data.pickerFridges.map((item) => ({ ...item, selected: false })),
      pickerItems: this.data.pickerItems.map((item) => ({ ...item, selected: false })),
    });
    this.scrollToBottom(messages);

    try {
      const result = await sendChatMessage({
        message: text,
        sessionId: this.data.sessionId || undefined,
        attachments: attachments.length
          ? attachments.map((item) => ({
              type: item.type,
              id: item.id,
              name: item.name,
              fridgeId: item.fridgeId,
              fridgeName: item.fridgeName,
            }))
          : undefined,
      });
      const reply = result.reply || {};
      const messageType = reply.messageType || "text";
      const content = reply.text || "";
      const replyMessage: ChatMessage = {
        id: pendingId,
        role: "assistant",
        content,
        html: markdownToHtml(content),
        messageType,
        data: normalizeData(messageType, reply.data),
        attachments: [],
        failed: false,
      };
      const next = this.data.messages.map((item) => (item.id === pendingId ? replyMessage : item));
      this.setData({
        sending: false,
        sessionId: result.sessionId || this.data.sessionId,
        messages: next,
        suggestions: result.suggestions || [],
      });
      this.scrollToBottom(next);
      this.showReward(result);
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ sending: false });
        return;
      }
      const failed = this.data.messages.map((item) => (
        item.id === pendingId ? { ...item, content: "", html: "", failed: true } : item
      ));
      this.setData({
        sending: false,
        messages: failed,
        errorText: this.resolveErrorMessage(error, "发送失败，请重试"),
      });
    }
  },

  showReward(result: AIChatDataVO) {
    const feedback = {
      expGained: result.expGained,
      leveledUp: result.leveledUp,
      currentLevel: result.currentLevel,
      badgesUnlocked: result.badgesUnlocked,
    };
    if (showLevelUpModal(feedback)) {
      return;
    }
    const hasReward = (result.expGained || 0) > 0 || (result.badgesUnlocked || []).length > 0;
    if (hasReward) {
      showActionResult(feedback, "对话完成");
    }
  },

  /** 两个锚点交替，避免 scroll-into-view 目标不变导致不滚动 */
  scrollToBottom(messages: ChatMessage[]) {
    if (!messages.length) {
      return;
    }
    const target = this.data.scrollTarget === "msg-bottom" ? "msg-bottom-alt" : "msg-bottom";
    this.setData({ scrollTarget: target });
  },

  handleOpenFridge(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: number | string };
    const id = Number(dataset.id);
    if (!id) {
      return;
    }
    wx.navigateTo({ url: "/pages/fridge/detail?id=" + id });
  },

  // ---------- 附件引用 ----------
  handleOpenPicker() {
    if (this.data.sending) {
      return;
    }
    this.setData({ pickerVisible: true });
    const hasFridges = Array.isArray(this.data.pickerFridges) && this.data.pickerFridges.length > 0;
    const hasItems = Array.isArray(this.data.pickerItems) && this.data.pickerItems.length > 0;
    if (!hasFridges && !hasItems) {
      void this.loadPickerData();
    }
  },

  handleClosePicker() {
    this.setData({ pickerVisible: false });
  },

  async loadPickerData() {
    this.setData({ pickerLoading: true });
    try {
      const [fridges, items] = await Promise.all([listMyFridges(), searchItems({})]);
      const selectedKeys = new Set((this.data.attachments || []).map((item) => item.key));
      const pickerFridges: PickerRow[] = (Array.isArray(fridges) ? fridges : [])
        .filter((fridge) => typeof fridge.id === "number")
        .map((fridge) => ({
          key: "fridge-" + fridge.id,
          id: fridge.id as number,
          name: fridge.fridgeName || "未命名冰箱",
          meta: (fridge.itemCount ?? 0) + " 件物品",
          selected: selectedKeys.has("fridge-" + fridge.id),
        }));
      const pickerItems: PickerRow[] = (Array.isArray(items) ? items : [])
        .filter((item) => typeof item.id === "number")
        .slice(0, PICKER_ITEM_LIMIT)
        .map((item) => ({
          key: "item-" + item.id,
          id: item.id as number,
          name: item.itemName || "未命名物品",
          meta: (item.itemNum ?? 0) + (item.unitName || "") + " · " + (item.categoryName || "未分类"),
          fridgeId: item.fridgeId,
          selected: selectedKeys.has("item-" + item.id),
        }));
      this.setData({ pickerLoading: false, pickerFridges, pickerItems });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ pickerLoading: false });
        return;
      }
      const message = this.resolveErrorMessage(error, "加载失败，请重试");
      this.setData({ pickerLoading: false, errorText: "引用列表" + message });
      wx.showToast({ title: message, icon: "none" });
    }
  },

  handlePickerTab(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { tab?: string };
    this.setData({ pickerTab: dataset.tab === "item" ? "item" : "fridge" });
  },

  handleTogglePicker(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { key?: string };
    const key = dataset.key || "";
    if (!key) {
      return;
    }
    const isItem = this.data.pickerTab === "item";
    const list = isItem ? this.data.pickerItems : this.data.pickerFridges;
    const row = list.find((item) => item.key === key);
    if (!row) {
      return;
    }
    if (!row.selected && this.data.attachments.length >= MAX_ATTACHMENTS) {
      wx.showToast({ title: "最多引用 " + MAX_ATTACHMENTS + " 项", icon: "none" });
      return;
    }
    const nextSelected = !row.selected;
    const attachments = nextSelected
      ? [
          ...this.data.attachments,
          {
            key: row.key,
            type: isItem ? "item" : "fridge",
            id: row.id,
            name: row.name,
            fridgeId: row.fridgeId,
          },
        ]
      : this.data.attachments.filter((item) => item.key !== key);
    const nextList = list.map((item) => (item.key === key ? { ...item, selected: nextSelected } : item));
    this.setData(
      isItem
        ? { pickerItems: nextList, attachments }
        : { pickerFridges: nextList, attachments },
    );
  },

  handleRemoveAttachment(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { key?: string };
    const key = dataset.key || "";
    if (!key) {
      return;
    }
    this.setData({
      attachments: this.data.attachments.filter((item) => item.key !== key),
      pickerFridges: this.data.pickerFridges.map((item) => (item.key === key ? { ...item, selected: false } : item)),
      pickerItems: this.data.pickerItems.map((item) => (item.key === key ? { ...item, selected: false } : item)),
    });
  },

  handleOpenSessions() {
    wx.navigateTo({
      url: "/pages/ai/sessions",
      events: {
        selectSession: (data: { sessionId?: string }) => {
          const sessionId = data && data.sessionId ? data.sessionId : "";
          this.setData({
            sessionId,
            messages: [],
            hasMessages: false,
            suggestions: [],
            errorText: "",
            attachments: [],
          });
          if (sessionId) {
            void this.loadHistory(sessionId);
          } else {
            this.setData({ suggestions: DEFAULT_SUGGESTIONS });
          }
        },
      },
    });
  },

  handleNewSession() {
    this.setData({
      sessionId: "",
      messages: [],
      hasMessages: false,
      errorText: "",
      attachments: [],
      suggestions: DEFAULT_SUGGESTIONS,
    });
  },

  noop() {
    // 阻止弹层内部点击冒泡到遮罩
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
