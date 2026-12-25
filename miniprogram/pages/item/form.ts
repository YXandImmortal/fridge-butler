import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getFridgeDetail } from "../../services/fridge";
import {
  createItem,
  deleteItem,
  listItemCategories,
  listItemUnits,
  recommendItemFields,
  searchItems,
  updateItem,
} from "../../services/item";
import type {
  ItemCategoryVO,
  ItemCreateRequest,
  ItemRecommendationVO,
  ItemUnitVO,
  ItemUpdateRequest,
} from "../../services/item";
import { showActionResult } from "../../utils/expFeedback";

const CATEGORY_PLACEHOLDER = "未选择分类";
const UNIT_PLACEHOLDER = "未选择单位";
const ITEM_NUM_PATTERN = /^\d+(\.\d{1,2})?$/;
const SHELF_LIFE_PATTERN = /^[1-9]\d*$/;

interface ItemFormData {
  isEdit: boolean;
  itemId: number;
  fridgeId: number;
  fridgeName: string;
  loading: boolean;
  loaded: boolean;
  loadError: string;
  loadFailed: boolean;
  submitting: boolean;
  deleting: boolean;
  recommending: boolean;
  recommendError: string;
  recommendMessage: string;
  itemName: string;
  itemNameError: string;
  categoryOptions: string[];
  categories: ItemCategoryVO[];
  categoryIndex: number;
  categoryLabel: string;
  unitOptions: string[];
  units: ItemUnitVO[];
  unitIndex: number;
  unitLabel: string;
  itemNum: string;
  itemNumError: string;
  storageLocation: string;
  locationError: string;
  storedDate: string;
  productionDate: string;
  shelfLifeDays: string;
  shelfLifeError: string;
  remark: string;
  remarkLength: number;
  remarkError: string;
  formError: string;
}

