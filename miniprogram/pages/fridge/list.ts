import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import {
  deleteFridge,
  getCapacityStats,
  listMyFridges,
  searchFridges,
  updateFridge,
} from "../../services/fridge";
import type { CapacityStatsVO, FridgeSearchRequest, FridgeUpdateRequest, FridgeVO } from "../../services/fridge";
import { FRIDGE_TYPES, getFridgeTypeName } from "../../utils/fridgeTypes";

interface FridgeCard {
  id: number;
  fridgeName: string;
  fridgeAddress: string;
  remark: string;
  fridgeTypeId?: number;
  fridgeTypeName: string;
  addressText: string;
  totalCapacity?: number;
  capacityText: string;
  itemCount: number;
  hasRate: boolean;
  rate: number;
  rateText: string;
  rateWidth: number;
  rateWarning: boolean;
  isDefault: boolean;
  status: boolean;
}

interface FridgeListData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  partialError: boolean;
  fridgeCount: number;
  avgRate: number;
  avgRateText: string;
  allFridges: FridgeCard[];
  filteredFridges: FridgeCard[];
  hasAnyFridge: boolean;
  hasFilteredFridge: boolean;
  keyword: string;
  typeFilterIndex: number;
  typeFilterOptions: string[];
  typeFilterLabel: string;
  hasFilter: boolean;
  searching: boolean;
  searchError: string;
}

const TYPE_FILTER_OPTIONS = ["全部类型", ...FRIDGE_TYPES.map((item) => item.name)];
const ALL_TYPES_INDEX = 0;

/** 关键词搜索防抖定时器 */
let searchTimer: number | undefined;

function buildCard(fridge: FridgeVO, rawRate: number | undefined): FridgeCard {
  const id = fridge.id ?? 0;
  const hasRate = typeof rawRate === "number";
  const rate = hasRate ? Math.max(0, Math.min(100, rawRate as number)) : 0;
  const address = (fridge.fridgeAddress || "").trim();
  return {
    id,
    fridgeName: fridge.fridgeName || "未命名冰箱",
    fridgeAddress: address,
    remark: (fridge.remark || "").trim(),
    fridgeTypeId: fridge.fridgeTypeId,
    fridgeTypeName: fridge.fridgeTypeName || getFridgeTypeName(fridge.fridgeTypeId),
    addressText: address,
    totalCapacity: fridge.totalCapacity,
    capacityText: typeof fridge.totalCapacity === "number" ? `${fridge.totalCapacity} L` : "未设置",
    itemCount: fridge.itemCount ?? 0,
    hasRate,
    rate,
    rateText: hasRate ? `${rate}%` : "暂无统计",
    rateWidth: hasRate ? rate : 0,
    rateWarning: hasRate && rate >= 80,
    isDefault: fridge.isDefault === true,
    status: fridge.status !== false,
  };
}

