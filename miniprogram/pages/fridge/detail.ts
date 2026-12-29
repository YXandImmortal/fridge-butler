import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getCapacityStats, getFridgeDetail } from "../../services/fridge";
import {
  batchTakeOutItems,
  listItemCategories,
  searchItems,
  takeOutItem,
} from "../../services/item";
import type { ItemCategoryVO, ItemVO } from "../../services/item";
import { getFridgeTypeName } from "../../utils/fridgeTypes";
import { showActionResult } from "../../utils/expFeedback";

interface ItemCard {
  id: number;
  itemName: string;
  itemNum: number;
  selected: boolean;
  quantityText: string;
  unitName: string;
  categoryId?: number;
  categoryName: string;
  storageLocation: string;
  storedDateText: string;
  shelfLifeText: string;
  remark: string;
}

interface FridgeDetailData {
  fridgeId: number;
  loading: boolean;
  loaded: boolean;
  loadError: string;
  fridgeName: string;
  isDefault: boolean;
  status: boolean;
  fridgeTypeName: string;
  addressText: string;
  remark: string;
  capacityText: string;
  itemCount: number;
  hasRate: boolean;
  rate: number;
  rateText: string;
  rateWidth: number;
  rateWarning: boolean;
  allItems: ItemCard[];
  filteredItems: ItemCard[];
  hasItems: boolean;
  hasFilteredItems: boolean;
  keyword: string;
  categoryOptions: string[];
  categories: ItemCategoryVO[];
  categoryIndex: number;
  categoryLabel: string;
  hasFilter: boolean;
  takeOutVisible: boolean;
  takeOutItemId: number;
  takeOutItemName: string;
  takeOutUnitName: string;
  takeOutCurrentNum: number;
  takeOutCurrentText: string;
  takeOutNum: string;
  takeOutError: string;
  takingOut: boolean;
  batchMode: boolean;
  selectedCount: number;
  batchTakingOut: boolean;
}

const ALL_CATEGORIES_INDEX = 0;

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

function buildItemCard(item: ItemVO): ItemCard {
  const itemNum = typeof item.itemNum === "number" ? item.itemNum : 0;
  const unitName = item.unitName || "";
  const storedDate = item.storedDate || "";
  const shelfLifeDays = typeof item.shelfLifeDays === "number" ? item.shelfLifeDays : undefined;
  return {
    id: item.id ?? 0,
    itemName: item.itemName || "未命名物品",
    itemNum,
    selected: false,
    quantityText: `${formatNumber(itemNum)}${unitName ? ` ${unitName}` : ""}`,
    unitName,
    categoryId: item.categoryId,
    categoryName: item.categoryName || "未分类",
    storageLocation: item.storageLocation || "未填写位置",
    storedDateText: storedDate ? `入库 ${storedDate}` : "未填写入库日期",
    shelfLifeText: shelfLifeDays !== undefined ? `保质期 ${shelfLifeDays} 天` : "未设置保质期",
    remark: (item.remark || "").trim(),
  };
}

function filterItems(cards: ItemCard[], keyword: string, categoryId: number | undefined): ItemCard[] {
  const normalizedKeyword = keyword.trim().toLowerCase();
  return cards.filter((card) => {
    if (categoryId !== undefined && card.categoryId !== categoryId) {
      return false;
    }
    if (!normalizedKeyword) {
      return true;
    }
    const searchable = `${card.itemName} ${card.storageLocation} ${card.remark}`.toLowerCase();
    return searchable.includes(normalizedKeyword);
  });
}

