import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { listPurchaseTemplates } from "../../services/purchase";
import type { PurchasePlanTemplateVO } from "../../services/purchase";
import { formatDateTime } from "../../utils/date";

interface TemplateCard {
  id: number;
  templateName: string;
  sceneDesc: string;
  itemCount: number;
  updateTimeText: string;
  rotate: number;
}

interface TemplatesData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  templates: TemplateCard[];
  hasTemplates: boolean;
  templateCount: number;
  maxCount: number;
}

/** 每个用户最多保存的模板数量（与后端一致） */
const MAX_TEMPLATE_COUNT = 10;

function toCard(template: PurchasePlanTemplateVO): TemplateCard {
  return {
    id: template.id ?? 0,
    templateName: template.templateName || "未命名模板",
    sceneDesc: (template.sceneDesc || "").trim(),
    itemCount: template.itemCount ?? (template.items || []).length,
    updateTimeText: formatDateTime(template.updateTime || template.createTime),
    rotate: 0,
  };
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    templates: [],
    hasTemplates: false,
    templateCount: 0,
    maxCount: MAX_TEMPLATE_COUNT,
  } as TemplatesData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadTemplates(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadTemplates(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadTemplates(false);
  },

  async loadTemplates(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "" });
    try {
      const list = await listPurchaseTemplates();
      const cards = (Array.isArray(list) ? list : [])
        .map(toCard)
        .filter((card) => card.id > 0)
        .map((card, index) => ({ ...card, rotate: index % 2 === 0 ? -0.6 : 0.6 }));
      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        templates: cards,
        hasTemplates: cards.length > 0,
        templateCount: cards.length,
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loaded: this.data.loaded,
        loadError: this.resolveErrorMessage(error, "采购模板加载失败，请重试"),
      });
    }
  },

  handleOpenTemplate(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: number | string };
    const id = Number(dataset.id);
    if (!id) {
      return;
    }
    wx.navigateTo({ url: "/pages/purchase/template-form?id=" + id });
  },

  handleCreate() {
    wx.navigateTo({ url: "/pages/purchase/template-form" });
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
