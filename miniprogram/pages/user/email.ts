import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { bindEmail, getUserInfo, sendBindEmailCaptcha } from "../../services/user";
import type { BindEmailResultVO } from "../../services/user";
import { saveLoginSession, updateSessionUser } from "../../services/session";

interface UserEmailData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  currentEmail: string;
  emailBound: boolean;
  email: string;
  emailCaptcha: string;
  emailCountdown: number;
  emailCodeText: string;
  sending: boolean;
  submitting: boolean;
  willMerge: boolean;
  formError: string;
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const CAPTCHA_PATTERN = /^\d{6}$/;

let countdownTimer: ReturnType<typeof setInterval> | null = null;

function stopCountdownTimer(): void {
  if (countdownTimer !== null) {
    clearInterval(countdownTimer);
    countdownTimer = null;
  }
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    currentEmail: "",
    emailBound: false,
    email: "",
    emailCaptcha: "",
    emailCountdown: 0,
    emailCodeText: "发送验证码",
    sending: false,
    submitting: false,
    willMerge: false,
    formError: "",
  } as UserEmailData,

  onLoad() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadUserInfo();
  },

  onUnload() {
    stopCountdownTimer();
  },

  async loadUserInfo() {
    this.setData({ loading: true, loadError: "" });
    try {
      const info = await getUserInfo();
      const currentEmail = (info.email || "").trim();
      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        currentEmail,
        emailBound: Boolean(currentEmail && EMAIL_PATTERN.test(currentEmail)),
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "邮箱信息加载失败，请重试"),
      });
    }
  },

  handleRetryLoad() {
    void this.loadUserInfo();
  },

  handleEmailInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const value = (event.detail.value || "").slice(0, 100);
    this.setData({ email: value, formError: "", willMerge: false });
  },

  handleCaptchaInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const value = (event.detail.value || "").replace(/\D/g, "").slice(0, 6);
    this.setData({ emailCaptcha: value, formError: "" });
  },

  startCountdown(seconds: number) {
    stopCountdownTimer();
    this.setData({
      emailCountdown: seconds,
      emailCodeText: `${seconds}s 后重发`,
    });
    countdownTimer = setInterval(() => {
      const next = this.data.emailCountdown - 1;
      if (next <= 0) {
        stopCountdownTimer();
        this.setData({ emailCountdown: 0, emailCodeText: "发送验证码" });
        return;
      }
      this.setData({ emailCountdown: next, emailCodeText: `${next}s 后重发` });
    }, 1000);
  },

  async handleSendCode() {
    if (this.data.sending || this.data.submitting || this.data.emailCountdown > 0) {
      return;
    }
    const email = this.data.email.trim().toLowerCase();
    if (!EMAIL_PATTERN.test(email)) {
      this.setData({ formError: "请输入正确的邮箱地址" });
      return;
    }
    this.setData({ sending: true, formError: "", email });
    try {
      const result = await sendBindEmailCaptcha(email);
      this.setData({ sending: false, willMerge: Boolean(result?.willMerge) });
      this.startCountdown(60);
      wx.showToast({ title: "验证码已发送，请查收邮件", icon: "none" });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ sending: false });
        return;
      }
      this.setData({
        sending: false,
        willMerge: false,
        formError: this.resolveErrorMessage(error, "验证码发送失败，请重试"),
      });
    }
  },

  async handleSubmit() {
    if (this.data.submitting || this.data.sending || !this.data.loaded) {
      return;
    }
    const email = this.data.email.trim().toLowerCase();
    const emailCaptcha = this.data.emailCaptcha.trim();
    if (!EMAIL_PATTERN.test(email)) {
      this.setData({ formError: "请输入正确的邮箱地址" });
      return;
    }
    if (!CAPTCHA_PATTERN.test(emailCaptcha)) {
      this.setData({ formError: "请输入6位邮箱验证码" });
      return;
    }

    if (this.data.willMerge) {
      const confirmed = await this.confirmMerge();
      if (!confirmed) {
        return;
      }
    }

    this.setData({ submitting: true, formError: "" });
    try {
      const result = await bindEmail(email, emailCaptcha, this.data.willMerge);
      this.handleBindSuccess(result, email);
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ submitting: false });
        return;
      }
      this.setData({
        submitting: false,
        formError: this.resolveErrorMessage(error, "邮箱绑定失败，请重试"),
      });
    }
  },

  /**
   * 邮箱已绑定其他账号时，绑定前让用户确认合并（合并不可撤销）。
   */
  confirmMerge(): Promise<boolean> {
    return new Promise((resolve) => {
      wx.showModal({
        title: "确认合并账号数据",
        content:
          "该邮箱已绑定其他账号。继续绑定后，当前账号的冰箱、物品、采购方案、经验与徽章会合并到该邮箱账号，且不可撤销。",
        confirmText: "确认合并",
        cancelText: "取消",
        success: (res) => resolve(res.confirm === true),
        fail: () => resolve(false),
      });
    });
  },

  /**
   * 绑定成功后的收尾：合并时替换本地会话，普通绑定只更新邮箱快照。
   */
  handleBindSuccess(result: BindEmailResultVO | null, email: string) {
    this.setData({ submitting: false });
    if (result?.merged && result.login) {
      saveLoginSession(result.login);
      wx.showToast({ title: "账号数据已合并", icon: "success", duration: 1500 });
      setTimeout(() => {
        wx.switchTab({ url: "/pages/user/center" });
      }, 900);
      return;
    }
    updateSessionUser({ email });
    wx.showToast({ title: "邮箱绑定成功", icon: "success", duration: 1200 });
    setTimeout(() => {
      wx.navigateBack({
        fail: () => {
          wx.switchTab({ url: "/pages/user/center" });
        },
      });
    }, 700);
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
