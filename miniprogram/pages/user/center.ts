import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getUserInfo } from "../../services/user";
import { clearLoginSession, updateSessionUser } from "../../services/session";
import type { LoginUserSnapshot } from "../../services/session";
import { isMockEnabled } from "../../mock/mode";
import { exitMockMode } from "../../mock/session";
import { getAvatarSrc } from "../../utils/avatars";
import { getAchievementOverview, updateAchievementSettings } from "../../services/gamification";
import type { UserAchievementOverviewVO } from "../../services/gamification";
import { getDailyReportSetting, updateDailyReportSetting } from "../../services/report";
import type { DailyReportSettingVO } from "../../services/report";

interface UserCenterData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  username: string;
  avatar: string;
  avatarSrc: string;
  email: string;
  emailBound: boolean;
  emailText: string;
  roleName: string;
  isAdmin: boolean;
  createTime: string;
  isActivated: boolean;
  guideCompleted: boolean;
  mockMode: boolean;
  achievementLoaded: boolean;
  panelHidden: boolean;
  restoring: boolean;
  levelNumber: number;
  levelTitle: string;
  levelCurrentExp: number;
  levelRequiredExp: number;
  expPercent: number;
  todayExp: number;
  todayExpLimit: number;
  reportEnabled: boolean;
  reportUpdating: boolean;
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    username: "",
    avatar: "ice",
    avatarSrc: getAvatarSrc("ice"),
    email: "",
    emailBound: false,
    emailText: "未绑定邮箱",
    roleName: "",
    isAdmin: false,
    createTime: "",
    isActivated: true,
    guideCompleted: false,
    mockMode: false,
    achievementLoaded: false,
    panelHidden: false,
    restoring: false,
    levelNumber: 1,
    levelTitle: "",
    levelCurrentExp: 0,
    levelRequiredExp: 0,
    expPercent: 0,
    todayExp: 0,
    todayExpLimit: 0,
    reportEnabled: true,
    reportUpdating: false,
  } as UserCenterData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    this.setData({ mockMode: isMockEnabled() });
    void this.loadUserInfo(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadUserInfo(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadUserInfo(false);
  },

  async loadUserInfo(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "" });
    try {
      const [infoResult, overviewResult, reportResult] = await Promise.allSettled([
        getUserInfo(),
        getAchievementOverview(),
        getDailyReportSetting(),
      ]);
      if (infoResult.status === "rejected") {
        throw infoResult.reason;
      }
      const info = infoResult.value;
      const email = (info.email || "").trim();
      const emailBound = Boolean(email && EMAIL_PATTERN.test(email));
      const patch: Partial<LoginUserSnapshot> = {};
      if (info.username !== undefined) patch.username = info.username;
      if (info.avatar !== undefined) patch.avatar = info.avatar;
      if (info.email !== undefined) patch.email = info.email || "";
      if (info.roleName !== undefined) patch.roleName = info.roleName;
      if (info.roleCode !== undefined) patch.roleCode = info.roleCode;
      if (info.createTime !== undefined) patch.createTime = info.createTime;
      if (info.guideCompleted !== undefined) patch.guideCompleted = info.guideCompleted;
      if (info.isActivated !== undefined) patch.isActivated = info.isActivated;
      updateSessionUser(patch);

      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        username: info.username || "未设置用户名",
        avatar: info.avatar || "",
        avatarSrc: getAvatarSrc(info.avatar),
        email,
        emailBound,
        emailText: email || "未绑定邮箱",
        roleName: info.roleName || "普通用户",
        isAdmin: info.roleCode === "SUPER_ADMIN",
        createTime: info.createTime || "",
        isActivated: info.isActivated !== false,
        guideCompleted: info.guideCompleted === true,
      });
      this.applyAchievement(overviewResult.status === "fulfilled" ? overviewResult.value : null);
      this.applyReportSetting(reportResult.status === "fulfilled" ? reportResult.value : null);
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "用户信息加载失败，请重试"),
      });
    }
  },

  applyAchievement(overview: UserAchievementOverviewVO | null) {
    if (!overview || !overview.level) {
      this.setData({ achievementLoaded: false, panelHidden: false });
      return;
    }
    const level = overview.level;
    const currentExp = Number(level.currentExp) || 0;
    const requiredExp = Number(level.requiredExp) || 0;
    this.setData({
      achievementLoaded: true,
      panelHidden: overview.settings ? overview.settings.panelHidden === true : false,
      levelNumber: Number(level.currentLevel) || 1,
      levelTitle: level.title || "",
      levelCurrentExp: currentExp,
      levelRequiredExp: requiredExp,
      expPercent: requiredExp > 0
        ? Math.max(0, Math.min(100, Math.round((currentExp / requiredExp) * 100)))
        : 0,
      todayExp: Number(overview.todayExp) || 0,
      todayExpLimit: Number(overview.todayExpLimit) || 0,
    });
  },

  applyReportSetting(setting: DailyReportSettingVO | null) {
    if (!setting) {
      return;
    }
    this.setData({ reportEnabled: setting.enabled !== false });
  },

  async handleToggleReport(event: WechatMiniprogram.CustomEvent<{ value: boolean }>) {
    if (this.data.reportUpdating) {
      return;
    }
    const value = event.detail.value === true;
    const previous = this.data.reportEnabled;
    this.setData({ reportEnabled: value, reportUpdating: true });
    try {
      await updateDailyReportSetting(value);
      wx.showToast({ title: value ? "已开启每日报告" : "已关闭每日报告", icon: "success", duration: 1200 });
    } catch (error) {
      this.setData({ reportEnabled: previous });
      if (!handleAuthError(error)) {
        wx.showToast({ title: this.resolveErrorMessage(error, "保存失败，请重试"), icon: "none" });
      }
    } finally {
      this.setData({ reportUpdating: false });
    }
  },

  handleOpenAchievement() {
    wx.navigateTo({ url: "/pages/user/achievement" });
  },

  async handleRestoreAchievement() {
    if (this.data.restoring) {
      return;
    }
    this.setData({ restoring: true });
    try {
      await updateAchievementSettings({ panelHidden: false });
      wx.showToast({ title: "已恢复显示", icon: "success", duration: 1200 });
      await this.loadUserInfo(true);
    } catch (error) {
      if (!handleAuthError(error)) {
        wx.showToast({ title: this.resolveErrorMessage(error, "恢复失败，请重试"), icon: "none" });
      }
    } finally {
      this.setData({ restoring: false });
    }
  },

  handleOpenEmail() {
    wx.navigateTo({ url: "/pages/user/email" });
  },

  handleOpenProfile() {
    wx.navigateTo({ url: "/pages/user/profile" });
  },

  handleOpenDict() {
    wx.navigateTo({ url: "/pages/item/dict" });
  },

  handleOpenDataCenter() {
    wx.navigateTo({ url: "/pages/user/data-center" });
  },

  handleOpenChat() {
    wx.navigateTo({ url: "/pages/ai/chat" });
  },

  handleOpenAdmin() {
    wx.navigateTo({ url: "/pages/admin/index" });
  },

  handleOpenAbout() {
    wx.navigateTo({ url: "/pages/user/about" });
  },

  handleLogout() {
    wx.showModal({
      title: "退出登录",
      content: "确定要退出当前账号吗？",
      confirmText: "退出",
      confirmColor: "#e05353",
      success: (res) => {
        if (!res.confirm) {
          return;
        }
        if (isMockEnabled()) {
          exitMockMode();
        } else {
          clearLoginSession();
        }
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
