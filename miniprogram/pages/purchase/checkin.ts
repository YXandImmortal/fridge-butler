import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { showLevelUpModal } from "../../utils/expFeedback";
import { listItemCategories, listItemUnits } from "../../services/item";
import type { ItemCategoryVO, ItemUnitVO } from "../../services/item";
import { getPurchasePlan, settlePurchasePlan } from "../../services/purchase";
import type {
  PurchasePlanItemVO,
  PurchasePlanSettleItemRequest,
  PurchasePlanSettleResultVO,
} from "../../services/purchase";
import { formatNumber } from "../../utils/date";

interface SettleDraft {
  key: string;
  planItemId?: number;
  isNew: boolean;
  itemName: string;
  categoryIndex: number;
  categoryLabel: string;
  unitIndex: number;
  unitLabel: string;
  actualNum: string;
  bought: boolean;
  storeInFridge: boolean;
  productionDate: string;
  shelfLifeDays: string;
  storageLocation: string;
  remark: string;
  nameError: string;
  numError: string;
  unitError: string;
  categoryError: string;
}

interface CheckInData {
  planId: number;
  loading: boolean;
  loadError: string;
  submitting: boolean;
  step: number;
  planName: string;
  fridgeName: string;
  totalCount: number;
  categories: ItemCategoryVO[];
  categoryLabels: string[];
  units: ItemUnitVO[];
  unitLabels: string[];
  items: SettleDraft[];
  purchasedCount: number;
  storedCount: number;
  notStoredCount: number;
  skippedCount: number;
  storedPercent: number;
  notStoredPercent: number;
  skippedPercent: number;
  formError: string;
  result: PurchasePlanSettleResultVO | null;
  resultBadgeText: string;
}

let draftSeed = 0;

function nextKey(prefix: string): string {
  draftSeed += 1;
  return `${prefix}-${Date.now()}-${draftSeed}`;
}

/** 选项下标：0 表示未选择，其余为列表下标 + 1 */
function findOptionIndex(list: Array<{ id?: number }>, id?: number): number {
  if (id === undefined || id === null) {
    return 0;
  }
  const index = list.findIndex((item) => item.id === id);
  return index >= 0 ? index + 1 : 0;
}