function todayText(): string {
  const now = new Date();
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

function formatNumber(value: number): string {
  return String(Math.round(value * 100) / 100);
}

function sanitizeDecimalInput(raw: string): string {
  const filtered = raw.replace(/[^\d.]/g, "");
  const dotIndex = filtered.indexOf(".");
  if (dotIndex < 0) {
    return filtered.slice(0, 8);
  }
  const integerPart = filtered.slice(0, dotIndex).slice(0, 6);
  const decimalPart = filtered.slice(dotIndex + 1).replace(/\./g, "").slice(0, 2);
  return `${integerPart || "0"}.${decimalPart}`;
}

Page({
  data: {
    isEdit: false,
    itemId: 0,
    fridgeId: 0,
    fridgeName: "",
    loading: false,
    loaded: false,
    loadError: "",
    loadFailed: false,
    submitting: false,
    deleting: false,
    recommending: false,
    recommendError: "",
    recommendMessage: "",
    itemName: "",
    itemNameError: "",
    categoryOptions: [CATEGORY_PLACEHOLDER],
    categories: [],
    categoryIndex: 0,
    categoryLabel: CATEGORY_PLACEHOLDER,
    unitOptions: [UNIT_PLACEHOLDER],
    units: [],
    unitIndex: 0,
    unitLabel: UNIT_PLACEHOLDER,
    itemNum: "",
    itemNumError: "",
    storageLocation: "",
    locationError: "",
    storedDate: todayText(),
    productionDate: "",
    shelfLifeDays: "",
    shelfLifeError: "",
    remark: "",
    remarkLength: 0,
    remarkError: "",
    formError: "",
  } as ItemFormData,

  onLoad(options: Record<string, string | undefined>) {
    const rawId = options.id ? Number(options.id) : 0;
    const isEdit = Number.isFinite(rawId) && rawId > 0;
    const rawFridgeId = options.fridgeId ? Number(options.fridgeId) : 0;
    const fridgeId = Number.isFinite(rawFridgeId) && rawFridgeId > 0 ? rawFridgeId : 0;

    this.setData({
      isEdit,
      itemId: isEdit ? rawId : 0,
      fridgeId,
      storedDate: todayText(),
    });
    wx.setNavigationBarTitle({ title: isEdit ? "编辑物品" : "新增物品" });

    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    if (!fridgeId) {
      this.setData({
        loadFailed: true,
        loadError: "缺少冰箱信息，请返回冰箱详情后重试",
      });
      return;
    }
    void this.loadForm();
  },

  async loadForm() {
    const { fridgeId, isEdit, itemId } = this.data;
    this.setData({ loading: true, loadError: "", loadFailed: false });
    try {
      const results = await Promise.allSettled([
        getFridgeDetail(fridgeId),
        listItemCategories(),
        listItemUnits(),
        isEdit ? searchItems({ fridgeId }) : Promise.resolve([]),
      ]);
      for (const result of results) {
        if (result.status === "rejected" && handleAuthError(result.reason)) {
          this.setData({ loading: false });
          return;
        }
      }

      const [fridgeResult, categoryResult, unitResult, itemResult] = results;
      if (fridgeResult.status === "rejected") {
        this.setData({
          loading: false,
          loadFailed: true,
          loadError: this.resolveErrorMessage(fridgeResult.reason, "冰箱信息加载失败，请重试"),
        });
        return;
      }
      if (!fridgeResult.value) {
        this.setData({ loading: false, loadFailed: true, loadError: "冰箱信息加载失败，请重试" });
        return;
      }
      const categories = categoryResult.status === "fulfilled" && Array.isArray(categoryResult.value)
        ? categoryResult.value
        : [];
      const units = unitResult.status === "fulfilled" && Array.isArray(unitResult.value)
        ? unitResult.value
        : [];
      const categoryOptions = [CATEGORY_PLACEHOLDER, ...categories.map((item) => item.categoryName || "未分类")];
      const unitOptions = [UNIT_PLACEHOLDER, ...units.map((item) => item.unitName || "未命名单位")];

      let itemName = "";
      let itemNum = "";
      let storageLocation = "";
      let storedDate = todayText();
      let productionDate = "";
      let shelfLifeDays = "";
      let remark = "";
      let categoryIndex = 0;
      let unitIndex = 0;

      if (isEdit) {
        if (itemResult.status === "rejected") {
          this.setData({
            loading: false,
            loadFailed: true,
            loadError: this.resolveErrorMessage(itemResult.reason, "物品信息加载失败，请重试"),
          });
          return;
        }
        if (!Array.isArray(itemResult.value)) {
          this.setData({ loading: false, loadFailed: true, loadError: "物品信息加载失败，请重试" });
          return;
        }
        const found = itemResult.value.find((item) => item.id === itemId);
        if (!found) {
          this.setData({
            loading: false,
            loadFailed: true,
            loadError: "物品不存在或已被删除",
          });
          return;
        }
        itemName = found.itemName || "";
        itemNum = typeof found.itemNum === "number" ? formatNumber(found.itemNum) : "";
        storageLocation = found.storageLocation || "";
        storedDate = found.storedDate || todayText();
        productionDate = found.productionDate || "";
        shelfLifeDays = typeof found.shelfLifeDays === "number" ? String(found.shelfLifeDays) : "";
        remark = found.remark || "";
        const foundCategory = categories.findIndex((item) => item.id === found.categoryId);
        categoryIndex = foundCategory >= 0 ? foundCategory + 1 : 0;
        const foundUnit = units.findIndex((item) => item.id === found.itemUnitId);
        unitIndex = foundUnit >= 0 ? foundUnit + 1 : 0;
      }

      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        loadFailed: false,
        fridgeName: fridgeResult.value.fridgeName || "",
        categories,
        categoryOptions,
        categoryIndex,
        categoryLabel: categoryOptions[categoryIndex] || CATEGORY_PLACEHOLDER,
        units,
        unitOptions,
        unitIndex,
        unitLabel: unitOptions[unitIndex] || UNIT_PLACEHOLDER,
        itemName,
        itemNum,
        storageLocation,
        storedDate,
        productionDate,
        shelfLifeDays,
        remark,
        remarkLength: remark.length,
        itemNameError: "",
        itemNumError: "",
        locationError: "",
        shelfLifeError: "",
        remarkError: "",
        formError: "",
      });
    } catch (error) {
      this.setData({
        loading: false,
        loadFailed: true,
        loadError: this.resolveErrorMessage(error, "加载失败，请重试"),
      });
    }
  },

  handleRetryLoad() {
    void this.loadForm();
  },

  handleNameInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({
      itemName: event.detail.value || "",
      itemNameError: "",
      recommendError: "",
      recommendMessage: "",
    });
  },

  async handleRecommend() {
    if (this.data.recommending || !this.data.loaded) {
      return;
    }
    const itemName = this.data.itemName.trim();
    if (!itemName) {
      this.setData({ itemNameError: "请先输入物品名称", recommendError: "", recommendMessage: "" });
      return;
    }
    if (itemName.length > 50) {
      this.setData({ itemNameError: "物品名称长度不能超过50", recommendError: "", recommendMessage: "" });
      return;
    }

    this.setData({ recommending: true, recommendError: "", recommendMessage: "", itemNameError: "" });
    try {
      const result = await recommendItemFields({
        itemName,
        fridgeId: this.data.fridgeId || undefined,
      });
      if (result.valid === false) {
        this.setData({
          recommending: false,
          recommendError: result.message || "这看起来不是能放进冰箱的物品",
        });
        return;
      }
      this.applyRecommendation(result);
      this.setData({ recommending: false });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ recommending: false });
        return;
      }
      this.setData({
        recommending: false,
        recommendError: this.resolveErrorMessage(error, "AI 推荐失败，请重试"),
      });
    }
  },

  applyRecommendation(result: ItemRecommendationVO) {
    const patch: Partial<ItemFormData> = {
      recommendMessage: result.message || "已填入推荐内容",
    };
    if (result.itemName) {
      patch.itemName = result.itemName;
      patch.itemNameError = "";
    }
    if (result.categoryId !== undefined) {
      const categoryIndex = this.data.categories.findIndex((item) => item.id === result.categoryId);
      if (categoryIndex >= 0) {
        patch.categoryIndex = categoryIndex + 1;
        patch.categoryLabel = this.data.categoryOptions[categoryIndex + 1] || CATEGORY_PLACEHOLDER;
      }
    }
    if (result.unitId !== undefined) {
      const unitIndex = this.data.units.findIndex((item) => item.id === result.unitId);
      if (unitIndex >= 0) {
        patch.unitIndex = unitIndex + 1;
        patch.unitLabel = this.data.unitOptions[unitIndex + 1] || UNIT_PLACEHOLDER;
      }
    }
    if (result.storageLocation) {
      patch.storageLocation = result.storageLocation;
      patch.locationError = "";
    }
    if (result.storedDate) {
      patch.storedDate = result.storedDate;
    }
    this.setData(patch);
  },

  handleCategoryChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const rawIndex = Number(event.detail.value || 0);
    const maxIndex = this.data.categoryOptions.length - 1;
    const categoryIndex = Number.isFinite(rawIndex) ? Math.max(0, Math.min(maxIndex, rawIndex)) : 0;
    this.setData({
      categoryIndex,
      categoryLabel: this.data.categoryOptions[categoryIndex] || CATEGORY_PLACEHOLDER,
    });
  },

  handleUnitChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const rawIndex = Number(event.detail.value || 0);
    const maxIndex = this.data.unitOptions.length - 1;
    const unitIndex = Number.isFinite(rawIndex) ? Math.max(0, Math.min(maxIndex, rawIndex)) : 0;
    this.setData({
      unitIndex,
      unitLabel: this.data.unitOptions[unitIndex] || UNIT_PLACEHOLDER,
    });
  },

  handleNumInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({
      itemNum: sanitizeDecimalInput(event.detail.value || ""),
      itemNumError: "",
    });
  },

  handleLocationInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ storageLocation: event.detail.value || "", locationError: "" });
  },

  handleStoredDateChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ storedDate: event.detail.value || todayText() });
  },

  handleProductionDateChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ productionDate: event.detail.value || "" });
  },

  handleClearProductionDate() {
    this.setData({ productionDate: "" });
  },

  handleShelfLifeInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const value = (event.detail.value || "").replace(/\D/g, "").slice(0, 4);
    this.setData({ shelfLifeDays: value, shelfLifeError: "" });
  },

  handleRemarkInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const remark = event.detail.value || "";
    this.setData({ remark, remarkLength: remark.length, remarkError: "" });
  },

  async handleSubmit() {
    if (this.data.submitting || this.data.loading || this.data.deleting) {
      return;
    }
    if (!this.data.loaded || this.data.loadFailed) {
      return;
    }

    const itemName = this.data.itemName.trim();
    const itemNumRaw = this.data.itemNum.trim();
    const storageLocation = this.data.storageLocation.trim();
    const shelfLifeRaw = this.data.shelfLifeDays.trim();
    const remark = this.data.remark.trim();

    let itemNameError = "";
    let itemNumError = "";
    let locationError = "";
    let shelfLifeError = "";
    let remarkError = "";

    if (!itemName) {
      itemNameError = "请输入物品名称";
    } else if (itemName.length > 50) {
      itemNameError = "物品名称长度不能超过50";
    }
    if (!itemNumRaw || !ITEM_NUM_PATTERN.test(itemNumRaw) || Number(itemNumRaw) <= 0) {
      itemNumError = "数量请输入大于0的数字，最多保留两位小数";
    }
    if (storageLocation.length > 50) {
      locationError = "存储位置长度不能超过50";
    }
    if (shelfLifeRaw && !SHELF_LIFE_PATTERN.test(shelfLifeRaw)) {
      shelfLifeError = "保质期天数请输入正整数";
    }
    if (remark.length > 255) {
      remarkError = "备注长度不能超过255";
    }

    if (itemNameError || itemNumError || locationError || shelfLifeError || remarkError) {
      this.setData({
        itemNameError,
        itemNumError,
        locationError,
        shelfLifeError,
        remarkError,
        formError: "",
      });
      return;
    }

    const categoryId = this.data.categoryIndex > 0
      ? this.data.categories[this.data.categoryIndex - 1]?.id
      : undefined;
    const itemUnitId = this.data.unitIndex > 0
      ? this.data.units[this.data.unitIndex - 1]?.id
      : undefined;
    const basePayload = {
      itemName,
      itemUnitId,
      storedDate: this.data.storedDate || undefined,
      productionDate: this.data.productionDate || undefined,
      shelfLifeDays: shelfLifeRaw ? Number(shelfLifeRaw) : undefined,
      categoryId,
      itemNum: Number(itemNumRaw),
      remark: remark || undefined,
      storageLocation: storageLocation || undefined,
    };

    this.setData({ submitting: true, formError: "" });
    try {
      let result: Awaited<ReturnType<typeof createItem>> | null = null;
      if (this.data.isEdit) {
        const payload: ItemUpdateRequest = { id: this.data.itemId, ...basePayload };
        await updateItem(payload);
      } else {
        const payload: ItemCreateRequest = { fridgeId: this.data.fridgeId, ...basePayload };
        result = await createItem(payload);
      }
      showActionResult(result, this.data.isEdit ? "已保存" : "已存放");
      setTimeout(() => {
        wx.navigateBack({
          fail: () => {
            wx.switchTab({ url: "/pages/fridge/list" });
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

  handleDelete() {
    if (!this.data.isEdit || this.data.submitting || this.data.deleting) {
      return;
    }
    const name = this.data.itemName.trim() || "这件物品";
    wx.showModal({
      title: "删除物品",
      content: `确定要删除「${name}」吗？`,
      confirmText: "删除",
      confirmColor: "#e05353",
      success: (res) => {
        if (res.confirm) {
          void this.executeDelete();
        }
      },
    });
  },

  async executeDelete() {
    this.setData({ deleting: true, formError: "" });
    try {
      await deleteItem(this.data.itemId);
      wx.showToast({ title: "已删除", icon: "success", duration: 1200 });
      setTimeout(() => {
        wx.navigateBack({
          fail: () => {
            wx.switchTab({ url: "/pages/fridge/list" });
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

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
