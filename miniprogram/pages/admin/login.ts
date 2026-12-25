import { adminLogin, fetchCaptcha, initAdminPassword } from "../../services/admin";
import { clearLoginSession, getLoginSession, saveLoginSession, updateSessionUser } from "../../services/session";

interface AdminLoginData {
  step: "login" | "password";
  account: string;
  password: string;
  captcha: string;
  captchaId: string;
  captchaImage: string;
  captchaMockCode: string;
  captchaReady: boolean;
  newPassword: string;
  confirmNewPassword: string;
  submitting: boolean;
  errorMessage: string;
}

const MIN_PASSWORD_LENGTH = 8;

Page({
  data: {
    step: "login",
    account: "",
    password: "",
    captcha: "",
    captchaId: "",
    captchaImage: "",
    captchaMockCode: "",
    captchaReady: false,
    newPassword: "",
    confirmNewPassword: "",
    submitting: false,
    errorMessage: "",
  } as AdminLoginData,

  onLoad() {
    // 管理员会话仍在强制改密状态时，直接回到改密步骤
    const session = getLoginSession();
    if (session && session.user.roleCode === "SUPER_ADMIN" && session.user.requirePasswordChange === true) {
      this.setData({ step: "password" });
      return;
    }
    void this.loadCaptcha();
  },

  async loadCaptcha() {
    this.setData({
      captchaReady: false,
      captcha: "",
      captchaImage: "",
      captchaId: "",
      captchaMockCode: "",
    });
    try {
      const result = await fetchCaptcha();
      this.setData({
        captchaId: result.captchaId,
        captchaImage: result.imageBase64,
        captchaMockCode: result.mockCode || "",
        captchaReady: Boolean(result.captchaId),
      });
    } catch (error) {
      this.setData({
        captchaReady: false,
        errorMessage: this.resolveErrorMessage(error, "验证码加载失败，请重试"),
      });
    }
  },

  handleRefreshCaptcha() {
    if (this.data.submitting) {
      return;
    }
    void this.loadCaptcha();
  },

  handleAccountInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ account: event.detail.value || "", errorMessage: "" });
  },

  handlePasswordInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ password: event.detail.value || "", errorMessage: "" });
  },

  handleCaptchaInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const value = (event.detail.value || "").replace(/[^a-zA-Z0-9]/g, "").slice(0, 4);
    this.setData({ captcha: value, errorMessage: "" });
  },

  handleNewPasswordInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ newPassword: event.detail.value || "", errorMessage: "" });
  },

  handleConfirmPasswordInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    this.setData({ confirmNewPassword: event.detail.value || "", errorMessage: "" });
  },

  async handleSubmit() {
    if (this.data.submitting) {
      return;
    }
    const account = this.data.account.trim();
    const password = this.data.password;
    const captcha = this.data.captcha.trim();
    if (!account) {
      this.setData({ errorMessage: "请输入账号" });
      return;
    }
    if (!password) {
      this.setData({ errorMessage: "请输入密码" });
      return;
    }
    if (!this.data.captchaId || captcha.length !== 4) {
      this.setData({ errorMessage: "请输入 4 位图形验证码" });
      return;
    }

    this.setData({ submitting: true, errorMessage: "" });
    try {
      const login = await adminLogin({
        account,
        password,
        captcha,
        captchaId: this.data.captchaId,
        rememberMe: false,
      });
      if (login.roleCode !== "SUPER_ADMIN") {
        this.setData({
          submitting: false,
          password: "",
          errorMessage: "该账号不是超级管理员，无法进入管理台",
        });
        void this.loadCaptcha();
        return;
      }
      saveLoginSession(login);
      if (login.requirePasswordChange === true) {
        // 初始密码或被重置过密码：先进改密步骤，改完才能进管理台
        this.setData({
          submitting: false,
          step: "password",
          errorMessage: "",
          newPassword: "",
          confirmNewPassword: "",
        });
        return;
      }
      wx.reLaunch({ url: "/pages/admin/index" });
    } catch (error) {
      this.setData({
        submitting: false,
        errorMessage: this.resolveErrorMessage(error, "登录失败，请重试"),
      });
      void this.loadCaptcha();
    }
  },

  async handleSubmitPassword() {
    if (this.data.submitting) {
      return;
    }
    const newPassword = this.data.newPassword;
    const confirmNewPassword = this.data.confirmNewPassword;
    if (!newPassword || !confirmNewPassword) {
      this.setData({ errorMessage: "请输入新密码并再次确认" });
      return;
    }
    if (newPassword.length < MIN_PASSWORD_LENGTH) {
      this.setData({ errorMessage: `新密码长度至少 ${MIN_PASSWORD_LENGTH} 位` });
      return;
    }
    if (newPassword !== confirmNewPassword) {
      this.setData({ errorMessage: "两次输入的密码不一致" });
      return;
    }

    this.setData({ submitting: true, errorMessage: "" });
    try {
      await initAdminPassword(newPassword, confirmNewPassword);
      updateSessionUser({ requirePasswordChange: false });
      wx.reLaunch({ url: "/pages/admin/index" });
    } catch (error) {
      this.setData({
        submitting: false,
        errorMessage: this.resolveErrorMessage(error, "密码设置失败，请重试"),
      });
    }
  },

  handleQuit() {
    clearLoginSession();
    wx.reLaunch({ url: "/pages/login/login" });
  },

  handleBack() {
    wx.navigateBack({
      fail: () => {
        wx.reLaunch({ url: "/pages/login/login" });
      },
    });
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
