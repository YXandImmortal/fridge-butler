import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getFridgeDetail } from "../../services/fridge";
import {
  createItem,
  listItemCategories,
  listItemUnits,
  recognizeItemImage,
} from "../../services/item";
import type {
  ItemCategoryVO,
  ItemCreateRequest,
  ItemCreateResultVO,
  ItemImageRecognitionItemVO,
  ItemUnitVO,
} from "../../services/item";
import { showActionResult } from "../../utils/expFeedback";
import type { ExpFeedbackResult } from "../../utils/expFeedback";
import { ImagePrepareError, chooseImage, formatImageSize, prepareImage } from "../../utils/image";
import type { PreparedImage } from "../../utils/image";

const CATEGORY_PLACEHOLDER = "未选择分类";
const UNIT_PLACEHOLDER = "未选择单位";
const ITEM_NUM_PATTERN = /^\d+(\.\d{1,2})?$/;
const SHELF_LIFE_PATTERN = /^[1-9]\d*$/;

type Stage = "pick" | "ready" | "recognizing" | "review" | "submitting";

interface ReviewItem {
  key: number;
  selected: boolean;
  itemName: string;
  categoryIndex: number;
  unitIndex: number;
  itemNum: string;
  productionDate: string;
  shelfLifeDays: string;
  storageLocation: string;
  remark: string;
  error: string;
}

