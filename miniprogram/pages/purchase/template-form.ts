import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { listItemCategories, listItemUnits } from "../../services/item";
import type { ItemCategoryVO, ItemUnitVO } from "../../services/item";
import {
  createPurchaseTemplate,
  deletePurchaseTemplate,
  getPurchaseTemplate,
  updatePurchaseTemplate,
} from "../../services/purchase";
import type {
  PurchasePlanItemCreateRequest,
  PurchasePlanTemplateItemVO,
} from "../../services/purchase";
import { formatNumber } from "../../utils/date";

interface ItemDraft {
  key: string;
  itemName: string;
  plannedNum: string;
  unitIndex: number;
  unitLabel: string;
  categoryIndex: number;
  categoryLabel: string;
  storeInFridge: boolean;
  nameError: string;
  numError: string;
  unitError: string;
}

interface TemplateFormData {
  isEdit: boolean;
  templateId: number;
  loading: boolean;
  loadError: string;
  loadFailed: boolean;
  submitting: boolean;
  deleting: boolean;
  categories: ItemCategoryVO[];
  categoryLabels: string[];
  units: ItemUnitVO[];
  unitLabels: string[];
  templateName: string;
  templateNameError: string;
  sceneDesc: string;
  sceneDescLength: number;
  items: ItemDraft[];
  formError: string;
}

let draftSeed = 0;

