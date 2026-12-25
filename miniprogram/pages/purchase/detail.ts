import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import {
  cancelPurchasePlan,
  deletePurchasePlan,
  getPurchasePlan,
  savePlanAsTemplate,
  sendPurchasePlanEmail,
} from "../../services/purchase";
import type { PurchasePlanItemVO, PurchasePlanVO } from "../../services/purchase";
import { formatDateTime, formatNumber } from "../../utils/date";

interface DetailItem {
  id: number;
  itemName: string;
  categoryName: string;
  plannedNumText: string;
  unitName: string;
  storeInFridge: boolean;
  status: number;
  statusText: string;
  statusClass: string;
}

interface DetailPlan {
  id: number;
  planName: string;
  fridgeName: string;
  sourceDesc: string;
  sceneDesc: string;
  status: number;
  statusText: string;
  statusClass: string;
  totalItems: number;
  storedCount: number;
  notStoredCount: number;
  skippedCount: number;
  createTimeText: string;
}

interface PurchaseDetailData {
  planId: number;
  loading: boolean;
  loaded: boolean;
  loadError: string;
  actionError: string;
  submitting: boolean;
  plan: DetailPlan;
  items: DetailItem[];
  canEdit: boolean;
  canSendEmail: boolean;
  canDelete: boolean;
}

const PLAN_STATUS_TEXT: Record<number, string> = { 1: "待采购", 2: "已完成", 3: "已取消" };
const PLAN_STATUS_CLASS: Record<number, string> = { 1: "pending", 2: "done", 3: "canceled" };
const ITEM_STATUS_TEXT: Record<number, string> = {
  1: "待采购",
  2: "已入库",
  3: "跳过",
  4: "已采购不入库",
};
const ITEM_STATUS_CLASS: Record<number, string> = { 1: "pending", 2: "done", 3: "canceled", 4: "canceled" };

function toItem(item: PurchasePlanItemVO, index: number): DetailItem {
  const status = typeof item.status === "number" ? item.status : 1;
  return {
    id: item.id ?? index,
    itemName: item.itemName || "未命名物品",
    categoryName: item.categoryName || "未分类",
    plannedNumText: formatNumber(item.plannedNum),
    unitName: item.itemUnitName || "",
    storeInFridge: item.storeInFridge === true,
    status,
    statusText: item.statusDesc || ITEM_STATUS_TEXT[status] || "待采购",
    statusClass: ITEM_STATUS_CLASS[status] || "pending",
  };
}

function toPlan(plan: PurchasePlanVO): DetailPlan {
  const status = typeof plan.planStatus === "number" ? plan.planStatus : 1;
  return {
    id: plan.id ?? 0,
    planName: plan.planName || "未命名方案",
    fridgeName: plan.fridgeName || "未选择冰箱",
    sourceDesc: plan.sourceDesc || "手动创建",
    sceneDesc: (plan.sceneDesc || "").trim(),
    status,
    statusText: PLAN_STATUS_TEXT[status] || "待采购",
    statusClass: PLAN_STATUS_CLASS[status] || "pending",
    totalItems: plan.totalItems ?? (plan.items || []).length,
    storedCount: plan.storedCount ?? 0,
    notStoredCount: plan.notStoredCount ?? 0,
    skippedCount: plan.skippedCount ?? 0,
    createTimeText: formatDateTime(plan.createTime),
  };
}