interface ImageImportData {
  fridgeId: number;
  fridgeName: string;
  today: string;
  loading: boolean;
  loadError: string;
  stage: Stage;
  previewPath: string;
  imageInfo: string;
  recognizeError: string;
  categories: ItemCategoryVO[];
  units: ItemUnitVO[];
  categoryOptions: string[];
  unitOptions: string[];
  items: ReviewItem[];
  selectedCount: number;
  submitting: boolean;
  submitError: string;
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

/** 逐件入库会产生多次奖励，汇总后只提示一次 */
function aggregateRewards(results: ItemCreateResultVO[]): ExpFeedbackResult {
  let expGained = 0;
  let leveledUp = false;
  const badges: Array<{ name?: string }> = [];
  const seen = new Set<string>();

  results.forEach((result) => {
    expGained += typeof result.expGained === "number" ? result.expGained : 0;
    if (result.leveledUp === true) {
      leveledUp = true;
    }
    (result.badgesUnlocked || []).forEach((badge) => {
      const name = (badge?.name || "").trim();
      if (name && !seen.has(name)) {
        seen.add(name);
        badges.push({ name });
      }
    });
  });

  const last = results[results.length - 1];
  return {
    expGained,
    leveledUp,
    currentLevel: last?.currentLevel,
    badgesUnlocked: badges,
  };
}

/** 压缩后的图片只放在内存里，不进 data，避免大字符串参与 setData */
let prepared: PreparedImage | null = null;
let keySeed = 0;

Page({
  data: {
    fridgeId: 0,
    fridgeName: "",
    today: todayText(),
    loading: false,
    loadError: "",
    stage: "pick",
    previewPath: "",
    imageInfo: "",
    recognizeError: "",
    categories: [],
    units: [],
    categoryOptions: [CATEGORY_PLACEHOLDER],
    unitOptions: [UNIT_PLACEHOLDER],
    items: [],
    selectedCount: 0,
    submitting: false,
    submitError: "",
  } as ImageImportData,

  onLoad(options: Record<string, string | undefined>) {
    const rawFridgeId = options.fridgeId ? Number(options.fridgeId) : 0;
    const fridgeId = Number.isFinite(rawFridgeId) && rawFridgeId > 0 ? rawFridgeId : 0;
    this.setData({ fridgeId, today: todayText() });
    wx.setNavigationBarTitle({ title: "拍照入库" });

    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    if (!fridgeId) {
      this.setData({ loadError: "缺少冰箱信息，请返回冰箱详情后重试" });
      return;
    }
    void this.loadBaseData();
  },

  onUnload() {
    prepared = null;
  },

  async loadBaseData() {
    this.setData({ loading: true, loadError: "" });
    try {
      const results = await Promise.allSettled([
        getFridgeDetail(this.data.fridgeId),
        listItemCategories(),
        listItemUnits(),
      ]);
      for (const result of results) {
        if (result.status === "rejected" && handleAuthError(result.reason)) {
          this.setData({ loading: false });
          return;
        }
      }

      const [fridgeResult, categoryResult, unitResult] = results;
      if (fridgeResult.status === "rejected" || !fridgeResult.value) {
        this.setData({
          loading: false,
          loadError: this.resolveErrorMessage(
            fridgeResult.status === "rejected" ? fridgeResult.reason : null,
            "冰箱信息加载失败，请重试",
          ),
        });
        return;
      }

      const categories = categoryResult.status === "fulfilled" && Array.isArray(categoryResult.value)
        ? categoryResult.value
        : [];
      const units = unitResult.status === "fulfilled" && Array.isArray(unitResult.value)
        ? unitResult.value
        : [];

      this.setData({
        loading: false,
        fridgeName: fridgeResult.value.fridgeName || "",
        categories,
        units,
        categoryOptions: [CATEGORY_PLACEHOLDER, ...categories.map((item) => item.categoryName || "未分类")],
        unitOptions: [UNIT_PLACEHOLDER, ...units.map((item) => item.unitName || "未命名单位")],
      });
    } catch (error) {
      this.setData({ loading: false, loadError: this.resolveErrorMessage(error, "加载失败，请重试") });
    }
  },

  handleRetryLoad() {
    void this.loadBaseData();
  },

  getCanvasNode(): Promise<any> {
    return new Promise((resolve, reject) => {
      wx.createSelectorQuery()
        .select("#compress-canvas")
        .fields({ node: true, size: true })
        .exec((res) => {
          const node = res && res[0] ? res[0].node : null;
          if (!node) {
            reject(new ImagePrepareError("当前微信版本不支持图片处理，请升级后重试"));
            return;
          }
          resolve(node);
        });
    });
  },

  async handleChoose(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const sourceType = event.currentTarget.dataset.source === "camera" ? "camera" : "album";
    try {
      const file = await chooseImage(sourceType);
      const canvas = await this.getCanvasNode();
      const result = await prepareImage(file, canvas);
      prepared = result;
      this.setData({
        stage: "ready",
        previewPath: result.tempFilePath,
        imageInfo: `已压缩到 ${formatImageSize(result.bytes)}`,
        recognizeError: "",
        items: [],
        selectedCount: 0,
        submitError: "",
      });
    } catch (error) {
      if (error instanceof ImagePrepareError && error.cancelled) {
        return;
      }
      if (handleAuthError(error)) {
        return;
      }
      wx.showToast({
        title: this.resolveErrorMessage(error, "图片处理失败，请换一张图片"),
        icon: "none",
        duration: 2000,
      });
    }
  },

  handleChangeImage() {
    prepared = null;
    this.setData({
      stage: "pick",
      previewPath: "",
      imageInfo: "",
      recognizeError: "",
      items: [],
      selectedCount: 0,
      submitError: "",
    });
  },

  async handleRecognize() {
    if (!prepared || this.data.stage === "recognizing") {
      return;
    }
    this.setData({ stage: "recognizing", recognizeError: "" });
    try {
      const result = await recognizeItemImage({
        imageBase64: prepared.base64,
        imageMimeType: prepared.mimeType,
        fridgeId: this.data.fridgeId || undefined,
      });
      const recognized = Array.isArray(result.items) ? result.items : [];
      if (result.valid && recognized.length > 0) {
        this.applyItems(recognized.map((item) => this.toReviewItem(item)));
        this.setData({ stage: "review" });
        return;
      }
      this.setData({
        stage: "ready",
        recognizeError: result.message || "没有识别到可入库的物品，换一张更清晰的图片试试",
      });
    } catch (error) {
      this.setData({
        stage: "ready",
        recognizeError: this.resolveErrorMessage(error, "识别失败，请稍后重试"),
      });
      if (handleAuthError(error)) {
        return;
      }
    }
  },

  applyItems(items: ReviewItem[]) {
    this.setData({
      items,
      selectedCount: items.filter((item) => item.selected).length,
      submitError: "",
    });
  },

  toReviewItem(item: ItemImageRecognitionItemVO): ReviewItem {
    const categoryIndex = this.data.categories.findIndex((entry) => entry.id === item.categoryId);
    const unitIndex = this.data.units.findIndex((entry) => entry.id === item.unitId);
    const itemNum = typeof item.itemNum === "number" && item.itemNum > 0 ? item.itemNum : 1;
    keySeed += 1;
    return {
      key: keySeed,
      selected: true,
      itemName: item.itemName || "",
      categoryIndex: categoryIndex >= 0 ? categoryIndex + 1 : 0,
      unitIndex: unitIndex >= 0 ? unitIndex + 1 : 0,
      itemNum: formatNumber(itemNum),
      productionDate: item.productionDate || "",
      shelfLifeDays: typeof item.shelfLifeDays === "number" ? String(item.shelfLifeDays) : "",
      storageLocation: item.storageLocation || "",
      remark: item.remark || "",
      error: "",
    };
  },

  updateItem(index: number, patch: Partial<ReviewItem>) {
    const items = this.data.items.map((item, position) => (
      position === index ? { ...item, ...patch } : item
    ));
    this.applyItems(items);
  },

  handleToggleItem(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const index = Number(event.currentTarget.dataset.index);
    const item = this.data.items[index];
    if (!item) {
      return;
    }
    this.updateItem(index, { selected: !item.selected, error: "" });
  },

  handleNameInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.currentTarget.dataset.index);
    this.updateItem(index, { itemName: event.detail.value || "", error: "" });
  },

  handleCategoryChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.currentTarget.dataset.index);
    const raw = Number(event.detail.value || 0);
    const max = this.data.categoryOptions.length - 1;
    const categoryIndex = Number.isFinite(raw) ? Math.max(0, Math.min(max, raw)) : 0;
    this.updateItem(index, { categoryIndex });
  },

  handleUnitChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.currentTarget.dataset.index);
    const raw = Number(event.detail.value || 0);
    const max = this.data.unitOptions.length - 1;
    const unitIndex = Number.isFinite(raw) ? Math.max(0, Math.min(max, raw)) : 0;
    this.updateItem(index, { unitIndex });
  },

  handleNumInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.currentTarget.dataset.index);
    this.updateItem(index, { itemNum: sanitizeDecimalInput(event.detail.value || ""), error: "" });
  },

  handleProductionDateChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.currentTarget.dataset.index);
    this.updateItem(index, { productionDate: event.detail.value || "" });
  },

  handleClearProductionDate(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const index = Number(event.currentTarget.dataset.index);
    this.updateItem(index, { productionDate: "" });
  },

  handleShelfLifeInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.currentTarget.dataset.index);
    const value = (event.detail.value || "").replace(/\D/g, "").slice(0, 4);
    this.updateItem(index, { shelfLifeDays: value, error: "" });
  },

  handleLocationInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.currentTarget.dataset.index);
    this.updateItem(index, { storageLocation: event.detail.value || "" });
  },

  handleRemarkInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const index = Number(event.currentTarget.dataset.index);
    this.updateItem(index, { remark: event.detail.value || "" });
  },

  handleRemoveItem(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const index = Number(event.currentTarget.dataset.index);
    this.applyItems(this.data.items.filter((_, position) => position !== index));
  },

  handleAddManual() {
    keySeed += 1;
    this.applyItems([
      ...this.data.items,
      {
        key: keySeed,
        selected: true,
        itemName: "",
        categoryIndex: 0,
        unitIndex: 0,
        itemNum: "1",
        productionDate: "",
        shelfLifeDays: "",
        storageLocation: "",
        remark: "",
        error: "",
      },
    ]);
  },

  async handleSubmit() {
    if (this.data.submitting || this.data.stage !== "review") {
      return;
    }
    const fridgeId = this.data.fridgeId;
    if (!fridgeId) {
      this.setData({ submitError: "缺少冰箱信息，请返回冰箱详情后重试" });
      return;
    }

    const items = this.data.items.map((item) => ({ ...item }));
    const targets = items.filter((item) => item.selected);
    if (targets.length === 0) {
      this.setData({ submitError: "请至少勾选一件物品" });
      return;
    }

    let hasInvalid = false;
    items.forEach((item) => {
      if (!item.selected) {
        item.error = "";
        return;
      }
      const name = item.itemName.trim();
      const num = item.itemNum.trim();
      const shelfLife = item.shelfLifeDays.trim();
      if (!name) {
        item.error = "请填写物品名称";
      } else if (name.length > 50) {
        item.error = "物品名称长度不能超过50";
      } else if (!num || !ITEM_NUM_PATTERN.test(num) || Number(num) <= 0) {
        item.error = "数量请输入大于0的数字，最多保留两位小数";
      } else if (shelfLife && !SHELF_LIFE_PATTERN.test(shelfLife)) {
        item.error = "保质期天数请输入正整数";
      } else {
        item.error = "";
      }
      if (item.error) {
        hasInvalid = true;
      }
    });
    if (hasInvalid) {
      this.applyItems(items);
      this.setData({ submitError: "有物品还没填完，请检查标红的条目" });
      return;
    }

    this.setData({ stage: "submitting", submitting: true, submitError: "" });
    const rewards: ItemCreateResultVO[] = [];
    const successKeys = new Set<number>();

    for (const item of targets) {
      const categoryId = item.categoryIndex > 0
        ? this.data.categories[item.categoryIndex - 1]?.id
        : undefined;
      const itemUnitId = item.unitIndex > 0
        ? this.data.units[item.unitIndex - 1]?.id
        : undefined;
      const shelfLife = item.shelfLifeDays.trim();
      const payload: ItemCreateRequest = {
        fridgeId,
        itemName: item.itemName.trim(),
        itemNum: Number(item.itemNum.trim()),
        categoryId,
        itemUnitId,
        storedDate: this.data.today,
        productionDate: item.productionDate || undefined,
        shelfLifeDays: shelfLife ? Number(shelfLife) : undefined,
        storageLocation: item.storageLocation.trim() || undefined,
        remark: item.remark.trim() || undefined,
      };
      try {
        const result = await createItem(payload);
        successKeys.add(item.key);
        rewards.push(result);
      } catch (error) {
        if (handleAuthError(error)) {
          this.setData({ stage: "review", submitting: false });
          return;
        }
        item.error = this.resolveErrorMessage(error, "入库失败，请重试");
      }
    }

    const successCount = rewards.length;
    if (successCount > 0) {
      showActionResult(aggregateRewards(rewards), `已入库 ${successCount} 件`);
    }

    const remaining = items.filter((item) => !successKeys.has(item.key));
    this.applyItems(remaining);
    this.setData({ stage: "review", submitting: false });

    if (remaining.length === 0) {
      setTimeout(() => {
        wx.navigateBack({
          fail: () => {
            wx.switchTab({ url: "/pages/fridge/list" });
          },
        });
      }, 600);
      return;
    }

    const failedCount = remaining.filter((item) => item.error).length;
    if (successCount === 0) {
      this.setData({ submitError: "入库失败，请检查后重试" });
    } else if (failedCount > 0) {
      this.setData({ submitError: `已入库 ${successCount} 件，${failedCount} 件失败，修正后可重新入库` });
    } else {
      this.setData({ submitError: `已入库 ${successCount} 件，还有 ${remaining.length} 件未勾选` });
    }
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