function nextKey(prefix: string): string {
  draftSeed += 1;
  return prefix + "-" + Date.now() + "-" + draftSeed;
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
    isEdit: false,
    templateId: 0,
    loading: false,
    loadError: "",
    loadFailed: false,
    submitting: false,
    deleting: false,
    categories: [],
    categoryLabels: ["未选择分类"],
    units: [],
    unitLabels: ["未选择单位"],
    templateName: "",
    templateNameError: "",
    sceneDesc: "",
    sceneDescLength: 0,
    items: [],
    formError: "",
  } as TemplateFormData,

  onLoad(options: Record<string, string | undefined>) {
    const rawId = options.id ? Number(options.id) : 0;
    const isEdit = Number.isFinite(rawId) && rawId > 0;
    this.setData({ isEdit, templateId: isEdit ? rawId : 0 });
    wx.setNavigationBarTitle({ title: isEdit ? "修改采购模板" : "新建采购模板" });

    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.init();
  },

  async init() {
    this.setData({ loading: this.data.isEdit, loadError: "", loadFailed: false });
    try {
      const [categories, units] = await Promise.all([listItemCategories(), listItemUnits()]);
      const categoryList = Array.isArray(categories) ? categories : [];
      const unitList = Array.isArray(units) ? units : [];
      const categoryLabels = ["未选择分类", ...categoryList.map((item) => item.categoryName || "未命名分类")];
      const unitLabels = ["未选择单位", ...unitList.map((item) => item.unitName || "未命名单位")];

      this.setData({
        categories: categoryList,
        categoryLabels,
        units: unitList,
        unitLabels,
      });

      if (this.data.isEdit) {
        const detail = await getPurchaseTemplate(this.data.templateId);
        const drafts = (detail.items || []).map((item, index) => this.buildDraftFromTemplate(item, index));
        const sceneDesc = detail.sceneDesc || "";
        this.setData({
          loading: false,
          templateName: detail.templateName || "",
          sceneDesc,
          sceneDescLength: sceneDesc.length,
          items: drafts.length ? drafts : [this.buildEmptyDraft()],
        });
      } else {
        this.setData({ loading: false, items: [this.buildEmptyDraft()] });
      }
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "采购模板信息加载失败，请重试"),
        loadFailed: true,
      });
    }
  },

  handleRetryLoad() {
    void this.init();
  },

  buildEmptyDraft(): ItemDraft {
    return {
      key: nextKey("manual"),
      itemName: "",
      plannedNum: "",
      unitIndex: 0,
      unitLabel: this.data.unitLabels[0],
      categoryIndex: 0,
      categoryLabel: this.data.categoryLabels[0],
      storeInFridge: true,
      nameError: "",
      numError: "",
      unitError: "",
    };
  },

  buildDraftFromTemplate(item: PurchasePlanTemplateItemVO, index: number): ItemDraft {
    const unitIndex = findOptionIndex(this.data.units, item.itemUnitId);
    const categoryIndex = findOptionIndex(this.data.categories, item.categoryId);
    return {
      key: nextKey("tpl" + index),
      itemName: item.itemName || "",
      plannedNum: item.plannedNum !== undefined ? formatNumber(item.plannedNum) : "",
      unitIndex,
      unitLabel: this.data.unitLabels[unitIndex] || this.data.unitLabels[0],
      categoryIndex,
      categoryLabel: this.data.categoryLabels[categoryIndex] || this.data.categoryLabels[0],
      storeInFridge: item.storeInFridge !== false,
      nameError: "",
      numError: "",
      unitError: "",
    };
  },

  updateItem(index: number, patch: Partial<ItemDraft>) {
    const payload: Record<string, unknown> = {};
    for (const key of Object.keys(patch)) {
      payload["items[" + index + "]." + key] = (patch as Record<string, unknown>)[key];
    }
    this.setData(payload as Partial<TemplateFormData>);
  },

  readIndex(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>): number {
    const dataset = event.currentTarget.dataset as { index?: number | string };
    const index = Number(dataset.index);
    return Number.isFinite(index) && index >= 0 && index < this.data.items.length ? index : -1;
  },

  handleTemplateNameInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ templateName: event.detail.value || "", templateNameError: "" });
  },

  handleSceneDescInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const sceneDesc = event.detail.value || "";
    this.setData({ sceneDesc, sceneDescLength: sceneDesc.length });
  },

  handleAddItem() {
    this.setData({ items: [...this.data.items, this.buildEmptyDraft()], formError: "" });
  },

  handleRemoveItem(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    const items = this.data.items.filter((_, position) => position !== index);
    this.setData({ items, formError: "" });
  },

  handleItemNameInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    this.updateItem(index, { itemName: event.detail.value || "", nameError: "" });
  },

  handleItemNumInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    this.updateItem(index, { plannedNum: event.detail.value || "", numError: "" });
  },

  handleItemUnitChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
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

  handleItemCategoryChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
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
    });
  },

  handleItemStoreChange(event: WechatMiniprogram.CustomEvent<{ value: boolean }>) {
    const index = this.readIndex(event);
    if (index < 0) {
      return;
    }
    this.updateItem(index, { storeInFridge: Boolean(event.detail.value) });
  },

  handleCreatePlan() {
    if (!this.data.isEdit || !this.data.templateId) {
      return;
    }
    wx.redirectTo({ url: "/pages/purchase/form?templateId=" + this.data.templateId });
  },

  handleDelete() {
    if (!this.data.isEdit || this.data.submitting || this.data.deleting) {
      return;
    }
    wx.showModal({
      title: "删除模板",
      content: "确定要删除模板「" + this.data.templateName + "」吗？删除后无法恢复。",
      confirmText: "删除",
      confirmColor: "#e05353",
      success: (res) => {
        if (res.confirm) {
          void this.runDelete();
        }
      },
    });
  },

  async runDelete() {
    this.setData({ deleting: true, formError: "" });
    try {
      await deletePurchaseTemplate(this.data.templateId);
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
        this.setData({ deleting: false });
        return;
      }
      this.setData({
        deleting: false,
        formError: this.resolveErrorMessage(error, "删除失败，请重试"),
      });
    }
  },

  async handleSubmit() {
    if (this.data.submitting || this.data.loading || this.data.loadFailed) {
      return;
    }

    const templateName = this.data.templateName.trim();
    const sceneDesc = this.data.sceneDesc.trim();

    let templateNameError = "";
    if (!templateName) {
      templateNameError = "请输入模板名称";
    } else if (templateName.length > 100) {
      templateNameError = "模板名称长度不能超过100";
    }

    const drafts = this.data.items;
    const validated = drafts.map((draft) => {
      const itemName = draft.itemName.trim();
      const plannedNum = Number(draft.plannedNum);
      let nameError = "";
      let numError = "";
      let unitError = "";
      if (!itemName) {
        nameError = "请输入物品名称";
      } else if (itemName.length > 100) {
        nameError = "物品名称长度不能超过100";
      }
      if (!draft.plannedNum.trim() || !Number.isFinite(plannedNum) || plannedNum < 0.01) {
        numError = "数量必须大于 0";
      }
      if (draft.unitIndex <= 0 || !this.data.units[draft.unitIndex - 1]) {
        unitError = "请选择单位";
      }
      return { ...draft, nameError, numError, unitError };
    });

    const hasItemError = validated.some(
      (draft) => draft.nameError || draft.numError || draft.unitError,
    );

    let formError = "";
    if (!drafts.length) {
      formError = "请至少添加一件物品";
    } else if (sceneDesc.length > 255) {
      formError = "场景描述长度不能超过255";
    } else if (hasItemError) {
      formError = "请检查物品清单中标红的项";
    }

    if (templateNameError || formError || hasItemError) {
      this.setData({
        templateNameError,
        items: hasItemError ? validated : drafts,
        formError,
      });
      return;
    }

    const items: PurchasePlanItemCreateRequest[] = validated.map((draft) => ({
      itemName: draft.itemName.trim(),
      categoryId: draft.categoryIndex > 0 ? this.data.categories[draft.categoryIndex - 1]?.id : undefined,
      plannedNum: Number(draft.plannedNum),
      itemUnitId: this.data.units[draft.unitIndex - 1]?.id ?? 0,
      storeInFridge: draft.storeInFridge,
    }));

    this.setData({ submitting: true, formError: "" });
    try {
      if (this.data.isEdit) {
        await updatePurchaseTemplate(this.data.templateId, {
          templateName,
          sceneDesc: sceneDesc || undefined,
          items,
        });
      } else {
        await createPurchaseTemplate({
          templateName,
          sceneDesc: sceneDesc || undefined,
          items,
        });
      }
      wx.showToast({
        title: this.data.isEdit ? "已保存" : "创建成功",
        icon: "success",
        duration: 1200,
      });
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
        formError: this.resolveErrorMessage(error, "保存失败，请重试"),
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
