import { ensureActiveSession, handleAuthError } from "../../services/auth-guard";
import { getBuildTime, getPublicConfig, getSystemInfo } from "../../services/system";
import type { AboutItemVO, FeatureVO, SystemInfoVO, UpdateLogVO } from "../../services/system";

interface AboutData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  info: SystemInfoVO;
  buildTime: string;
  announcement: string;
  adminEmail: string;
  features: FeatureVO[];
  updates: UpdateLogVO[];
  aboutItems: AboutItemVO[];
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    info: {},
    buildTime: "",
    announcement: "",
    adminEmail: "",
    features: [],
    updates: [],
    aboutItems: [],
  } as AboutData,

  onShow() {
    const session = ensureActiveSession();
    if (!session) {
      return;
    }
    void this.loadAbout(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadAbout(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  handleRetry() {
    void this.loadAbout(false);
  },

  async loadAbout(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "" });
    const [infoResult, buildResult, configResult] = await Promise.allSettled([
      getSystemInfo(),
      getBuildTime(),
      getPublicConfig(),
    ]);

    if (infoResult.status === "rejected" && handleAuthError(infoResult.reason)) {
      this.setData({ loading: false });
      return;
    }
    if (infoResult.status === "rejected") {
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(infoResult.reason, "系统信息加载失败，请重试"),
      });
      return;
    }

    const info = infoResult.value || {};
    this.setData({
      loading: false,
      loaded: true,
      loadError: "",
      info,
      buildTime: buildResult.status === "fulfilled" && typeof buildResult.value === "string"
        ? buildResult.value
        : "",
      announcement: configResult.status === "fulfilled" ? (configResult.value?.announcement || "") : "",
      adminEmail: configResult.status === "fulfilled" ? (configResult.value?.adminEmail || "") : "",
      features: Array.isArray(info.features) ? info.features : [],
      updates: Array.isArray(info.updates) ? info.updates : [],
      aboutItems: Array.isArray(info.about) ? info.about : [],
    });
  },

  handleAboutTap(event: WechatMiniprogram.CustomEvent<Record<string, unknown>>) {
    const dataset = event.currentTarget.dataset as { value?: string; type?: string };
    const value = (dataset.value || "").trim();
    const type = dataset.type || "text";
    if (!value || (type !== "url" && type !== "email")) {
      return;
    }
    wx.setClipboardData({
      data: value,
      success: () => {
        wx.showToast({
          title: type === "email" ? "邮箱已复制" : "链接已复制",
          icon: "none",
        });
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