function filterCards(cards: FridgeCard[], keyword: string, typeFilterIndex: number): FridgeCard[] {
  const normalizedKeyword = keyword.trim().toLowerCase();
  const typeId = typeFilterIndex > ALL_TYPES_INDEX
    ? FRIDGE_TYPES[typeFilterIndex - 1]?.id
    : undefined;

  return cards.filter((card) => {
    if (typeId !== undefined && card.fridgeTypeId !== typeId) {
      return false;
    }
    if (!normalizedKeyword) {
      return true;
    }
    const searchable = `${card.fridgeName} ${card.fridgeAddress} ${card.remark}`.toLowerCase();
    return searchable.includes(normalizedKeyword);
  });
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    partialError: false,
    fridgeCount: 0,
    avgRate: 0,
    avgRateText: "统计暂不可用",
    allFridges: [],
    filteredFridges: [],
    hasAnyFridge: false,
    hasFilteredFridge: false,
    keyword: "",
    typeFilterIndex: ALL_TYPES_INDEX,
    typeFilterOptions: TYPE_FILTER_OPTIONS,
    typeFilterLabel: "全部类型",
    hasFilter: false,
    searching: false,
    searchError: "",
  } as FridgeListData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadFridges(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadFridges(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadFridges(false);
  },

  async loadFridges(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "", partialError: false });

    const results = await Promise.allSettled([listMyFridges(), getCapacityStats()]);
    for (const result of results) {
      if (result.status === "rejected" && handleAuthError(result.reason)) {
        this.setData({ loading: false });
        return;
      }
    }

    const [fridgeResult, capacityResult] = results;
    if (fridgeResult.status === "rejected" || !Array.isArray(fridgeResult.value)) {
      if (this.data.loaded) {
        this.setData({ loading: false, partialError: true, loadError: "" });
      } else {
        this.setData({
          loading: false,
          loaded: false,
          loadError: "冰箱列表加载失败，请检查网络后重试",
          partialError: false,
        });
      }
      return;
    }

    const capacityFailed = capacityResult.status === "rejected" || !capacityResult.value;
    const stats: CapacityStatsVO = capacityResult.status === "fulfilled" && capacityResult.value
      ? capacityResult.value
      : {};
    const rateMap = new Map<number, number>();
    for (const rate of stats.fridgeRates || []) {
      if (typeof rate.fridgeId === "number" && typeof rate.rate === "number") {
        rateMap.set(rate.fridgeId, rate.rate);
      }
    }

    const previousRateMap = new Map<number, number>();
    for (const card of this.data.allFridges) {
      if (card.hasRate) {
        previousRateMap.set(card.id, card.rate);
      }
    }

    const cards: FridgeCard[] = fridgeResult.value.map((fridge: FridgeVO) => (
      buildCard(fridge, rateMap.get(fridge.id ?? 0) ?? previousRateMap.get(fridge.id ?? 0))
    ));

    cards.sort((left, right) => Number(right.isDefault) - Number(left.isDefault));

    const keyword = this.data.keyword;
    const typeFilterIndex = this.data.typeFilterIndex;
    const filtered = filterCards(cards, keyword, typeFilterIndex);
    const avgRate = capacityFailed ? this.data.avgRate : (stats.avgRate ?? 0);

    this.setData({
      loading: false,
      loaded: true,
      loadError: "",
      partialError: capacityFailed,
      fridgeCount: cards.length,
      avgRate,
      avgRateText: capacityFailed ? (this.data.avgRateText || "统计暂不可用") : `${avgRate}%`,
      allFridges: cards,
      filteredFridges: filtered,
      hasAnyFridge: cards.length > 0,
      hasFilteredFridge: filtered.length > 0,
      hasFilter: keyword.trim().length > 0 || typeFilterIndex > ALL_TYPES_INDEX,
    });

    if (keyword.trim()) {
      void this.runSearch();
    }
  },

  applyFilters(overrides: { keyword?: string; typeFilterIndex?: number }) {
    const keyword = overrides.keyword !== undefined ? overrides.keyword : this.data.keyword;
    const typeFilterIndex = overrides.typeFilterIndex !== undefined
      ? overrides.typeFilterIndex
      : this.data.typeFilterIndex;
    this.setData({
      keyword,
      typeFilterIndex,
      typeFilterLabel: this.data.typeFilterOptions[typeFilterIndex] || "全部类型",
      hasFilter: keyword.trim().length > 0 || typeFilterIndex > ALL_TYPES_INDEX,
      searchError: "",
    });

    if (keyword.trim()) {
      this.scheduleSearch();
      return;
    }

    const filtered = filterCards(this.data.allFridges, keyword, typeFilterIndex);
    this.setData({
      filteredFridges: filtered,
      hasFilteredFridge: filtered.length > 0,
      searching: false,
    });
  },

  scheduleSearch() {
    if (searchTimer !== undefined) {
      clearTimeout(searchTimer);
    }
    searchTimer = setTimeout(() => {
      searchTimer = undefined;
      void this.runSearch();
    }, 300);
  },

  async runSearch() {
    const keyword = this.data.keyword.trim();
    if (!keyword) {
      return;
    }
    const typeId = this.data.typeFilterIndex > ALL_TYPES_INDEX
      ? FRIDGE_TYPES[this.data.typeFilterIndex - 1]?.id
      : undefined;
    const payload: FridgeSearchRequest = { keyword, sortField: "createTime", sortOrder: "desc" };
    if (typeId !== undefined) {
      payload.fridgeTypeId = typeId;
    }

    this.setData({ searching: true, searchError: "" });
    try {
      const list = await searchFridges(payload);
      const rateMap = new Map<number, number>();
      for (const card of this.data.allFridges) {
        if (card.hasRate) {
          rateMap.set(card.id, card.rate);
        }
      }
      const cards = (Array.isArray(list) ? list : []).map((fridge) => (
        buildCard(fridge, rateMap.get(fridge.id ?? 0))
      ));
      this.setData({
        searching: false,
        filteredFridges: cards,
        hasFilteredFridge: cards.length > 0,
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ searching: false });
        return;
      }
      this.setData({
        searching: false,
        searchError: this.resolveErrorMessage(error, "搜索失败，请重试"),
      });
    }
  },

  handleKeywordInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.applyFilters({ keyword: event.detail.value || "" });
  },

  handleClearKeyword() {
    this.applyFilters({ keyword: "" });
  },

  handleTypeChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.detail.value || ALL_TYPES_INDEX);
    this.applyFilters({ typeFilterIndex: Number.isFinite(index) ? index : ALL_TYPES_INDEX });
  },

  handleClearFilters() {
    this.applyFilters({ keyword: "", typeFilterIndex: ALL_TYPES_INDEX });
  },

  findFridgeById(id: number): FridgeCard | undefined {
    return this.data.allFridges.find((item) => item.id === id);
  },

  handleOpenFridge(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: number | string };
    const id = Number(dataset.id);
    if (!id) {
      return;
    }
    wx.navigateTo({ url: `/pages/fridge/detail?id=${id}` });
  },

  handleOpenActions(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: number | string };
    const id = Number(dataset.id);
    const fridge = this.findFridgeById(id);
    if (!fridge) {
      return;
    }
    const actions = ["编辑"];
    if (!fridge.isDefault) {
      actions.push("设为默认");
    }
    actions.push("删除");

    wx.showActionSheet({
      itemList: actions,
      success: (res) => {
        const action = actions[res.tapIndex];
        if (action === "编辑") {
          this.handleEdit(fridge);
        } else if (action === "设为默认") {
          void this.handleSetDefault(fridge);
        } else if (action === "删除") {
          this.handleDelete(fridge);
        }
      },
    });
  },

  handleEdit(fridge: FridgeCard) {
    wx.navigateTo({ url: `/pages/fridge/form?id=${fridge.id}` });
  },

  async handleSetDefault(fridge: FridgeCard) {
    const payload: FridgeUpdateRequest = {
      id: fridge.id,
      fridgeName: fridge.fridgeName,
      isDefault: true,
      fridgeAddress: fridge.fridgeAddress || undefined,
      remark: fridge.remark || undefined,
      totalCapacity: fridge.totalCapacity,
      status: fridge.status,
      fridgeTypeId: fridge.fridgeTypeId,
    };
    wx.showLoading({ title: "设置中", mask: true });
    try {
      await updateFridge(fridge.id, payload);
      wx.hideLoading();
      wx.showToast({ title: "已设为默认", icon: "success" });
      await this.loadFridges(false);
    } catch (error) {
      wx.hideLoading();
      if (handleAuthError(error)) {
        return;
      }
      wx.showToast({ title: this.resolveErrorMessage(error, "设置默认失败"), icon: "none" });
    }
  },

  handleDelete(fridge: FridgeCard) {
    wx.showModal({
      title: "删除冰箱",
      content: `确定要删除冰箱「${fridge.fridgeName}」吗？`,
      confirmText: "删除",
      confirmColor: "#e05353",
      success: (res) => {
        if (res.confirm) {
          void this.executeDelete(fridge);
        }
      },
    });
  },

  async executeDelete(fridge: FridgeCard) {
    wx.showLoading({ title: "删除中", mask: true });
    try {
      await deleteFridge(fridge.id);
      wx.hideLoading();
      wx.showToast({ title: "已删除", icon: "success" });
      await this.loadFridges(false);
    } catch (error) {
      wx.hideLoading();
      if (handleAuthError(error)) {
        return;
      }
      wx.showToast({ title: this.resolveErrorMessage(error, "删除失败，请重试"), icon: "none" });
    }
  },

  handleCreate() {
    const first = this.data.allFridges.length === 0 ? "?first=1" : "";
    wx.navigateTo({ url: `/pages/fridge/form${first}` });
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
