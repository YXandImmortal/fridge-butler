import { verifyActivationKey } from "../../services/activation";
import { ApiError } from "../../services/request";
import {
  clearLoginSession,
  getLoginSession,
  needsActivation,
  saveLoginSession,
} from "../../services/session";

type ActivationStatus = "checking" | "idle" | "submitting";

interface ActivationPageData {
  topPadding: number;
  status: ActivationStatus;
  keyCode: string;
  errorMessage: string;
}

const LOGIN_ROUTE = "/pages/login/login";
const HOME_ROUTE = "/pages/index/index";
const DEFAULT_TOP_PADDING = 64;
const MAX_KEY_LENGTH = 16;

Page({
  data: {
    topPadding: DEFAULT_TOP_PADDING,
    status: "checking",
    keyCode: "",
    errorMessage: "",
  } as ActivationPageData,

  onLoad() {
    this.initSafeArea();
    this.checkSession();
  },

  initSafeArea() {
    try {
      const windowInfo = typeof wx.getWindowInfo === "function"
        ? wx.getWindowInfo()
        : wx.getSystemInfoSync();
      const statusBarHeight = windowInfo.statusBarHeight || 20;
      this.setData({ topPadding: statusBarHeight + 24 });
    } catch {
      this.setData({ topPadding: DEFAULT_TOP_PADDING });
    }
  },

  checkSession() {
    const session = getLoginSession();
    if (!session) {
      wx.reLaunch({ url: LOGIN_ROUTE });
      return;
    }
    if (!needsActivation(session.user)) {
      wx.reLaunch({ url: HOME_ROUTE });
      return;
    }
    this.setData({ status: "idle" });
  },

  handleKeyInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const raw = event.detail?.value || "";
    const keyCode = raw.replace(/\s+/g, "").toUpperCase().slice(0, MAX_KEY_LENGTH);
    this.setData({ keyCode, errorMessage: "" });
  },

  async handleActivate() {
    if (this.data.status !== "idle") {
      return;
    }
    const keyCode = this.data.keyCode.replace(/\s+/g, "").toUpperCase();
    if (!keyCode) {
      this.setData({ errorMessage: "请输入激活密钥" });
      return;
    }
    if (keyCode.length > MAX_KEY_LENGTH) {
      this.setData({ errorMessage: "激活密钥长度不能超过16位" });
      return;
    }

    this.setData({ status: "submitting", keyCode, errorMessage: "" });
    try {
      const login = await verifyActivationKey(keyCode);
      if (!login || !login.token) {
        throw new Error("激活失败，请重试");
      }
      saveLoginSession(login);
      wx.reLaunch({
        url: HOME_ROUTE,
        fail: () => {
          this.setData({ status: "idle", errorMessage: "页面跳转失败，请重试" });
        },
      });
    } catch (error) {
      if (error instanceof ApiError && error.httpStatus === 401) {
        this.handleSessionExpired();
        return;
      }
      this.setData({
        status: "idle",
        errorMessage: this.resolveErrorMessage(error, "激活失败，请重试"),
      });
    }
  },

  handleSessionExpired() {
    clearLoginSession();
    this.setData({ status: "idle", errorMessage: "" });
    wx.showModal({
      title: "登录已过期",
      content: "请重新登录后再激活账号",
      showCancel: false,
      confirmText: "重新登录",
      success: () => {
        wx.reLaunch({ url: LOGIN_ROUTE });
      },
    });
  },

  handleLogout() {
    if (this.data.status === "submitting") {
      return;
    }
    wx.showModal({
      title: "退出当前账号",
      content: "退出后需要重新登录，确定要退出吗？",
      confirmText: "退出",
      confirmColor: "#e05353",
      success: (res) => {
        if (res.confirm) {
          clearLoginSession();
          wx.reLaunch({ url: LOGIN_ROUTE });
        }
      },
    });
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof ApiError && error.message) {
      return error.message;
    }
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
