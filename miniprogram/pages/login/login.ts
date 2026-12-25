import {
  wechatLogin,
  sendWechatBindEmailCaptcha,
  bindWechatEmail,
  registerWechatAccount,
} from "../../services/auth";
import type { LoginVO } from "../../services/auth";
import { saveLoginSession, getLoginSession, clearLoginSession, needsActivation } from "../../services/session";
import { ApiError } from "../../services/request";
import { isMockAvailable } from "../../mock/mode";
import { enterMockMode } from "../../mock/session";

type LoginStatus = "restoring" | "idle" | "loggingIn" | "sendingEmailCode" | "bindingEmail" | "registering";
type SheetStep = "" | "choose" | "email" | "register";

interface LoginPageData {
  topPadding: number;
  status: LoginStatus;
  sheetStep: SheetStep;
  errorMessage: string;
  sheetError: string;
  bindTicket: string;
  bindTicketExpireTime: number;
  email: string;
  emailCaptcha: string;
  emailCountdown: number;
  emailCodeText: string;
  username: string;
  mockAvailable: boolean;
}

interface InputEventDetail {
  value?: string;
}

const HOME_ROUTE = "/pages/index/index";
const ACTIVATION_ROUTE = "/pages/activation/activation";
const DEFAULT_TOP_PADDING = 64;
const EMAIL_MAX_LENGTH = 100;
const USERNAME_PATTERN = /^\S{2,20}$/;
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const EMAIL_CAPTCHA_PATTERN = /^\d{6}$/;

let emailCountdownTimer: ReturnType<typeof setInterval> | null = null;

function stopEmailCountdownTimer(): void {
  if (emailCountdownTimer !== null) {
    clearInterval(emailCountdownTimer);
    emailCountdownTimer = null;
  }
}

function createEmptySheetState() {
  return {
    sheetStep: "" as SheetStep,
    sheetError: "",
    bindTicket: "",
    bindTicketExpireTime: 0,
    email: "",
    emailCaptcha: "",
    emailCountdown: 0,
    emailCodeText: "发送验证码",
    username: "",
  };
}

