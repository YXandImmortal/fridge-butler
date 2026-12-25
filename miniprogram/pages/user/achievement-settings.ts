import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getAchievementSettings, updateAchievementSettings } from "../../services/gamification";
import type { AchievementSettingsUpdatePayload, AchievementSettingsVO } from "../../services/gamification";

type SettingKey = "panelHidden" | "autoStreakProtect" | "streakProtectNotify";

interface SettingItem {
  key: SettingKey;
  title: string;
  desc: string;
  iconClass: string;
  value: boolean;
  updating: boolean;
}

interface SettingsData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  items: SettingItem[];
}

const SETTING_CONFIG: Array<{ key: SettingKey; title: string; desc: string; iconClass: string }> = [
  {
    key: "panelHidden",
    title: "极简模式",
    desc: "开启后个人中心仅保留个人信息卡片，隐藏成就概览、徽章墙、经验记录、月度报告与成就设置",
    iconClass: "icon-hidden",
  },
  {
    key: "autoStreakProtect",
    title: "自动保护冰鲜连续天数",
    desc: "当月有保护次数时，若某天未登录将自动消耗一次保护机会维持连续天数",
    iconClass: "icon-a-SheriffBadge",
  },
  {
    key: "streakProtectNotify",
    title: "保护触发通知",
    desc: "自动保护冰鲜连续天数时，发送系统通知提醒",
    iconClass: "icon-notification",
  },
];

function toItems(settings: AchievementSettingsVO): SettingItem[] {
  return SETTING_CONFIG.map((config) => ({
    key: config.key,
    title: config.title,
    desc: config.desc,
    iconClass: config.iconClass,
    value: settings[config.key] === true,
    updating: false,
  }));
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    items: [],
  } as SettingsData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadSettings(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadSettings(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadSettings(false);
  },

  async loadSettings(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "" });
    try {
      const settings = await getAchievementSettings();
      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        items: toItems(settings),
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "成就设置加载失败，请重试"),
      });
    }
  },

  async handleToggle(event: WechatMiniprogram.CustomEvent<{ value: boolean }>) {
    const dataset = event.currentTarget.dataset as { key?: string };
    const key = dataset.key;
    if (key !== "panelHidden" && key !== "autoStreakProtect" && key !== "streakProtectNotify") {
      return;
    }
    const value = event.detail.value === true;
    const index = this.data.items.findIndex((item) => item.key === key);
    if (index < 0) {
      return;
    }
    const previous = this.data.items[index].value;
    if (this.data.items[index].updating) {
      this.patchItem(index, { value: previous });
      return;
    }
    if (previous === value) {
      return;
    }
    this.patchItem(index, { value, updating: true });

    const payload: AchievementSettingsUpdatePayload = {};
    if (key === "panelHidden") {
      payload.panelHidden = value;
    } else if (key === "autoStreakProtect") {
      payload.autoStreakProtect = value;
    } else {
      payload.streakProtectNotify = value;
    }

    try {
      await updateAchievementSettings(payload);
      this.patchItem(index, { value, updating: false });
      wx.showToast({ title: "已保存", icon: "success", duration: 1000 });
    } catch (error) {
      this.patchItem(index, { value: previous, updating: false });
      if (handleAuthError(error)) {
        return;
      }
      wx.showToast({ title: this.resolveErrorMessage(error, "保存失败，请重试"), icon: "none" });
    }
  },

  patchItem(index: number, patch: Partial<SettingItem>) {
    const items = this.data.items.slice();
    items[index] = { ...items[index], ...patch };
    this.setData({ items });
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
