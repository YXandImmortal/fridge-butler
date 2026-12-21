import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import {
  createFridge,
  getFridgeDetail,
  updateFridge,
} from "../../services/fridge";
import type { FridgeCreateRequest, FridgeUpdateRequest } from "../../services/fridge";
import { FRIDGE_TYPES } from "../../utils/fridgeTypes";

const FRIDGE_TYPE_OPTIONS = ["未选择类型", ...FRIDGE_TYPES.map((item) => item.name)];

interface FridgeFormData {
  isEdit: boolean;
  fridgeId: number;
  loading: boolean;
  loadError: string;
  loadFailed: boolean;
  submitting: boolean;
  fridgeName: string;
  fridgeNameError: string;
  fridgeTypeOptions: string[];
  fridgeTypeIndex: number;
  fridgeTypeLabel: string;
  totalCapacity: string;
  totalCapacityError: string;
  fridgeAddress: string;
  addressError: string;
  remark: string;
  remarkLength: number;
  remarkError: string;
  isDefault: boolean;
  status: boolean;
  formError: string;
}

Page({
  data: {
    isEdit: false,
    fridgeId: 0,
    loading: false,
    loadError: "",
    loadFailed: false,
    submitting: false,
    fridgeName: "",
    fridgeNameError: "",
    fridgeTypeOptions: FRIDGE_TYPE_OPTIONS,
    fridgeTypeIndex: 0,
    fridgeTypeLabel: FRIDGE_TYPE_OPTIONS[0],
    totalCapacity: "",
    totalCapacityError: "",
    fridgeAddress: "",
    addressError: "",
    remark: "",
    remarkLength: 0,
    remarkError: "",
    isDefault: false,
    status: true,
    formError: "",
  } as FridgeFormData,

  onLoad(options: Record<string, string | undefined>) {
    const rawId = options.id ? Number(options.id) : 0;
    const isEdit = Number.isFinite(rawId) && rawId > 0;
    const firstDefault = !isEdit && options.first === "1";

    this.setData({
      isEdit,
      fridgeId: isEdit ? rawId : 0,
      isDefault: firstDefault,
    });
    wx.setNavigationBarTitle({ title: isEdit ? "编辑冰箱" : "新建冰箱" });

    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    if (isEdit) {
      void this.loadDetail();
    }
  },

  async loadDetail() {
    this.setData({ loading: true, loadError: "", loadFailed: false });
    try {
      const detail = await getFridgeDetail(this.data.fridgeId);
      const typeIndex = detail.fridgeTypeId !== undefined && detail.fridgeTypeId !== null
        ? FRIDGE_TYPES.findIndex((item) => item.id === detail.fridgeTypeId)
        : -1;
      const fridgeTypeIndex = typeIndex >= 0 ? typeIndex + 1 : 0;
      this.setData({
        loading: false,
        loadError: "",
        loadFailed: false,
        fridgeName: detail.fridgeName || "",
        fridgeTypeIndex,
        fridgeTypeLabel: FRIDGE_TYPE_OPTIONS[fridgeTypeIndex] || FRIDGE_TYPE_OPTIONS[0],
        totalCapacity: typeof detail.totalCapacity === "number" ? String(detail.totalCapacity) : "",
        fridgeAddress: detail.fridgeAddress || "",
        remark: detail.remark || "",
        remarkLength: (detail.remark || "").length,
        isDefault: detail.isDefault === true,
        status: detail.status !== false,
        fridgeNameError: "",
        totalCapacityError: "",
        addressError: "",
        remarkError: "",
        formError: "",
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "冰箱信息加载失败，请重试"),
        loadFailed: true,
      });
    }
  },

  handleRetryLoad() {
    void this.loadDetail();
  },

  handleNameInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ fridgeName: event.detail.value || "", fridgeNameError: "" });
  },

  handleTypeChange(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const rawIndex = Number(event.detail.value || 0);
    const maxIndex = FRIDGE_TYPE_OPTIONS.length - 1;
    const fridgeTypeIndex = Number.isFinite(rawIndex)
      ? Math.max(0, Math.min(maxIndex, rawIndex))
      : 0;
    this.setData({
      fridgeTypeIndex,
      fridgeTypeLabel: FRIDGE_TYPE_OPTIONS[fridgeTypeIndex],
    });
  },

  handleCapacityInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ totalCapacity: event.detail.value || "", totalCapacityError: "" });
  },

  handleAddressInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ fridgeAddress: event.detail.value || "", addressError: "" });
  },

  handleRemarkInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const remark = event.detail.value || "";
    this.setData({ remark, remarkLength: remark.length, remarkError: "" });
  },

  handleDefaultChange(event: WechatMiniprogram.CustomEvent<{ value: boolean }>) {
    this.setData({ isDefault: Boolean(event.detail.value) });
  },

  handleStatusChange(event: WechatMiniprogram.CustomEvent<{ value: boolean }>) {
    this.setData({ status: Boolean(event.detail.value) });
  },

  async handleSubmit() {
    if (this.data.submitting || this.data.loading) {
      return;
    }
    if (this.data.isEdit && this.data.loadError) {
      return;
    }

    const fridgeName = this.data.fridgeName.trim();
    const capacityRaw = this.data.totalCapacity.trim();
    const address = this.data.fridgeAddress.trim();
    const remark = this.data.remark.trim();

    let fridgeNameError = "";
    let totalCapacityError = "";
    let addressError = "";
    let remarkError = "";

    if (!fridgeName) {
      fridgeNameError = "请输入冰箱名称";
    } else if (fridgeName.length > 30) {
      fridgeNameError = "冰箱名称长度不能超过30";
    }
    if (capacityRaw) {
      if (!/^\d+$/.test(capacityRaw) || Number(capacityRaw) <= 0) {
        totalCapacityError = "总容量请输入大于0的整数";
      }
    }
    if (address.length > 200) {
      addressError = "地址长度不能超过200";
    }
    if (remark.length > 200) {
      remarkError = "备注长度不能超过200";
    }

    if (fridgeNameError || totalCapacityError || addressError || remarkError) {
      this.setData({
        fridgeNameError,
        totalCapacityError,
        addressError,
        remarkError,
        formError: "",
      });
      return;
    }

    const typeIndex = this.data.fridgeTypeIndex;
    const fridgeTypeId = typeIndex > 0 ? FRIDGE_TYPES[typeIndex - 1]?.id : undefined;
    const totalCapacity = capacityRaw ? Number(capacityRaw) : undefined;
    const fridgeAddress = address || undefined;
    const remarkValue = remark || undefined;

    this.setData({ submitting: true, formError: "" });
    try {
      if (this.data.isEdit) {
        const payload: FridgeUpdateRequest = {
          id: this.data.fridgeId,
          fridgeName,
          isDefault: this.data.isDefault,
          fridgeAddress,
          remark: remarkValue,
          totalCapacity,
          status: this.data.status,
          fridgeTypeId,
        };
        await updateFridge(this.data.fridgeId, payload);
      } else {
        const payload: FridgeCreateRequest = {
          fridgeName,
          fridgeAddress,
          remark: remarkValue,
          fridgeTypeId,
          totalCapacity,
          isDefault: this.data.isDefault,
        };
        await createFridge(payload);
      }

      wx.showToast({
        title: this.data.isEdit ? "已保存" : "创建成功",
        icon: "success",
        duration: 1200,
      });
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

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