Page({
  data: {
    topPadding: DEFAULT_TOP_PADDING,
    status: "restoring",
    errorMessage: "",
    mockAvailable: false,
    ...createEmptySheetState(),
  } as LoginPageData,

  onLoad() {
    this.initSafeArea();
    this.setData({ mockAvailable: isMockAvailable() });
    this.restoreSession();
  },

  onUnload() {
    stopEmailCountdownTimer();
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
    stopEmailCountdownTimer();
    this.setData({
      status: "loggingIn",
      errorMessage: "",
      ...createEmptySheetState(),
    });

    try {
      const code = await this.getWechatLoginCode();
      const result = await wechatLogin(code);
      if (result.needBindAccount) {
        const bindTicket = result.bindTicket || "";
        const bindTicketExpireTime = result.bindTicketExpireTime || 0;
        if (!bindTicket || bindTicketExpireTime <= Date.now()) {
          throw new Error("登录票据异常，请重试");
        }
        this.setData({
          ...createEmptySheetState(),
          status: "idle",
          sheetStep: "choose",
          bindTicket,
          bindTicketExpireTime,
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
            reject(new Error("获取登录凭证失败，请重试"));
            return;
          }
          resolve(code);
        },
        fail: () => reject(new Error("获取登录凭证失败，请检查网络后重试")),
      });
    });
  },

  handleChooseEmailBind() {
    if (this.data.status !== "idle" || this.data.sheetStep !== "choose") {
      return;
    }
    stopEmailCountdownTimer();
    this.setData({
      sheetStep: "email",
      sheetError: "",
      email: "",
      emailCaptcha: "",
      emailCountdown: 0,
      emailCodeText: "发送验证码",
    });
  },

  handleChooseRegister() {
    if (this.data.status !== "idle" || this.data.sheetStep !== "choose") {
      return;
    }
    this.setData({
      sheetStep: "register",
      sheetError: "",
      username: "",
    });
  },

  handleBackToChoose() {
    if (this.data.status !== "idle") {
      return;
    }
    stopEmailCountdownTimer();
    this.setData({
      sheetStep: "choose",
      sheetError: "",
      email: "",
      emailCaptcha: "",
      emailCountdown: 0,
      emailCodeText: "发送验证码",
      username: "",
    });
  },

  handleEmailInput(event: WechatMiniprogram.CustomEvent<InputEventDetail>) {
    const value = (event.detail?.value || "").slice(0, EMAIL_MAX_LENGTH);
    this.setData({ email: value, sheetError: "" });
  },

  handleEmailCaptchaInput(event: WechatMiniprogram.CustomEvent<InputEventDetail>) {
    const value = (event.detail?.value || "").replace(/\D/g, "").slice(0, 6);
    this.setData({ emailCaptcha: value, sheetError: "" });
  },

  handleUsernameInput(event: WechatMiniprogram.CustomEvent<InputEventDetail>) {
    const value = (event.detail?.value || "").replace(/^\s+/, "").slice(0, 20);
    this.setData({ username: value, sheetError: "" });
  },

  async handleSendEmailCode() {
    if (this.data.status !== "idle" || this.data.sheetStep !== "email" || this.data.emailCountdown > 0) {
      return;
    }
    const email = this.data.email.trim().toLowerCase();
    if (!EMAIL_PATTERN.test(email)) {
      this.setData({ sheetError: "请输入正确的邮箱地址" });
      return;
    }
    if (!this.hasValidBindTicket()) {
      this.resetToIdle("登录已过期，请重新点击登录");
      return;
    }

    this.setData({ status: "sendingEmailCode", sheetError: "" });
    try {
      await sendWechatBindEmailCaptcha(this.data.bindTicket, email);
      this.setData({ status: "idle", email });
      this.startEmailCountdown(60);
      wx.showToast({ title: "验证码已发送，请查收邮件", icon: "none" });
    } catch (error) {
      this.handleBindError(error, "验证码发送失败，请重试");
    }
  },

  startEmailCountdown(seconds: number) {
    stopEmailCountdownTimer();
    this.setData({
      emailCountdown: seconds,
      emailCodeText: `${seconds}s 后重发`,
    });
    emailCountdownTimer = setInterval(() => {
      const next = this.data.emailCountdown - 1;
      if (next <= 0) {
        stopEmailCountdownTimer();
        this.setData({ emailCountdown: 0, emailCodeText: "发送验证码" });
        return;
      }
      this.setData({ emailCountdown: next, emailCodeText: `${next}s 后重发` });
    }, 1000);
  },

  async handleBindEmail() {
    if (this.data.status !== "idle" || this.data.sheetStep !== "email") {
      return;
    }
    const email = this.data.email.trim().toLowerCase();
    const emailCaptcha = this.data.emailCaptcha.trim();
    if (!EMAIL_PATTERN.test(email)) {
      this.setData({ sheetError: "请输入正确的邮箱地址" });
      return;
    }
    if (!EMAIL_CAPTCHA_PATTERN.test(emailCaptcha)) {
      this.setData({ sheetError: "请输入6位邮箱验证码" });
      return;
    }
    if (!this.hasValidBindTicket()) {
      this.resetToIdle("登录已过期，请重新点击登录");
      return;
    }

    this.setData({ status: "bindingEmail", sheetError: "" });
    try {
      const login = await bindWechatEmail(this.data.bindTicket, email, emailCaptcha);
      if (!login || !login.token) {
        throw new Error("登录失败，请重试");
      }
      this.completeLogin(login);
    } catch (error) {
      this.handleBindError(error, "绑定失败，请重试");
    }
  },

  async handleRegister() {
    if (this.data.status !== "idle" || this.data.sheetStep !== "register") {
      return;
    }
    const username = this.data.username.trim();
    if (!USERNAME_PATTERN.test(username)) {
      this.setData({ sheetError: "用户名需为2-20位且不能包含空格" });
      return;
    }
    if (!this.hasValidBindTicket()) {
      this.resetToIdle("登录已过期，请重新点击登录");
      return;
    }

    this.setData({ status: "registering", sheetError: "" });
    try {
      const login = await registerWechatAccount(this.data.bindTicket, username);
      if (!login || !login.token) {
        throw new Error("创建账号失败，请重试");
      }
      this.completeLogin(login);
    } catch (error) {
      this.handleBindError(error, "创建账号失败，请重试");
    }
  },

  hasValidBindTicket(): boolean {
    return Boolean(this.data.bindTicket) && this.data.bindTicketExpireTime > Date.now();
  },

  handleBindError(error: unknown, fallback: string) {
    if (error instanceof ApiError && error.message && error.message.includes("票据")) {
      this.resetToIdle("登录已过期，请重新点击登录");
      return;
    }
    this.setData({
      status: "idle",
      sheetError: this.resolveErrorMessage(error, fallback),
    });
  },

  completeLogin(login: LoginVO) {
    try {
      saveLoginSession(login);
    } catch {
      this.resetToIdle("保存登录状态失败，请重试");
      return;
    }
    stopEmailCountdownTimer();
    const targetRoute = needsActivation(login) ? ACTIVATION_ROUTE : HOME_ROUTE;
    this.setData({
      status: "idle",
      errorMessage: "",
      ...createEmptySheetState(),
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
    if (this.data.status !== "idle") {
      return;
    }
    this.resetToIdle("");
  },

  resetToIdle(message: string) {
    stopEmailCountdownTimer();
    this.setData({
      status: "idle",
      errorMessage: message,
      ...createEmptySheetState(),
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

  handleMockEnter() {
    this.handleMockLaunch(false);
  },

  handleMockActivationEnter() {
    this.handleMockLaunch(true);
  },

  handleMockLaunch(pendingActivation: boolean) {
    if (this.data.status !== "idle") {
      return;
    }
    if (!enterMockMode(pendingActivation)) {
      return;
    }
    stopEmailCountdownTimer();
    this.setData({
      status: "idle",
      errorMessage: "",
      ...createEmptySheetState(),
    });
    wx.reLaunch({ url: pendingActivation ? ACTIVATION_ROUTE : HOME_ROUTE });
  },

  handleAdminLogin() {
    if (this.data.status !== "idle") {
      return;
    }
    wx.navigateTo({ url: "/pages/admin/login" });
  },

  noop() {
    // 阻止弹层内部点击事件冒泡到遮罩
  },
});
