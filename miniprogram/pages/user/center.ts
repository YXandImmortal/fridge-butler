import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getUserInfo } from "../../services/user";
import { clearLoginSession, updateSessionUser } from "../../services/session";
import type { LoginUserSnapshot } from "../../services/session";
import { isMockEnabled } from "../../mock/mode";
import { exitMockMode } from "../../mock/session";
import { getAvatarOption } from "../../utils/avatars";

interface UserCenterData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  username: string;
  avatar: string;
  avatarEmoji: string;
  avatarLabel: string;
  email: string;
  emailBound: boolean;
  emailText: string;
  roleName: string;
  createTime: string;
  isActivated: boolean;
  guideCompleted: boolean;
  mockMode: boolean;
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    username: "",
    avatar: "ice",
    avatarEmoji: "🧊",
    avatarLabel: "冰块",
    email: "",
    emailBound: false,
    emailText: "未绑定邮箱",
    roleName: "",
    createTime: "",
    isActivated: true,
    guideCompleted: false,
    mockMode: false,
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
      const info = await getUserInfo();
      const avatarOption = getAvatarOption(info.avatar);
      const email = (info.email || "").trim();
      const emailBound = Boolean(email && EMAIL_PATTERN.test(email));
      const patch: Partial<LoginUserSnapshot> = {};
      if (info.username !== undefined) patch.username = info.username;
      if (info.avatar !== undefined) patch.avatar = info.avatar;
      if (info.email !== undefined) patch.email = info.email || "";
      if (info.roleName !== undefined) patch.roleName = info.roleName;
      if (info.createTime !== undefined) patch.createTime = info.createTime;
      if (info.guideCompleted !== undefined) patch.guideCompleted = info.guideCompleted;
      if (info.isActivated !== undefined) patch.isActivated = info.isActivated;
      updateSessionUser(patch);

      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        username: info.username || "未设置用户名",
        avatar: avatarOption.id,
        avatarEmoji: avatarOption.emoji,
        avatarLabel: avatarOption.label,
        email,
        emailBound,
        emailText: email || "未绑定邮箱",
        roleName: info.roleName || "普通用户",
        createTime: info.createTime || "",
        isActivated: info.isActivated !== false,
        guideCompleted: info.guideCompleted === true,
      });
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

  handleOpenEmail() {
    wx.navigateTo({ url: "/pages/user/email" });
  },

  handleOpenProfile() {
    wx.navigateTo({ url: "/pages/user/profile" });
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
