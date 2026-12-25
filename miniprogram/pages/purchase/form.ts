import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { listMyFridges } from "../../services/fridge";
import type { FridgeVO } from "../../services/fridge";
import { listItemCategories, listItemUnits } from "../../services/item";
import type { ItemCategoryVO, ItemUnitVO } from "../../services/item";
import {
  createPurchasePlan,
  getPurchasePlan,
  getPurchaseTemplate,
  listPurchaseTemplates,
  listSceneTemplates,
  recommendPurchase,
  updatePurchasePlan,
} from "../../services/purchase";
import type {
  PurchasePlanItemCreateRequest,
  PurchasePlanItemVO,
  PurchasePlanTemplateItemVO,
  PurchasePlanTemplateVO,
  PurchaseRecommendItemVO,
  PurchaseRecommendRequest,
  SceneTemplateVO,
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
  reason: string;
  essential: boolean;
  nameError: string;
  numError: string;
  unitError: string;
}

interface PurchaseFormData {
  isEdit: boolean;
  planId: number;
  templateId: number;
  templates: PurchasePlanTemplateVO[];
  templateLabels: string[];
  templateIndex: number;
  templateLabel: string;
  applyingTemplate: boolean;
  templateError: string;
  loading: boolean;
  loadError: string;
  loadFailed: boolean;
  submitting: boolean;
  fridges: FridgeVO[];
  fridgeLabels: string[];
  fridgeIndex: number;
  fridgeLabel: string;
  fridgeError: string;
  categories: ItemCategoryVO[];
  categoryLabels: string[];
  units: ItemUnitVO[];
  unitLabels: string[];
  scenes: SceneTemplateVO[];
  sceneLabels: string[];
  sceneIndex: number;
  sceneLabel: string;
  recommendMode: "daily" | "special";
  estimatedPeople: string;
  peopleError: string;
  recommending: boolean;
  recommendError: string;
  recommendTips: string[];
  planName: string;
  planNameError: string;
  sceneDesc: string;
  sceneDescLength: number;
  items: ItemDraft[];
  formError: string;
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
    isEdit: false,
    planId: 0,
    templateId: 0,
    templates: [],
    templateLabels: ["不选模板"],
    templateIndex: 0,
    templateLabel: "不选模板",
    applyingTemplate: false,
    templateError: "",
    loading: false,
    loadError: "",
    loadFailed: false,
    submitting: false,
    fridges: [],
    fridgeLabels: ["未选择冰箱"],
    fridgeIndex: 0,
    fridgeLabel: "未选择冰箱",
    fridgeError: "",
    categories: [],
    categoryLabels: ["未选择分类"],
    units: [],
    unitLabels: ["未选择单位"],
    scenes: [],
    sceneLabels: ["不选模板"],
    sceneIndex: 0,
    sceneLabel: "不选模板",
    recommendMode: "daily",
    estimatedPeople: "",
    peopleError: "",
    recommending: false,
    recommendError: "",
    recommendTips: [],
    planName: "",
    planNameError: "",
    sceneDesc: "",
    sceneDescLength: 0,
    items: [],
    formError: "",
  } as PurchaseFormData,

  onLoad(options: Record<string, string | undefined>) {
    const rawId = options.id ? Number(options.id) : 0;
    const isEdit = Number.isFinite(rawId) && rawId > 0;
    const rawTemplateId = options.templateId ? Number(options.templateId) : 0;
    const templateId = !isEdit && Number.isFinite(rawTemplateId) && rawTemplateId > 0 ? rawTemplateId : 0;
    this.setData({ isEdit, planId: isEdit ? rawId : 0, templateId });
    wx.setNavigationBarTitle({ title: isEdit ? "修改采购方案" : "新建采购方案" });

    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.init();
  },

  async init() {
    this.setData({ loading: this.data.isEdit, loadError: "", loadFailed: false });
    try {
      const [categories, units, scenes, templates] = await Promise.all([
        listItemCategories(),
        listItemUnits(),
        listSceneTemplates(),
        this.data.isEdit ? Promise.resolve([]) : listPurchaseTemplates(),
      ]);
      const categoryList = Array.isArray(categories) ? categories : [];
      const unitList = Array.isArray(units) ? units : [];
      const sceneList = Array.isArray(scenes) ? scenes : [];
      const templateList = Array.isArray(templates) ? templates : [];
      const templateLabels = ["不选模板", ...templateList.map((item) => item.templateName || "未命名模板")];
      const categoryLabels = ["未选择分类", ...categoryList.map((item) => item.categoryName || "未命名分类")];
      const unitLabels = ["未选择单位", ...unitList.map((item) => item.unitName || "未命名单位")];
      const sceneLabels = ["不选模板", ...sceneList.map((item) => item.name || item.code || "未命名场景")];

      let fridges: FridgeVO[] = [];
      if (!this.data.isEdit) {
        const list = await listMyFridges();
        fridges = Array.isArray(list) ? list : [];
      }
      const fridgeLabels = ["未选择冰箱", ...fridges.map((item) => item.fridgeName || "未命名冰箱")];

      this.setData({
        categories: categoryList,
        categoryLabels,
        units: unitList,
        unitLabels,
        scenes: sceneList,
        sceneLabels,
        sceneIndex: 0,
        sceneLabel: sceneLabels[0],
        templates: templateList,
        templateLabels,
        templateIndex: 0,
        templateLabel: templateLabels[0],
        fridges,
        fridgeLabels,
        fridgeIndex: 0,
        fridgeLabel: fridgeLabels[0],
      });

      if (this.data.isEdit) {
        const detail = await getPurchasePlan(this.data.planId);
        const items = (detail.items || []).map((item, index) => this.buildDraftFromPlan(item, index));
        const sceneDesc = detail.sceneDesc || "";
        this.setData({
          loading: false,
          planName: detail.planName || "",
          sceneDesc,
          sceneDescLength: sceneDesc.length,
          fridgeLabel: detail.fridgeName || "未选择冰箱",
          items,
        });
      } else {
        this.setData({ loading: false, items: [this.buildEmptyDraft()] });
      }

      if (this.data.templateId) {
        await this.applyTemplate(this.data.templateId);
      }
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "采购方案信息加载失败，请重试"),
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
      reason: "",
      essential: false,
      nameError: "",
      numError: "",
      unitError: "",
    };
  },

  buildDraftFromPlan(item: PurchasePlanItemVO, index: number): ItemDraft {
    const unitIndex = findOptionIndex(this.data.units, item.itemUnitId);
    const categoryIndex = findOptionIndex(this.data.categories, item.categoryId);
    return {
      key: nextKey(`plan${index}`),
      itemName: item.itemName || "",
      plannedNum: item.plannedNum !== undefined ? formatNumber(item.plannedNum) : "",
      unitIndex,
      unitLabel: this.data.unitLabels[unitIndex] || this.data.unitLabels[0],
      categoryIndex,
      categoryLabel: this.data.categoryLabels[categoryIndex] || this.data.categoryLabels[0],
      storeInFridge: item.storeInFridge !== false,
      reason: "",
      essential: false,
      nameError: "",
      numError: "",
      unitError: "",
    };
  },

  buildDraftFromRecommend(item: PurchaseRecommendItemVO, index: number): ItemDraft {
    const unitIndex = findOptionIndex(this.data.units, item.unitId);
    const categoryIndex = findOptionIndex(this.data.categories, item.categoryId);
    return {
      key: nextKey(`ai${index}`),
      itemName: item.itemName || "",
      plannedNum: item.plannedNum !== undefined ? formatNumber(item.plannedNum) : "",
      unitIndex,
      unitLabel: this.data.unitLabels[unitIndex] || this.data.unitLabels[0],
      categoryIndex,
      categoryLabel: this.data.categoryLabels[categoryIndex] || this.data.categoryLabels[0],
      storeInFridge: item.storeInFridge !== false,
      reason: item.reason || "",
      essential: item.essential === true,
      nameError: "",
      numError: "",
      unitError: "",
    };
  },

  updateItem(index: number, patch: Partial<ItemDraft>) {
    const payload: Record<string, unknown> = {};
    for (const key of Object.keys(patch)) {
      payload[`items[${index}].${key}`] = (patch as Record<string, unknown>)[key];
    }
    this.setData(payload as Partial<PurchaseFormData>);
  },

  readIndex(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>): number {
    const dataset = event.currentTarget.dataset as { index?: number | string };
    const index = Number(dataset.index);
    return Number.isFinite(index) && index >= 0 && index < this.data.items.length ? index : -1;
  },

  handleFridgeChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.detail.value || 0);
    const max = this.data.fridgeLabels.length - 1;
    const fridgeIndex = Number.isFinite(index) ? Math.max(0, Math.min(max, index)) : 0;
    this.setData({
      fridgeIndex,
      fridgeLabel: this.data.fridgeLabels[fridgeIndex] || this.data.fridgeLabels[0],
      fridgeError: "",
      recommendError: "",
    });
  },

  handlePlanNameInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ planName: event.detail.value || "", planNameError: "" });
  },

  handleSceneDescInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const sceneDesc = event.detail.value || "";
    this.setData({ sceneDesc, sceneDescLength: sceneDesc.length });
  },

  handleTemplateChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.detail.value || 0);
    const max = this.data.templateLabels.length - 1;
    const templateIndex = Number.isFinite(index) ? Math.max(0, Math.min(max, index)) : 0;
    this.setData({
      templateIndex,
      templateLabel: this.data.templateLabels[templateIndex] || this.data.templateLabels[0],
      templateError: "",
    });
    if (templateIndex <= 0) {
      return;
    }
    const template = this.data.templates[templateIndex - 1];
    if (template && template.id) {
      void this.applyTemplate(template.id);
    }
  },

  async applyTemplate(templateId: number) {
    if (this.data.applyingTemplate) {
      return;
    }
    this.setData({ applyingTemplate: true, templateError: "" });
    try {
      const detail = await getPurchaseTemplate(templateId);
      const drafts = (detail.items || []).map((item, index) => this.buildDraftFromTemplate(item, index));
      const next: Partial<PurchaseFormData> = {
        items: drafts.length ? drafts : [this.buildEmptyDraft()],
        formError: "",
        applyingTemplate: false,
      };
      const matchedIndex = this.data.templates.findIndex((item) => item.id === templateId);
      if (matchedIndex >= 0) {
        next.templateIndex = matchedIndex + 1;
        next.templateLabel = this.data.templateLabels[matchedIndex + 1] || this.data.templateLabels[0];
      }
      if (!this.data.planName.trim() && detail.templateName) {
        next.planName = detail.templateName;
        next.planNameError = "";
      }
      if (!this.data.sceneDesc.trim() && detail.sceneDesc) {
        next.sceneDesc = detail.sceneDesc;
        next.sceneDescLength = detail.sceneDesc.length;
      }
      this.setData(next);
      wx.showToast({ title: "已套用模板", icon: "success", duration: 1000 });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ applyingTemplate: false });
        return;
      }
      this.setData({
        applyingTemplate: false,
        templateError: this.resolveErrorMessage(error, "模板加载失败，请重试"),
      });
    }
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
      reason: "",
      essential: false,
      nameError: "",
      numError: "",
      unitError: "",
    };
  },

  handleModeChange(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { mode?: string };
    const mode = dataset.mode === "special" ? "special" : "daily";
    this.setData({ recommendMode: mode, peopleError: "", recommendError: "" });
  },

  handleSceneTemplateChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.detail.value || 0);
    const max = this.data.sceneLabels.length - 1;
    const sceneIndex = Number.isFinite(index) ? Math.max(0, Math.min(max, index)) : 0;
    this.setData({
      sceneIndex,
      sceneLabel: this.data.sceneLabels[sceneIndex] || this.data.sceneLabels[0],
      recommendError: "",
    });
  },

  handlePeopleInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ estimatedPeople: event.detail.value || "", peopleError: "" });
  },

  async handleRecommend() {
    if (this.data.recommending) {
      return;
    }
    const fridge = this.data.fridges[this.data.fridgeIndex - 1];
    if (!fridge || fridge.id === undefined) {
      this.setData({ fridgeError: "请先选择目标冰箱" });
      return;
    }

    const mode = this.data.recommendMode;
    const payload: PurchaseRecommendRequest = { fridgeId: fridge.id, mode };
    if (mode === "special") {
      const people = Number(this.data.estimatedPeople);
      if (!Number.isFinite(people) || people <= 0) {
        this.setData({ peopleError: "请输入大于 0 的预计人数" });
        return;
      }
      const scene = this.data.scenes[this.data.sceneIndex - 1];
      const sceneDesc = this.data.sceneDesc.trim();
      if (!scene && !sceneDesc) {
        this.setData({ recommendError: "请选择场景模板或输入场景描述" });
        return;
      }
      payload.estimatedPeople = people;
      if (scene?.code) {
        payload.sceneTemplate = scene.code;
      }
      if (sceneDesc) {
        payload.sceneDesc = sceneDesc;
      }
    }

    this.setData({ recommending: true, recommendError: "", peopleError: "" });
    try {
      const result = await recommendPurchase(payload);
      const list = result.items || [];
      if (result.sufficientData === false || !list.length) {
        this.setData({
          recommending: false,
          recommendError: result.insufficientReason || "当前数据不足，无法生成采购推荐",
        });
        return;
      }
      const items = list.map((item, index) => this.buildDraftFromRecommend(item, index));
      const planName = this.data.planName.trim() || (mode === "special" ? "特别采购计划" : "日常采购计划");
      this.setData({
        recommending: false,
        items,
        recommendTips: result.tips || [],
        planName,
        planNameError: "",
        formError: "",
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ recommending: false });
        return;
      }
      this.setData({
        recommending: false,
        recommendError: this.resolveErrorMessage(error, "生成推荐失败，请重试"),
      });
    }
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

  async handleSubmit() {
    if (this.data.submitting || this.data.loading || this.data.loadFailed) {
      return;
    }

    const planName = this.data.planName.trim();
    const sceneDesc = this.data.sceneDesc.trim();
    const fridge = this.data.fridges[this.data.fridgeIndex - 1];

    const fridgeError = !this.data.isEdit && !fridge ? "请选择目标冰箱" : "";
    let planNameError = "";
    if (!planName) {
      planNameError = "请输入方案名称";
    } else if (planName.length > 100) {
      planNameError = "方案名称长度不能超过100";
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

    if (fridgeError || planNameError || formError || hasItemError) {
      this.setData({
        fridgeError,
        planNameError,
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
        await updatePurchasePlan(this.data.planId, {
          planName,
          sceneDesc: sceneDesc || undefined,
          items,
        });
      } else {
        await createPurchasePlan({
          fridgeId: fridge?.id ?? 0,
          planName,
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