Page({
  data: {
    planId: 0,
    loading: false,
    loaded: false,
    loadError: "",
    actionError: "",
    submitting: false,
    plan: {
      id: 0,
      planName: "",
      fridgeName: "",
      sourceDesc: "",
      sceneDesc: "",
      status: 1,
      statusText: "待采购",
      statusClass: "pending",
      totalItems: 0,
      storedCount: 0,
      notStoredCount: 0,
      skippedCount: 0,
      createTimeText: "",
    },
    items: [],
    canEdit: false,
    canSendEmail: false,
    canDelete: false,
  } as PurchaseDetailData,

  onLoad(options: Record<string, string | undefined>) {
    const rawId = options.id ? Number(options.id) : 0;
    this.setData({ planId: Number.isFinite(rawId) && rawId > 0 ? rawId : 0 });
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadDetail();
  },

  onShow() {
    if (!this.data.planId || !this.data.loaded) {
      return;
    }
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadDetail();
  },

  async onPullDownRefresh() {
    try {
      await this.loadDetail();
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadDetail();
  },

  async loadDetail() {
    if (!this.data.planId) {
      this.setData({ loading: false, loaded: false, loadError: "缺少采购方案参数" });
      return;
    }
    this.setData({ loading: true, loadError: "" });
    try {
      const detail = await getPurchasePlan(this.data.planId);
      const plan = toPlan(detail);
      const items = (detail.items || []).map(toItem);
      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        plan,
        items,
        canEdit: plan.status === 1,
        canSendEmail: plan.status === 1,
        canDelete: plan.status === 1 || plan.status === 3,
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loaded: this.data.loaded,
        loadError: this.resolveErrorMessage(error, "采购方案加载失败，请重试"),
      });
    }
  },

  handleEdit() {
    if (!this.data.canEdit || this.data.submitting) {
      return;
    }
    wx.navigateTo({ url: `/pages/purchase/form?id=${this.data.planId}` });
  },

  handleCheckIn() {
    if (!this.data.canEdit || this.data.submitting) {
      return;
    }
    wx.navigateTo({ url: `/pages/purchase/checkin?id=${this.data.planId}` });
  },

  handleCancel() {
    if (!this.data.canEdit || this.data.submitting) {
      return;
    }
    wx.showModal({
      title: "取消方案",
      content: `确定要取消采购方案「${this.data.plan.planName}」吗？取消后不可恢复。`,
      confirmText: "取消方案",
      confirmColor: "#e05353",
      success: (res) => {
        if (res.confirm) {
          void this.runAction(() => cancelPurchasePlan(this.data.planId), "已取消");
        }
      },
    });
  },

  handleSendEmail() {
    if (!this.data.canSendEmail || this.data.submitting) {
      return;
    }
    void this.runAction(() => sendPurchasePlanEmail(this.data.planId), "邮件已提交发送");
  },

  handleSaveAsTemplate() {
    if (this.data.submitting || !this.data.items.length) {
      return;
    }
    wx.showModal({
      title: "另存为模板",
      editable: true,
      placeholderText: "请输入模板名称",
      content: this.data.plan.planName,
      confirmText: "保存",
      success: (res) => {
        if (!res.confirm) {
          return;
        }
        const name = (res.content || "").trim();
        if (!name) {
          wx.showToast({ title: "模板名称不能为空", icon: "none" });
          return;
        }
        if (name.length > 100) {
          wx.showToast({ title: "模板名称长度不能超过100", icon: "none" });
          return;
        }
        void this.runSaveTemplate(name);
      },
    });
  },

  async runSaveTemplate(templateName: string) {
    this.setData({ submitting: true, actionError: "" });
    try {
      await savePlanAsTemplate({ planId: this.data.planId, templateName });
      this.setData({ submitting: false });
      wx.showToast({ title: "已保存为模板", icon: "success", duration: 1200 });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ submitting: false });
        return;
      }
      this.setData({
        submitting: false,
        actionError: this.resolveErrorMessage(error, "保存模板失败，请重试"),
      });
    }
  },

  handleDelete() {
    if (!this.data.canDelete || this.data.submitting) {
      return;
    }
    wx.showModal({
      title: "删除方案",
      content: `确定要删除采购方案「${this.data.plan.planName}」吗？`,
      confirmText: "删除",
      confirmColor: "#e05353",
      success: (res) => {
        if (res.confirm) {
          void this.runDelete();
        }
      },
    });
  },

  async runAction(action: () => Promise<void>, successTitle: string) {
    this.setData({ submitting: true, actionError: "" });
    try {
      await action();
      this.setData({ submitting: false });
      wx.showToast({ title: successTitle, icon: "success", duration: 1200 });
      await this.loadDetail();
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ submitting: false });
        return;
      }
      this.setData({
        submitting: false,
        actionError: this.resolveErrorMessage(error, "操作失败，请重试"),
      });
    }
  },

  async runDelete() {
    this.setData({ submitting: true, actionError: "" });
    try {
      await deletePurchasePlan(this.data.planId);
      this.setData({ submitting: false });
      wx.showToast({ title: "已删除", icon: "success", duration: 1200 });
      setTimeout(() => {
        wx.navigateBack({
          fail: () => {
            wx.switchTab({ url: "/pages/purchase/tasks" });
          },
        });
      }, 600);
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ submitting: false });
        return;
      }
      this.setData({
        submitting: false,
        actionError: this.resolveErrorMessage(error, "删除失败，请重试"),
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
