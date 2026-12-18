import { wechatLogin, bindPhoneAndLogin } from "../../services/auth";
import type { LoginVO } from "../../services/auth";
import { saveLoginSession, getLoginSession, clearLoginSession, needsActivation } from "../../services/session";
import { ApiError } from "../../services/request";

type LoginStatus = "restoring" | "idle" | "loggingIn" | "needBindPhone" | "bindingPhone";

interface LoginPageData {
  topPadding: number;
  status: LoginStatus;
  errorMessage: string;
  sheetError: string;
  bindTicket: string;
  bindTicketExpireTime: number;
}

interface PhoneNumberEventDetail {
  errMsg?: string;
  code?: string;
}

const HOME_ROUTE = "/pages/index/index";
const ACTIVATION_ROUTE = "/pages/activation/activation";
const DEFAULT_TOP_PADDING = 64;

Page({
  data: {
    topPadding: DEFAULT_TOP_PADDING,
    status: "restoring",
    errorMessage: "",
    sheetError: "",
    bindTicket: "",
    bindTicketExpireTime: 0,
  } as LoginPageData,

  onLoad() {
    this.initSafeArea();
    this.restoreSession();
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

  restoreSession() {
    const session = getLoginSession();
    if (session) {
      wx.reLaunch({ url: needsActivation(session.user) ? ACTIVATION_ROUTE : HOME_ROUTE });
      return;
    }
    this.setData({ status: "idle" });
  },

  async handleWechatLogin() {
    if (this.data.status !== "idle") {
      return;
    }
    this.setData({
      status: "loggingIn",
      errorMessage: "",
      sheetError: "",
      bindTicket: "",
      bindTicketExpireTime: 0,
    });

    try {
      const code = await this.getWechatLoginCode();
      const result = await wechatLogin(code);
      if (result.needBindPhone) {
        const bindTicket = result.bindTicket || "";
        const bindTicketExpireTime = result.bindTicketExpireTime || 0;
        if (!bindTicket || bindTicketExpireTime <= Date.now()) {
          throw new Error("登录票据异常，请重试");
        }
        this.setData({
          status: "needBindPhone",
          bindTicket,
          bindTicketExpireTime,
          sheetError: "",
        });
        return;
      }
      if (!result.login || !result.login.token) {
        throw new Error("登录失败，请重试");
      }
      this.completeLogin(result.login);
    } catch (error) {
      this.setData({
        status: "idle",
        errorMessage: this.resolveErrorMessage(error, "登录失败，请重试"),
      });
    }
  },

  getWechatLoginCode(): Promise<string> {
    return new Promise((resolve, reject) => {
      wx.login({
        success: (res) => {
          const code = res.code || "";
          if (!code || code.length > 128) {
            reject(new Error("获取微信登录凭证失败，请重试"));
            return;
          }
          resolve(code);
        },
        fail: () => reject(new Error("获取微信登录凭证失败，请检查网络后重试")),
      });
    });
  },

  async handleGetPhoneNumber(event: WechatMiniprogram.CustomEvent<PhoneNumberEventDetail>) {
    if (this.data.status !== "needBindPhone") {
      return;
    }
    const detail = event.detail || {};
    const phoneCode = detail.code || "";
    if (!phoneCode) {
      const errMsg = detail.errMsg || "";
      const message = errMsg.toLowerCase().includes("deny")
        ? "需要授权手机号才能完成登录"
        : "获取手机号失败，请重试";
      this.setData({ sheetError: message });
      return;
    }

    const { bindTicket, bindTicketExpireTime } = this.data;
    if (!bindTicket || bindTicketExpireTime <= Date.now()) {
      this.resetToIdle("登录已过期，请重新点击微信登录");
      return;
    }

    this.setData({ status: "bindingPhone", sheetError: "" });
    try {
      const login = await bindPhoneAndLogin(bindTicket, phoneCode);
      if (!login || !login.token) {
        throw new Error("登录失败，请重试");
      }
      this.completeLogin(login);
    } catch (error) {
      this.handleBindError(error);
    }
  },

  handleBindError(error: unknown) {
    const message = this.resolveErrorMessage(error, "绑定手机号失败，请重试");
    if (error instanceof ApiError && error.message.includes("票据")) {
      this.resetToIdle("登录已过期，请重新点击微信登录");
      return;
    }
    if (this.data.bindTicket && this.data.bindTicketExpireTime > Date.now()) {
      this.setData({ status: "needBindPhone", sheetError: message });
      return;
    }
    this.resetToIdle(message);
  },

  completeLogin(login: LoginVO) {
    try {
      saveLoginSession(login);
    } catch {
      this.resetToIdle("保存登录状态失败，请重试");
      return;
    }
    const targetRoute = needsActivation(login) ? ACTIVATION_ROUTE : HOME_ROUTE;
    this.setData({
      status: "idle",
      errorMessage: "",
      sheetError: "",
      bindTicket: "",
      bindTicketExpireTime: 0,
    });
    wx.reLaunch({
      url: targetRoute,
      fail: () => {
        clearLoginSession();
        this.resetToIdle("页面跳转失败，请重试");
      },
    });
  },

  handleCancelBind() {
    if (this.data.status === "bindingPhone") {
      return;
    }
    this.setData({
      status: "idle",
      sheetError: "",
      bindTicket: "",
      bindTicketExpireTime: 0,
    });
  },

  resetToIdle(message: string) {
    this.setData({
      status: "idle",
      errorMessage: message,
      sheetError: "",
      bindTicket: "",
      bindTicketExpireTime: 0,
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

  noop() {
    // 阻止弹层内部点击事件冒泡到遮罩
  },
});
