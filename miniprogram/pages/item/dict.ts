import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import {
  createItemCategory,
  createItemUnit,
  createUnitType,
  deleteItemCategory,
  deleteItemUnit,
  deleteUnitType,
  listItemCategories,
  listItemUnits,
  listUnitTypes,
  updateItemCategory,
  updateItemUnit,
  updateUnitType,
} from "../../services/item";
import type { ItemCategoryVO, ItemUnitVO, UnitTypeVO } from "../../services/item";

interface CategoryItem {
  id: number;
  name: string;
}

interface UnitItem {
  id: number;
  name: string;
  system: boolean;
}

interface UnitTypeItem {
  id: number;
  name: string;
  unitCount: number;
  units: UnitItem[];
}

interface DictData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  submitting: boolean;
  activeTab: "category" | "unit";
  customCategories: CategoryItem[];
  systemCategories: CategoryItem[];
  systemExpanded: boolean;
  customUnitTypes: UnitTypeItem[];
  systemUnitTypes: UnitTypeItem[];
  expandedTypeId: number;
}

const CATEGORY_NAME_MAX = 30;
const UNIT_TYPE_NAME_MAX = 20;
const UNIT_NAME_MAX = 20;

function toCategoryItem(category: ItemCategoryVO): CategoryItem {
  return { id: category.id ?? 0, name: category.categoryName || "未命名分类" };
}