Page({
  data: {
    planId: 0,
    loading: false,
    loadError: "",
    submitting: false,
    step: 1,
    planName: "",
    fridgeName: "",
    totalCount: 0,
    categories: [],
    categoryLabels: ["未选择分类"],
    units: [],
    unitLabels: ["未选择单位"],
    items: [],
    purchasedCount: 0,
    storedCount: 0,
    notStoredCount: 0,
    skippedCount: 0,
    storedPercent: 0,
    notStoredPercent: 0,
    skippedPercent: 0,
    formError: "",
    result: null,
    resultBadgeText: "",
  } as CheckInData,

  onLoad(options: Record<string, string | undefined>) {
    const rawId = options.id ? Number(options.id) : 0;
    this.setData({ planId: Number.isFinite(rawId) && rawId > 0 ? rawId : 0 });
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.init();
  },

  async init() {
    if (!this.data.planId) {
      this.setData({ loading: false, loadError: "缺少采购方案参数" });
      return;
    }
    this.setData({ loading: true, loadError: "" });
    try {
      const [categories, units, detail] = await Promise.all([
        listItemCategories(),
        listItemUnits(),
        getPurchasePlan(this.data.planId),
      ]);
      if (detail.planStatus !== 1) {
        this.setData({ loading: false, loadError: "只有待采购状态的方案可以核对入库" });
        return;
      }
      const categoryList = Array.isArray(categories) ? categories : [];
      const unitList = Array.isArray(units) ? units : [];
      const categoryLabels = ["未选择分类", ...categoryList.map((item) => item.categoryName || "未命名分类")];
      const unitLabels = ["未选择单位", ...unitList.map((item) => item.unitName || "未命名单位")];
      const planItems = detail.items || [];

      this.setData({
        loading: false,
        planName: detail.planName || "未命名方案",
        fridgeName: detail.fridgeName || "未选择冰箱",
        totalCount: planItems.length,
        categories: categoryList,
        categoryLabels,
        units: unitList,
        unitLabels,
      });

      const items = planItems.map((item, index) => this.buildDraftFromPlan(item, index));
      this.setData({ items, step: 1, result: null, formError: "" });
      this.refreshSummary();
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "采购方案加载失败，请重试"),
      });
    }
  },

  handleRetry() {
    void this.init();
  },

  buildDraftFromPlan(item: PurchasePlanItemVO, index: number): SettleDraft {
    const unitIndex = findOptionIndex(this.data.units, item.itemUnitId);
    const categoryIndex = findOptionIndex(this.data.categories, item.categoryId);
    return {
      key: `plan-${item.id ?? index}`,
      planItemId: item.id,
      isNew: false,
      itemName: item.itemName || "",
      categoryIndex,
      categoryLabel: this.data.categoryLabels[categoryIndex] || this.data.categoryLabels[0],
      unitIndex,
      unitLabel: this.data.unitLabels[unitIndex] || this.data.unitLabels[0],
      actualNum: item.plannedNum !== undefined ? formatNumber(item.plannedNum) : "1",
      bought: false,
      storeInFridge: item.storeInFridge !== false,
      productionDate: "",
      // 后端可能返回 null，输入框绑定值必须是字符串，空值统一成 ""
      shelfLifeDays: String(item.shelfLifeDays ?? ""),
      storageLocation: item.storageLocation || "",
      remark: "",
      nameError: "",
      numError: "",
      unitError: "",
      categoryError: "",
    };
  },

  buildNewDraft(): SettleDraft {
    return {
      key: nextKey("new"),
      isNew: true,
      itemName: "",
      categoryIndex: 0,
      categoryLabel: this.data.categoryLabels[0],
      unitIndex: 0,
      unitLabel: this.data.unitLabels[0],
      actualNum: "1",
      bought: true,
      storeInFridge: true,
      productionDate: "",
      shelfLifeDays: "",
      storageLocation: "",
      remark: "",
      nameError: "",
      numError: "",
      unitError: "",
      categoryError: "",
    };
  },

  refreshSummary() {
    const items = this.data.items;
    const purchased = items.filter((item) => item.bought);
    const stored = purchased.filter((item) => item.storeInFridge).length;
    const notStored = purchased.length - stored;
    const skipped = items.length - purchased.length;
    const total = items.length > 0 ? items.length : 1;

    this.setData({
      purchasedCount: purchased.length,
      storedCount: stored,
      notStoredCount: notStored,
      skippedCount: skipped,
      storedPercent: Math.round((stored / total) * 100),
      notStoredPercent: Math.round((notStored / total) * 100),
      skippedPercent: Math.round((skipped / total) * 100),
    });
  },

  updateItem(index: number, patch: Partial<SettleDraft>) {
    const payload: Record<string, unknown> = {};
    for (const key of Object.keys(patch)) {
      payload[`items[${index}].${key}`] = (patch as Record<string, unknown>)[key];
    }
    this.setData(payload as Partial<CheckInData>);
  },

  readIndex(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>): number {
    const dataset = event.currentTarget.dataset as { index?: number | string };
    const index = Number(dataset.index);
    return Number.isFinite(index) && index >= 0 && index < this.data.items.length ? index : -1;
  },

  handleNameInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    this.updateItem(index, { itemName: event.detail.value || "", nameError: "" });
  },

  handleNumInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    this.updateItem(index, { actualNum: event.detail.value || "", numError: "" });
  },

  handleUnitChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    const raw = Number(event.detail.value || 0);
    const max = this.data.unitLabels.length - 1;
    const unitIndex = Number.isFinite(raw) ? Math.max(0, Math.min(max, raw)) : 0;
    this.updateItem(index, {
      unitIndex,
      unitLabel: this.data.unitLabels[unitIndex] || this.data.unitLabels[0],
      unitError: "",
    });
  },

  handleCategoryChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    const raw = Number(event.detail.value || 0);
    const max = this.data.categoryLabels.length - 1;
    const categoryIndex = Number.isFinite(raw) ? Math.max(0, Math.min(max, raw)) : 0;
    this.updateItem(index, {
      categoryIndex,
      categoryLabel: this.data.categoryLabels[categoryIndex] || this.data.categoryLabels[0],
      categoryError: "",
    });
  },

  handleBoughtChange(event: WechatMiniprogram.CustomEvent<{ value: boolean }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    this.updateItem(index, { bought: Boolean(event.detail.value) });
    this.refreshSummary();
  },

  handleStoreChange(event: WechatMiniprogram.CustomEvent<{ value: boolean }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    this.updateItem(index, { storeInFridge: Boolean(event.detail.value) });
    this.refreshSummary();
  },

  handleProductionDateChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    this.updateItem(index, { productionDate: event.detail.value || "" });
  },

  handleShelfLifeInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    this.updateItem(index, { shelfLifeDays: event.detail.value || "" });
  },

  handleLocationInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    this.updateItem(index, { storageLocation: event.detail.value || "" });
  },

  handleRemarkInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    this.updateItem(index, { remark: event.detail.value || "" });
  },

  handleAddItem() {
    this.setData({ items: [...this.data.items, this.buildNewDraft()], formError: "" });
    this.refreshSummary();
  },

  handleRemoveItem(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    const items = this.data.items.filter((_, position) => position !== index);
    this.setData({ items, formError: "" });
    this.refreshSummary();
  },

  handleBuyAll() {
    const items = this.data.items.map((item) => (item.isNew ? item : { ...item, bought: true }));
    this.setData({ items, formError: "" });
    this.refreshSummary();
  },

  handleSkipAll() {
    const items = this.data.items.map((item) => (item.isNew ? item : { ...item, bought: false }));
    this.setData({ items, formError: "" });
    this.refreshSummary();
  },

  validateStep1(): boolean {
    let hasError = false;
    const items = this.data.items.map((draft) => {
      const itemName = draft.itemName.trim();
      const actualNum = Number(draft.actualNum);
      const nameError = draft.bought && !itemName ? "请输入物品名称" : "";
      const numError = draft.bought && (!draft.actualNum.trim() || !Number.isFinite(actualNum) || actualNum <= 0)
        ? "实际数量必须大于 0"
        : "";
      const unitError = draft.bought && (draft.unitIndex <= 0 || !this.data.units[draft.unitIndex - 1])
        ? "请选择单位"
        : "";
      const categoryError = draft.bought && draft.isNew
        && (draft.categoryIndex <= 0 || !this.data.categories[draft.categoryIndex - 1])
        ? "请选择分类"
        : "";
      if (nameError || numError || unitError || categoryError) {
        hasError = true;
      }
      return { ...draft, nameError, numError, unitError, categoryError };
    });

    this.setData({ items, formError: hasError ? "请检查标红的物品" : "" });
    return !hasError;
  },

  handleNextStep() {
    if (!this.validateStep1()) {
      return;
    }
    this.setData({ step: 2 });
    this.refreshSummary();
  },

  handlePrevStep() {
    this.setData({ step: 1, formError: "" });
  },

  buildPayload(): PurchasePlanSettleItemRequest[] {
    return this.data.items.map((draft) => {
      if (!draft.bought) {
        const skipped: PurchasePlanSettleItemRequest = { skip: true };
        if (draft.planItemId !== undefined) {
          skipped.planItemId = draft.planItemId;
        }
        const remark = draft.remark.trim();
        if (remark) {
          skipped.remark = remark;
        }
        return skipped;
      }

      const item: PurchasePlanSettleItemRequest = {
        skip: false,
        itemName: draft.itemName.trim(),
        actualNum: Number(draft.actualNum),
      };
      if (draft.planItemId !== undefined) {
        item.planItemId = draft.planItemId;
      }
      const remark = draft.remark.trim();
      if (remark) {
        item.remark = remark;
      }
      const category = this.data.categories[draft.categoryIndex - 1];
      if (category?.id !== undefined) {
        item.categoryId = category.id;
      }
      const unit = this.data.units[draft.unitIndex - 1];
      if (unit?.id !== undefined) {
        item.itemUnitId = unit.id;
      }
      item.forceStoreInFridge = draft.storeInFridge;
      if (draft.storeInFridge) {
        if (draft.productionDate) {
          item.productionDate = draft.productionDate;
        }
        const shelfLifeDays = Number(draft.shelfLifeDays);
        if (draft.shelfLifeDays.trim() && Number.isFinite(shelfLifeDays) && shelfLifeDays > 0) {
          item.shelfLifeDays = shelfLifeDays;
        }
        const storageLocation = draft.storageLocation.trim();
        if (storageLocation) {
          item.storageLocation = storageLocation;
        }
      }
      return item;
    });
  },

  async handleSubmit() {
    if (this.data.submitting) {
      return;
    }
    if (!this.validateStep1()) {
      return;
    }
    this.setData({ submitting: true, formError: "" });
    try {
      const result = await settlePurchasePlan(this.data.planId, { items: this.buildPayload() });
      const badges = (result.badgesUnlocked || []) as Array<{ name?: string }>;
      const badgeNames = badges
        .map((badge) => (badge.name || "").trim())
        .filter((name) => name.length > 0);
      this.setData({ submitting: false, result, resultBadgeText: badgeNames.join("、") });
      showLevelUpModal({ ...result, badgesUnlocked: badges });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ submitting: false });
        return;
      }
      this.setData({
        submitting: false,
        formError: this.resolveErrorMessage(error, "结算失败，请重试"),
      });
    }
  },

  handleFinish() {
    wx.navigateBack({
      fail: () => {
        wx.switchTab({ url: "/pages/purchase/tasks" });
      },
    });
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
