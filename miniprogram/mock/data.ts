import type { FridgeVO } from "../services/fridge";
import type { ExpiringSummaryVO } from "../services/item";
import type { LoginVO } from "../services/auth";
import type { NotificationPollVO } from "../services/notification";

/** Mock 冰箱记录（包含单独维护的容量利用率） */
export interface MockFridgeRecord {
  fridge: FridgeVO;
  rate: number;
}

/** 创建 Mock 登录结果（activated=false 时用于激活页走查） */
export function createMockLoginVO(activated = true): LoginVO {
  return {
    token: "mock-session-token",
    username: "mock_user",
    mobile: "13800138000",
    email: "mock@example.com",
    roleName: "普通用户",
    createTime: "2026-12-01 10:00:00",
    roleId: 2,
    userId: 9001,
    rememberMe: true,
    avatar: "ice",
    expireTime: Date.now() + 30 * 24 * 60 * 60 * 1000,
    guideCompleted: false,
    requirePasswordChange: false,
    needActivation: !activated,
    isActivated: activated,
    leveledUp: false,
    expGained: 0,
    dailyExpToday: 0,
    dailyExpLimit: 150,
    badgesUnlocked: [],
  };
}

/** 创建 Mock 用户信息 */
export function createMockUserInfo() {
  return {
    username: "mock_user",
    avatar: "ice",
    mobile: "13800138000",
    email: "mock@example.com",
    roleName: "普通用户",
    createTime: "2026-12-01 10:00:00",
    guideCompleted: false,
    isActivated: true,
  };
}

/** 创建初始 Mock 冰箱数据 */
export function createInitialFridgeRecords(): MockFridgeRecord[] {
  return [
    {
      fridge: {
        id: 101,
        fridgeName: "主冰箱",
        isDefault: true,
        fridgeAddress: "厨房",
        remark: "日常食材与饮料",
        totalCapacity: 500,
        status: true,
        createTime: "2026-12-01 10:00:00",
        updateTime: "2026-12-18 20:30:00",
        itemCount: 12,
        fridgeTypeId: 5,
        fridgeTypeName: "十字对开门",
      },
      rate: 72,
    },
    {
      fridge: {
        id: 102,
        fridgeName: "客厅小冰箱",
        isDefault: false,
        fridgeAddress: "客厅",
        remark: "水果和饮品",
        totalCapacity: 180,
        status: true,
        createTime: "2026-12-05 14:20:00",
        updateTime: "2026-12-18 18:10:00",
        itemCount: 6,
        fridgeTypeId: 2,
        fridgeTypeName: "双门冰箱",
      },
      rate: 38,
    },
    {
      fridge: {
        id: 103,
        fridgeName: "备用冰柜",
        isDefault: false,
        fridgeAddress: "阳台",
        remark: "冷冻肉类备用",
        totalCapacity: 120,
        status: false,
        createTime: "2026-12-10 09:15:00",
        updateTime: "2026-12-16 11:00:00",
        itemCount: 4,
        fridgeTypeId: 1,
        fridgeTypeName: "单门冰箱",
      },
      rate: 16,
    },
  ];
}

/** Mock 临期统计 */
export function createMockExpiringSummary(): ExpiringSummaryVO {
  return {
    expiringCount: 5,
    expiredCount: 2,
    totalExpiring: 7,
  };
}

/** Mock 消息轮询数据 */
export function createMockNotificationPoll(): NotificationPollVO {
  return {
    unreadCount: 4,
    summary: {},
    latestImportantNotice: {
      id: 9001,
      title: "关于冰箱模块上线体验的通知",
      content: "冰箱管理模块已开放体验，欢迎反馈使用建议。",
      type: "SYSTEM",
      typeLabel: "系统通知",
      priority: 2,
      status: "UNREAD",
      actionType: "NONE",
      createTime: "2026-12-18 09:00:00",
    },
  };
}
