import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getUserInfo, updateAvatar, updateUser } from "../../services/user";
import type { UserUpdateRequest } from "../../services/user";
import { clearLoginSession, updateSessionUser } from "../../services/session";
import type { LoginUserSnapshot } from "../../services/session";
import { isMockEnabled } from "../../mock/mode";
import { exitMockMode } from "../../mock/session";
import { AVATAR_OPTIONS, getAvatarOption, getAvatarSrc, isPresetAvatar } from "../../utils/avatars";
import type { AvatarOption } from "../../utils/avatars";

interface ProfilePageData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  avatarOptions: AvatarOption[];
  currentAvatar: string;
  selectedAvatar: string;
  selectedSrc: string;
  avatarSaving: boolean;
  currentUsername: string;
  username: string;
  mobile: string;
  usernameSaving: boolean;
  formError: string;
}

const MOBILE_PATTERN = /^1[3-9]\d{9}$/;

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    avatarOptions: AVATAR_OPTIONS,
    currentAvatar: "",
    selectedAvatar: "",
    selectedSrc: getAvatarSrc("ice"),
    avatarSaving: false,
    currentUsername: "",
    username: "",
    mobile: "",
    usernameSaving: false,
    formError: "",
  } as ProfilePageData,

  onLoad() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadProfile();
  },

  async loadProfile() {
    this.setData({ loading: true, loadError: "" });
    try {
      const info = await getUserInfo();
      const currentAvatar = isPresetAvatar(info.avatar) ? String(info.avatar) : "";
      const username = info.username || "";
      const patch: Partial<LoginUserSnapshot> = {};
      if (info.username !== undefined) patch.username = info.username;
      if (info.avatar !== undefined) patch.avatar = info.avatar;
      if (info.mobile !== undefined) patch.mobile = info.mobile || "";
      updateSessionUser(patch);

      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        currentAvatar,
        selectedAvatar: currentAvatar,
        selectedSrc: getAvatarSrc(info.avatar),
        currentUsername: username,
        username,
        mobile: (info.mobile || "").trim(),
        avatarSaving: false,
        usernameSaving: false,
        formError: "",
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "个人资料加载失败，请重试"),
      });
    }
  },

  handleRetryLoad() {
    void this.loadProfile();
  },

  handleSelectAvatar(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    if (this.data.avatarSaving || this.data.usernameSaving) {
      return;
    }
    const dataset = event.currentTarget.dataset as { id?: string };
    const id = typeof dataset.id === "string" ? dataset.id : "";
    if (!id || id === this.data.selectedAvatar) {
      return;
    }
    const option = getAvatarOption(id);
    this.setData({
      selectedAvatar: option.id,
      selectedSrc: option.src,
      formError: "",
    });
  },

  async handleSaveAvatar() {
    if (this.data.avatarSaving || this.data.usernameSaving || !this.data.loaded) {
      return;
    }
    const avatar = this.data.selectedAvatar;
    if (avatar === this.data.currentAvatar) {
      wx.showToast({ title: "请选择新的头像", icon: "none" });
      return;
    }
    this.setData({ avatarSaving: true, formError: "" });
    try {
      await updateAvatar(avatar);
      updateSessionUser({ avatar });
      this.setData({ avatarSaving: false, currentAvatar: avatar });
      wx.showToast({ title: "头像已更新", icon: "success" });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ avatarSaving: false });
        return;
      }
      this.setData({
        avatarSaving: false,
        formError: this.resolveErrorMessage(error, "头像更新失败，请重试"),
      });
    }
  },

  handleUsernameInput(event: WechatMiniprogram.CustomEvent<{ value: string }>) {
    const value = (event.detail.value || "").slice(0, 50);
    this.setData({ username: value, formError: "" });
  },

  handleSaveUsername() {
    if (this.data.usernameSaving || this.data.avatarSaving || !this.data.loaded) {
      return;
    }
    const username = this.data.username.trim();
    if (!username) {
      this.setData({ formError: "请输入用户名" });
      return;
    }
    if (username.length > 50) {
      this.setData({ formError: "用户名长度不能超过50" });
      return;
    }
    if (username === this.data.currentUsername) {
      wx.showToast({ title: "用户名未修改", icon: "none" });
      return;
    }
    this.setData({ formError: "" });
    wx.showModal({
      title: "修改用户名",
      content: "修改后需要使用新用户名重新登录，账号数据不会丢失，是否继续？",
      confirmText: "继续修改",
      confirmColor: "#1e88e5",
      success: (res) => {
        if (res.confirm) {
          void this.executeSaveUsername(username);
        }
      },
    });
  },

  async executeSaveUsername(username: string) {
    if (this.data.usernameSaving) {
      return;
    }
    const mobile = this.data.mobile;
    const payload: UserUpdateRequest = { username };
    if (MOBILE_PATTERN.test(mobile)) {
      payload.mobile = mobile;
    }
    this.setData({ usernameSaving: true, formError: "" });
    try {
      await updateUser(payload);
      updateSessionUser({ username });
      this.setData({ usernameSaving: false, currentUsername: username, username });
      wx.showToast({ title: "修改成功，请重新登录", icon: "none", duration: 1400 });
      setTimeout(() => {
        if (isMockEnabled()) {
          exitMockMode();
        } else {
          clearLoginSession();
        }
        wx.reLaunch({ url: "/pages/login/login" });
      }, 1000);
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ usernameSaving: false });
        return;
      }
      this.setData({
        usernameSaving: false,
        formError: this.resolveErrorMessage(error, "用户名修改失败，请重试"),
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