function buildUnitTypes(types: UnitTypeVO[], units: ItemUnitVO[]): { custom: UnitTypeItem[]; system: UnitTypeItem[] } {
  const custom: UnitTypeItem[] = [];
  const system: UnitTypeItem[] = [];
  for (const type of types) {
    const id = type.id ?? 0;
    if (!id) {
      continue;
    }
    const typeUnits: UnitItem[] = units
      .filter((unit) => unit.unitTypeId === id)
      .map((unit) => ({
        id: unit.id ?? 0,
        name: unit.unitName || "未命名单位",
        system: unit.isSystemDefault === true,
      }));
    const item: UnitTypeItem = {
      id,
      name: type.unitTypeName || "未命名分类",
      unitCount: typeUnits.length,
      units: typeUnits,
    };
    if (type.isSystemDefault === true) {
      system.push(item);
    } else {
      custom.push(item);
    }
  }
  return { custom, system };
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    submitting: false,
    activeTab: "category",
    customCategories: [],
    systemCategories: [],
    systemExpanded: false,
    customUnitTypes: [],
    systemUnitTypes: [],
    expandedTypeId: 0,
  } as DictData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadDict(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadDict(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadDict(false);
  },

  async loadDict(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "" });
    try {
      const [categories, unitTypes, units] = await Promise.all([
        listItemCategories(),
        listUnitTypes(),
        listItemUnits(),
      ]);
      const categoryList = Array.isArray(categories) ? categories : [];
      const customCategories = categoryList
        .filter((item) => item.isSystemDefault !== true)
        .map(toCategoryItem);
      const systemCategories = categoryList
        .filter((item) => item.isSystemDefault === true)
        .map(toCategoryItem);
      const { custom, system } = buildUnitTypes(
        Array.isArray(unitTypes) ? unitTypes : [],
        Array.isArray(units) ? units : [],
      );
      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        customCategories,
        systemCategories,
        customUnitTypes: custom,
        systemUnitTypes: system,
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "分类与单位加载失败，请重试"),
      });
    }
  },

  handleTabChange(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { tab?: string };
    const activeTab = dataset.tab === "unit" ? "unit" : "category";
    this.setData({ activeTab, expandedTypeId: 0 });
  },

  handleToggleSystem() {
    this.setData({ systemExpanded: !this.data.systemExpanded });
  },

  handleToggleType(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { id?: number | string };
    const id = Number(dataset.id);
    if (!id) {
      return;
    }
    this.setData({ expandedTypeId: this.data.expandedTypeId === id ? 0 : id });
  },

  readDataset(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as {
      id?: number | string;
      name?: string;
      typeId?: number | string;
    };
    return {
      id: Number(dataset.id) || 0,
      name: dataset.name || "",
      typeId: Number(dataset.typeId) || 0,
    };
  },

  promptName(options: {
    title: string;
    placeholder: string;
    value?: string;
    maxLength: number;
    onConfirm: (name: string) => Promise<void>;
  }) {
    wx.showModal({
      title: options.title,
      editable: true,
      placeholderText: options.placeholder,
      content: options.value || "",
      confirmText: "保存",
      success: (res) => {
        if (!res.confirm) {
          return;
        }
        const name = (res.content || "").trim();
        if (!name) {
          wx.showToast({ title: "名称不能为空", icon: "none" });
          return;
        }
        if (name.length > options.maxLength) {
          wx.showToast({ title: `名称长度不能超过${options.maxLength}`, icon: "none" });
          return;
        }
        void this.runAction(() => options.onConfirm(name));
      },
    });
  },

  confirmDelete(options: { title: string; content: string; onConfirm: () => Promise<void> }) {
    wx.showModal({
      title: options.title,
      content: options.content,
      confirmText: "删除",
      confirmColor: "#e05353",
      success: (res) => {
        if (res.confirm) {
          void this.runAction(options.onConfirm);
        }
      },
    });
  },

  async runAction(action: () => Promise<void>) {
    if (this.data.submitting) {
      return;
    }
    this.setData({ submitting: true });
    try {
      await action();
      wx.showToast({ title: "已保存", icon: "success", duration: 1000 });
      await this.loadDict(true);
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ submitting: false });
        return;
      }
      wx.showToast({ title: this.resolveErrorMessage(error, "操作失败，请重试"), icon: "none" });
    } finally {
      this.setData({ submitting: false });
    }
  },

  // ---------- 物品分类 ----------
  handleCreateCategory() {
    this.promptName({
      title: "新建分类",
      placeholder: "例如：冷冻食品、调味品",
      maxLength: CATEGORY_NAME_MAX,
      onConfirm: (name) => createItemCategory({ categoryName: name }).then(() => undefined),
    });
  },

  handleEditCategory(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const { id, name } = this.readDataset(event);
    if (!id) {
      return;
    }
    this.promptName({
      title: "修改分类名称",
      placeholder: "请输入分类名称",
      value: name,
      maxLength: CATEGORY_NAME_MAX,
      onConfirm: (nextName) => updateItemCategory({ id, categoryName: nextName }),
    });
  },

  handleDeleteCategory(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const { id, name } = this.readDataset(event);
    if (!id) {
      return;
    }
    this.confirmDelete({
      title: "删除分类",
      content: `确定要删除分类「${name}」吗？删除后无法恢复，且会影响该分类下的物品。`,
      onConfirm: () => deleteItemCategory(id),
    });
  },

  // ---------- 单位分类 ----------
  handleCreateUnitType() {
    this.promptName({
      title: "新建单位分类",
      placeholder: "例如：重量、容量、数量",
      maxLength: UNIT_TYPE_NAME_MAX,
      onConfirm: (name) => createUnitType({ typeName: name }).then(() => undefined),
    });
  },

  handleEditUnitType(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const { id, name } = this.readDataset(event);
    if (!id) {
      return;
    }
    this.promptName({
      title: "修改单位分类名称",
      placeholder: "请输入单位分类名称",
      value: name,
      maxLength: UNIT_TYPE_NAME_MAX,
      onConfirm: (nextName) => updateUnitType({ id, typeName: nextName }),
    });
  },

  handleDeleteUnitType(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const { id, name } = this.readDataset(event);
    if (!id) {
      return;
    }
    this.confirmDelete({
      title: "删除单位分类",
      content: `确定要删除单位分类「${name}」吗？删除后无法恢复，且会影响使用该分类下单位的物品。`,
      onConfirm: () => deleteUnitType(id),
    });
  },

  // ---------- 单位 ----------
  handleCreateUnit(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const { typeId } = this.readDataset(event);
    if (!typeId) {
      return;
    }
    this.promptName({
      title: "新建单位",
      placeholder: "例如：克、毫升",
      maxLength: UNIT_NAME_MAX,
      onConfirm: (name) => createItemUnit({ unitName: name, unitTypeId: typeId }).then(() => undefined),
    });
  },

  handleEditUnit(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const { id, name, typeId } = this.readDataset(event);
    if (!id || !typeId) {
      return;
    }
    this.promptName({
      title: "修改单位名称",
      placeholder: "请输入单位名称",
      value: name,
      maxLength: UNIT_NAME_MAX,
      onConfirm: (nextName) => updateItemUnit({ id, unitName: nextName, unitTypeId: typeId }),
    });
  },

  handleDeleteUnit(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const { id, name } = this.readDataset(event);
    if (!id) {
      return;
    }
    this.confirmDelete({
      title: "删除单位",
      content: `确定要删除单位「${name}」吗？删除后无法恢复，且会影响使用该单位的物品。`,
      onConfirm: () => deleteItemUnit(id),
    });
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
