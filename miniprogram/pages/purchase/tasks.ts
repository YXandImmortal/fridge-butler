import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { listPurchasePlans } from "../../services/purchase";
import type { PurchasePlanVO } from "../../services/purchase";
import { formatDateTime } from "../../utils/date";

interface PlanCard {
  id: number;
  planName: string;
  fridgeName: string;
  sourceDesc: string;
  sceneDesc: string;
  status: number;
  statusText: string;
  statusClass: string;
  totalItems: number;
  completedItems: number;
  progressWidth: number;
  createTimeText: string;
  rotate: number;
}

interface StatusOption {
  label: string;
  value?: number;
}

interface PurchaseTasksData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  statusIndex: number;
  statusOptions: StatusOption[];
  allPlans: PlanCard[];
  plans: PlanCard[];
  hasPlans: boolean;
  pendingCount: number;
  pendingItemCount: number;
  emptyTitle: string;
  emptyDesc: string;
}

const ALL_STATUS_INDEX = 0;
const STATUS_OPTIONS: StatusOption[] = [
  { label: "全部" },
  { label: "待采购", value: 1 },
  { label: "已完成", value: 2 },
  { label: "已取消", value: 3 },
];
const STATUS_TEXT: Record<number, string> = { 1: "待采购", 2: "已完成", 3: "已取消" };
const STATUS_CLASS: Record<number, string> = { 1: "pending", 2: "done", 3: "canceled" };
const EMPTY_TEXT: Array<{ title: string; desc: string }> = [
  { title: "还没有采购方案", desc: "创建第一个采购方案，让冰箱补货有条理" },
  { title: "暂无待采购任务", desc: "当前没有待采购的方案" },
  { title: "暂无已完成方案", desc: "核对入库后的方案会出现在这里" },
  { title: "暂无已取消方案", desc: "取消的方案会保留在这里" },
];

function toCard(plan: PurchasePlanVO): PlanCard {
  const status = typeof plan.planStatus === "number" ? plan.planStatus : 1;
  const totalItems = plan.totalItems ?? (plan.items || []).length;
  const completedItems = plan.completedItems ?? 0;
  const progressWidth = totalItems > 0
    ? Math.max(0, Math.min(100, Math.round((completedItems / totalItems) * 100)))
    : 0;
  return {
    id: plan.id ?? 0,
    planName: plan.planName || "未命名方案",
    fridgeName: plan.fridgeName || "未选择冰箱",
    sourceDesc: plan.sourceDesc || "手动创建",
    sceneDesc: (plan.sceneDesc || "").trim(),
    status,
    statusText: STATUS_TEXT[status] || "待采购",
    statusClass: STATUS_CLASS[status] || "pending",
    totalItems,
    completedItems,
    progressWidth,
    createTimeText: formatDateTime(plan.createTime),
    rotate: 0,
  };
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    statusIndex: ALL_STATUS_INDEX,
    statusOptions: STATUS_OPTIONS,
    allPlans: [],
    plans: [],
    hasPlans: false,
    pendingCount: 0,
    pendingItemCount: 0,
    emptyTitle: EMPTY_TEXT[0].title,
    emptyDesc: EMPTY_TEXT[0].desc,
  } as PurchaseTasksData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadPlans(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadPlans(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadPlans(false);
  },

  async loadPlans(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "" });

    try {
      const list = await listPurchasePlans();
      const cards = (Array.isArray(list) ? list : [])
        .map(toCard)
        .filter((card) => card.id > 0)
        .map((card, index) => ({ ...card, rotate: index % 2 === 0 ? -0.6 : 0.6 }));
      this.setData({ loading: false, loaded: true, loadError: "", allPlans: cards });
      this.applyStatus(this.data.statusIndex);
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loaded: this.data.loaded,
        loadError: this.resolveErrorMessage(error, "采购方案加载失败，请检查网络后重试"),
      });
    }
  },

  applyStatus(statusIndex: number) {
    const option = STATUS_OPTIONS[statusIndex] || STATUS_OPTIONS[ALL_STATUS_INDEX];
    const allPlans = this.data.allPlans;
    const plans = option.value === undefined
      ? allPlans
      : allPlans.filter((card) => card.status === option.value);
    const pending = allPlans.filter((card) => card.status === 1);
    const empty = EMPTY_TEXT[statusIndex] || EMPTY_TEXT[ALL_STATUS_INDEX];

    this.setData({
      statusIndex,
      plans,
      hasPlans: plans.length > 0,
      pendingCount: pending.length,
      pendingItemCount: pending.reduce((sum, card) => sum + card.totalItems, 0),
      emptyTitle: empty.title,
      emptyDesc: empty.desc,
    });
  },

  handleStatusChange(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { index?: number | string };
    const index = Number(dataset.index);
    if (!Number.isFinite(index) || index < 0 || index >= STATUS_OPTIONS.length) {
      return;
    }
    this.applyStatus(index);
  },

  handleShowAll() {
    this.applyStatus(ALL_STATUS_INDEX);
  },

  handleOpenPlan(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: number | string };
    const id = Number(dataset.id);
    if (!id) {
      return;
    }
    wx.navigateTo({ url: `/pages/purchase/detail?id=${id}` });
  },

  handleCreate() {
    wx.navigateTo({ url: "/pages/purchase/form" });
  },

  handleOpenTemplates() {
    wx.navigateTo({ url: "/pages/purchase/templates" });
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