Page({
  data: {
    fridgeId: 0,
    loading: false,
    loaded: false,
    loadError: "",
    fridgeName: "冰箱详情",
    isDefault: false,
    status: true,
    fridgeTypeName: "冰箱",
    addressText: "",
    remark: "",
    capacityText: "未设置",
    itemCount: 0,
    hasRate: false,
    rate: 0,
    rateText: "暂无统计",
    rateWidth: 0,
    rateWarning: false,
    allItems: [],
    filteredItems: [],
    hasItems: false,
    hasFilteredItems: false,
    keyword: "",
    categoryOptions: ["全部分类"],
    categories: [],
    categoryIndex: ALL_CATEGORIES_INDEX,
    categoryLabel: "全部分类",
    hasFilter: false,
    takeOutVisible: false,
    takeOutItemId: 0,
    takeOutItemName: "",
    takeOutUnitName: "",
    takeOutCurrentNum: 0,
    takeOutCurrentText: "0",
    takeOutNum: "",
    takeOutError: "",
    takingOut: false,
    batchMode: false,
    selectedCount: 0,
    batchTakingOut: false,
  } as FridgeDetailData,

  onLoad(options: Record<string, string | undefined>) {
    const rawId = options.id ? Number(options.id) : 0;
    const fridgeId = Number.isFinite(rawId) && rawId > 0 ? rawId : 0;
    this.setData({ fridgeId });
  },

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    if (!this.data.fridgeId) {
      wx.showToast({ title: "冰箱参数异常", icon: "none" });
      setTimeout(() => {
        wx.navigateBack({ fail: () => wx.switchTab({ url: "/pages/fridge/list" }) });
      }, 800);
      return;
    }
    void this.loadDetail(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadDetail(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadDetail(false);
  },

  async loadDetail(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    const fridgeId = this.data.fridgeId;
    if (!fridgeId) {
      return;
    }
    this.setData({ loading: true, loadError: "" });

    const results = await Promise.allSettled([
      getFridgeDetail(fridgeId),
      searchItems({ fridgeId, sortField: "storedDate", sortOrder: "desc" }),
      listItemCategories(),
      getCapacityStats(fridgeId),
    ]);
    for (const result of results) {
      if (result.status === "rejected" && handleAuthError(result.reason)) {
        this.setData({ loading: false });
        return;
      }
    }

    const [fridgeResult, itemsResult, categoriesResult, capacityResult] = results;
    if (fridgeResult.status === "rejected") {
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(fridgeResult.reason, "冰箱信息加载失败，请重试"),
      });
      return;
    }
    if (!fridgeResult.value) {
      this.setData({ loading: false, loadError: "冰箱信息加载失败，请重试" });
      return;
    }
    if (itemsResult.status === "rejected") {
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(itemsResult.reason, "物品列表加载失败，请重试"),
      });
      return;
    }
    if (!Array.isArray(itemsResult.value)) {
      this.setData({ loading: false, loadError: "物品列表加载失败，请重试" });
      return;
    }

    const fridge = fridgeResult.value;
    const categories = categoriesResult.status === "fulfilled" && Array.isArray(categoriesResult.value)
      ? categoriesResult.value
      : this.data.categories;
    const capacityStats = capacityResult.status === "fulfilled" && capacityResult.value
      ? capacityResult.value
      : null;
    const matchedRate = capacityStats?.fridgeRates?.find((item) => item.fridgeId === fridgeId)?.rate;
    const hasRate = typeof matchedRate === "number";
    const rate = hasRate ? Math.max(0, Math.min(100, matchedRate as number)) : 0;

    const cards = itemsResult.value.map(buildItemCard);
    const categoryOptions = ["全部分类", ...categories.map((item) => item.categoryName || "未分类")];
    const previousCategoryIndex = this.data.categoryIndex;
    const categoryIndex = previousCategoryIndex > 0 && previousCategoryIndex < categoryOptions.length
      ? previousCategoryIndex
      : ALL_CATEGORIES_INDEX;
    const selectedCategoryId = categoryIndex > ALL_CATEGORIES_INDEX
      ? categories[categoryIndex - 1]?.id
      : undefined;
    const filtered = filterItems(cards, this.data.keyword, selectedCategoryId);
    const address = (fridge.fridgeAddress || "").trim();

    this.setData({
      loading: false,
      loaded: true,
      loadError: "",
      fridgeName: fridge.fridgeName || "未命名冰箱",
      isDefault: fridge.isDefault === true,
      status: fridge.status !== false,
      fridgeTypeName: fridge.fridgeTypeName || getFridgeTypeName(fridge.fridgeTypeId),
      addressText: address,
      remark: (fridge.remark || "").trim(),
      capacityText: typeof fridge.totalCapacity === "number" ? `${fridge.totalCapacity} L` : "未设置",
      itemCount: fridge.itemCount ?? cards.length,
      hasRate,
      rate,
      rateText: hasRate ? `${rate}%` : "暂无统计",
      rateWidth: hasRate ? rate : 0,
      rateWarning: hasRate && rate >= 80,
      allItems: cards,
      filteredItems: filtered,
      hasItems: cards.length > 0,
      hasFilteredItems: filtered.length > 0,
      categoryOptions,
      categoryIndex,
      categoryLabel: categoryOptions[categoryIndex] || "全部分类",
      hasFilter: this.data.keyword.trim().length > 0 || categoryIndex > ALL_CATEGORIES_INDEX,
      categories,
      batchMode: false,
      selectedCount: 0,
    });
  },

  applyFilters(overrides: { keyword?: string; categoryIndex?: number }) {
    const keyword = overrides.keyword !== undefined ? overrides.keyword : this.data.keyword;
    const categoryIndex = overrides.categoryIndex !== undefined
      ? overrides.categoryIndex
      : this.data.categoryIndex;
    const categories = this.data.categories;
    const selectedCategoryId = categoryIndex > ALL_CATEGORIES_INDEX
      ? categories[categoryIndex - 1]?.id
      : undefined;
    const filtered = filterItems(this.data.allItems, keyword, selectedCategoryId);
    this.setData({
      keyword,
      categoryIndex,
      categoryLabel: this.data.categoryOptions[categoryIndex] || "全部分类",
      filteredItems: filtered,
      hasFilteredItems: filtered.length > 0,
      hasFilter: keyword.trim().length > 0 || categoryIndex > ALL_CATEGORIES_INDEX,
    });
  },

  handleKeywordInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.applyFilters({ keyword: event.detail.value || "" });
  },

  handleClearKeyword() {
    this.applyFilters({ keyword: "" });
  },

  handleCategoryChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.detail.value || ALL_CATEGORIES_INDEX);
    this.applyFilters({ categoryIndex: Number.isFinite(index) ? index : ALL_CATEGORIES_INDEX });
  },

  handleClearFilters() {
    this.applyFilters({ keyword: "", categoryIndex: ALL_CATEGORIES_INDEX });
  },

  handleAddItem() {
    wx.navigateTo({ url: `/pages/item/form?fridgeId=${this.data.fridgeId}` });
  },

  handleImageImport() {
    wx.navigateTo({ url: `/pages/item/image-import?fridgeId=${this.data.fridgeId}` });
  },

  handleEnterBatch() {
    if (!this.data.hasItems) {
      return;
    }
    this.setData({ batchMode: true });
  },

  handleExitBatch() {
    if (this.data.batchTakingOut) {
      return;
    }
    const reset = (cards: ItemCard[]) => cards.map((card) => ({ ...card, selected: false }));
    this.setData({
      batchMode: false,
      selectedCount: 0,
      allItems: reset(this.data.allItems),
      filteredItems: reset(this.data.filteredItems),
    });
  },

  handleToggleSelect(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    if (!this.data.batchMode) {
      return;
    }
    const dataset = event.currentTarget.dataset as { id?: number | string };
    const id = Number(dataset.id);
    if (!id) {
      return;
    }
    const toggle = (cards: ItemCard[]) => cards.map((card) => (
      card.id === id ? { ...card, selected: !card.selected } : card
    ));
    const allItems = toggle(this.data.allItems);
    const filteredItems = toggle(this.data.filteredItems);
    this.setData({
      allItems,
      filteredItems,
      selectedCount: allItems.filter((card) => card.selected).length,
    });
  },

  handleBatchTakeOut() {
    if (this.data.batchTakingOut || !this.data.selectedCount) {
      return;
    }
    const selected = this.data.allItems.filter((card) => card.selected);
    if (!selected.length) {
      return;
    }
    wx.showModal({
      title: "批量取出",
      content: `确定要取出选中的 ${selected.length} 件物品的全部数量吗？取出后不可恢复。`,
      confirmText: "取出",
      success: (res) => {
        if (res.confirm) {
          void this.runBatchTakeOut(selected);
        }
      },
    });
  },

  async runBatchTakeOut(selected: ItemCard[]) {
    this.setData({ batchTakingOut: true });
    try {
      const result = await batchTakeOutItems({
        items: selected.map((card) => ({ id: card.id, takeOutNum: card.itemNum })),
      });
      this.setData({ batchTakingOut: false, batchMode: false, selectedCount: 0 });
      showActionResult(result, "已取出");
      void this.loadDetail(true);
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ batchTakingOut: false });
        return;
      }
      this.setData({ batchTakingOut: false });
      wx.showToast({ title: this.resolveErrorMessage(error, "批量取出失败，请重试"), icon: "none" });
    }
  },

  handleEditItem(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: number | string };
    const id = Number(dataset.id);
    if (!id) {
      return;
    }
    wx.navigateTo({ url: `/pages/item/form?id=${id}&fridgeId=${this.data.fridgeId}` });
  },

  findItemById(id: number): ItemCard | undefined {
    return this.data.allItems.find((item) => item.id === id);
  },

  handleOpenTakeOut(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: number | string };
    const id = Number(dataset.id);
    const item = this.findItemById(id);
    if (!item) {
      return;
    }
    this.setData({
      takeOutVisible: true,
      takeOutItemId: item.id,
      takeOutItemName: item.itemName,
      takeOutUnitName: item.unitName,
      takeOutCurrentNum: item.itemNum,
      takeOutCurrentText: item.quantityText,
      takeOutNum: "",
      takeOutError: "",
    });
  },

  handleTakeOutInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ takeOutNum: sanitizeDecimalInput(event.detail.value || ""), takeOutError: "" });
  },

  handleFillAllTakeOut() {
    if (this.data.takingOut) {
      return;
    }
    this.setData({
      takeOutNum: formatNumber(this.data.takeOutCurrentNum),
      takeOutError: "",
    });
  },

  handleCloseTakeOut() {
    if (this.data.takingOut) {
      return;
    }
    this.setData({ takeOutVisible: false, takeOutError: "", takeOutNum: "" });
  },

  async handleTakeOut() {
    if (this.data.takingOut) {
      return;
    }
    const raw = this.data.takeOutNum.trim();
    const takeOutNum = Number(raw);
    if (!raw || !Number.isFinite(takeOutNum) || takeOutNum <= 0) {
      this.setData({ takeOutError: "请输入正确的取出数量" });
      return;
    }
    if (takeOutNum > this.data.takeOutCurrentNum) {
      this.setData({ takeOutError: "取出数量不能超过现有数量" });
      return;
    }

    this.setData({ takingOut: true, takeOutError: "" });
    try {
      const result = await takeOutItem(this.data.takeOutItemId, takeOutNum);
      this.setData({ takingOut: false, takeOutVisible: false, takeOutNum: "" });
      showActionResult(result, "已取出");
      void this.loadDetail(true);
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ takingOut: false });
        return;
      }
      this.setData({
        takingOut: false,
        takeOutError: this.resolveErrorMessage(error, "取出失败，请重试"),
      });
    }
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },

  noop() {
    // 阻止弹层内部点击事件冒泡到遮罩
  },
});
