import { getHealthOverview } from "../../services/admin";
import type { SystemHealthComponentVO, SystemHealthOverviewVO } from "../../services/admin";
import { getLoginSession } from "../../services/session";
import { handleAuthError } from "../../services/auth-guard";

interface ComponentItem {
  key: string;
  name: string;
  statusClass: string;
  statusText: string;
  latencyText: string;
  message: string;
}

interface AdminHealthData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  overallClass: string;
  overallText: string;
  scoreText: string;
  checkedAt: string;
  summary: {
    up: number;
    degraded: number;
    down: number;
    unknown: number;
    disabled: number;
  };
  components: ComponentItem[];
  systemInfo: {
    name: string;
    version: string;
    profile: string;
    buildTime: string;
    uptimeText: string;
  };
}

const STATUS_TEXT: Record<string, string> = {
  UP: "正常",
  DEGRADED: "降级",
  DOWN: "异常",
  UNKNOWN: "未知",
  DISABLED: "未启用",
};

function statusClass(status?: string): string {
  const key = (status || "UNKNOWN").toLowerCase();
  return ["up", "degraded", "down", "disabled"].includes(key) ? key : "unknown";
}

function formatUptime(seconds?: number): string {
  const total = Number(seconds) || 0;
  if (total <= 0) {
    return "--";
  }
  const days = Math.floor(total / 86400);
  const hours = Math.floor((total % 86400) / 3600);
  const minutes = Math.floor((total % 3600) / 60);
  if (days > 0) {
    return `${days} 天 ${hours} 小时`;
  }
  if (hours > 0) {
    return `${hours} 小时 ${minutes} 分`;
  }
  return `${minutes} 分钟`;
}

function buildComponent(component: SystemHealthComponentVO): ComponentItem {
  const status = component.status || "UNKNOWN";
  return {
    key: component.key || component.name || "",
    name: component.name || component.key || "未命名组件",
    statusClass: statusClass(status),
    statusText: STATUS_TEXT[status] || "未知",
    latencyText: component.latencyMs === undefined || component.latencyMs === null
      ? ""
      : `${component.latencyMs} ms`,
    message: component.message || "",
  };
}

function buildView(overview: SystemHealthOverviewVO): Partial<AdminHealthData> {
  const summary = overview.summary || {};
  const systemInfo = overview.systemInfo || {};
  const status = overview.overallStatus || "UNKNOWN";
  return {
    overallClass: statusClass(status),
    overallText: STATUS_TEXT[status] || "未知",
    scoreText: overview.score === undefined || overview.score === null
      ? "--"
      : String(Math.round(overview.score)),
    checkedAt: overview.checkedAt || "",
    summary: {
      up: Number(summary.up) || 0,
      degraded: Number(summary.degraded) || 0,
      down: Number(summary.down) || 0,
      unknown: Number(summary.unknown) || 0,
      disabled: Number(summary.disabled) || 0,
    },
    components: (overview.components || []).map(buildComponent),
    systemInfo: {
      name: systemInfo.systemName || "--",
      version: systemInfo.version || "--",
      profile: systemInfo.profile || "--",
      buildTime: systemInfo.buildTime || "--",
      uptimeText: formatUptime(systemInfo.uptimeSeconds),
    },
  };
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    overallClass: "unknown",
    overallText: "未知",
    scoreText: "--",
    checkedAt: "",
    summary: { up: 0, degraded: 0, down: 0, unknown: 0, disabled: 0 },
    components: [] as ComponentItem[],
    systemInfo: { name: "--", version: "--", profile: "--", buildTime: "--", uptimeText: "--" },
  } as AdminHealthData,

  onShow() {
    if (!this.ensureAdmin()) {
      return;
    }
    void this.loadOverview(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadOverview(true);
    } finally {
      wx.stopPullDownRefresh();
    }
  },

  ensureAdmin(): boolean {
    const session = getLoginSession();
    if (!session || session.user.roleCode !== "SUPER_ADMIN") {
      wx.reLaunch({ url: "/pages/admin/login" });
      return false;
    }
    if (session.user.requirePasswordChange === true) {
      wx.reLaunch({ url: "/pages/admin/login" });
      return false;
    }
    return true;
  },

  async loadOverview(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "" });
    try {
      const overview = await getHealthOverview();
      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        ...buildView(overview),
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "健康概览加载失败，请重试"),
      });
    }
  },

  handleRetry() {
    void this.loadOverview(false);
  },

  resolveErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  },
});
