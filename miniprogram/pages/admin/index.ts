import { getDashboardStats, getDashboardTrend, getHealthOverview } from "../../services/admin";
import type { AdminDashboardStatsVO, AdminTrendVO, SystemHealthOverviewVO } from "../../services/admin";
import { clearLoginSession, getLoginSession } from "../../services/session";
import { handleAuthError } from "../../services/auth-guard";

interface TrendBar {
  date: string;
  label: string;
  newUsers: number;
  activeUsers: number;
  newHeight: number;
  activeHeight: number;
}

interface HealthSummary {
  overallClass: string;
  overallText: string;
  scoreText: string;
  up: number;
  degraded: number;
  down: number;
  unknown: number;
  disabled: number;
}

interface AdminIndexData {
  loading: boolean;
  loaded: boolean;
  loadError: string;
  username: string;
  roleName: string;
  stats: AdminDashboardStatsVO;
  trend: TrendBar[];
  health: HealthSummary;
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

function shortDate(date?: string): string {
  if (!date) {
    return "";
  }
  const parts = date.split("-");
  return parts.length === 3 ? `${Number(parts[1])}/${Number(parts[2])}` : date;
}

function buildTrend(list: AdminTrendVO[]): TrendBar[] {
  const max = list.reduce(
    (acc, item) => Math.max(acc, Number(item.newUsers) || 0, Number(item.activeUsers) || 0),
    0,
  );
  return list.map((item) => {
    const newUsers = Number(item.newUsers) || 0;
    const activeUsers = Number(item.activeUsers) || 0;
    return {
      date: item.date || "",
      label: shortDate(item.date),
      newUsers,
      activeUsers,
      newHeight: max > 0 ? Math.max(4, Math.round((newUsers / max) * 100)) : 4,
      activeHeight: max > 0 ? Math.max(4, Math.round((activeUsers / max) * 100)) : 4,
    };
  });
}

function buildHealth(overview: SystemHealthOverviewVO | null): HealthSummary {
  const summary = overview?.summary || {};
  const status = overview?.overallStatus || "UNKNOWN";
  return {
    overallClass: statusClass(status),
    overallText: STATUS_TEXT[status] || "未知",
    scoreText: overview?.score === undefined || overview?.score === null
      ? "--"
      : String(Math.round(overview.score)),
    up: Number(summary.up) || 0,
    degraded: Number(summary.degraded) || 0,
    down: Number(summary.down) || 0,
    unknown: Number(summary.unknown) || 0,
    disabled: Number(summary.disabled) || 0,
  };
}

Page({
  data: {
    loading: false,
    loaded: false,
    loadError: "",
    username: "",
    roleName: "",
    stats: {} as AdminDashboardStatsVO,
    trend: [] as TrendBar[],
    health: buildHealth(null),
  } as AdminIndexData,

  onShow() {
    if (!this.ensureAdmin()) {
      return;
    }
    void this.loadAll(false);
  },

  async onPullDownRefresh() {
    try {
      await this.loadAll(true);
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
    this.setData({
      username: session.user.username || "",
      roleName: session.user.roleName || "超级管理员",
    });
    return true;
  },

  async loadAll(fromPullDown: boolean) {
    if (this.data.loading && !fromPullDown) {
      return;
    }
    this.setData({ loading: true, loadError: "" });
    try {
      const [statsResult, trendResult, healthResult] = await Promise.allSettled([
        getDashboardStats(),
        getDashboardTrend(7),
        getHealthOverview(),
      ]);
      if (statsResult.status === "rejected") {
        throw statsResult.reason;
      }
      this.setData({
        loading: false,
        loaded: true,
        loadError: "",
        stats: statsResult.value,
        trend: buildTrend(
          trendResult.status === "fulfilled" && Array.isArray(trendResult.value) ? trendResult.value : [],
        ),
        health: buildHealth(healthResult.status === "fulfilled" ? healthResult.value : null),
      });
    } catch (error) {
      if (handleAuthError(error)) {
        this.setData({ loading: false });
        return;
      }
      this.setData({
        loading: false,
        loadError: this.resolveErrorMessage(error, "管理台数据加载失败，请重试"),
      });
    }
  },

  handleRetry() {
    void this.loadAll(false);
  },

  handleOpenNotices() {
    wx.navigateTo({ url: "/pages/admin/notices" });
  },

  handleOpenHealth() {
    wx.navigateTo({ url: "/pages/admin/health" });
  },

  handleLogout() {
    wx.showModal({
      title: "退出管理台",
      content: "退出后需要重新输入管理员账号密码。",
      confirmText: "退出",
      confirmColor: "#e05353",
      success: (res) => {
        if (!res.confirm) {
          return;
        }
        clearLoginSession();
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
