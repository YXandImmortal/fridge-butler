import type { FridgeVO } from "../services/fridge";
import type { ExpiringSummaryVO } from "../services/item";
import type { LoginVO } from "../services/auth";
import type { NotificationPollVO, NotificationVO } from "../services/notification";
import type { ItemCategoryVO, ItemUnitVO, ItemVO, UnitTypeVO } from "../services/item";
import type { BadgeVO, ExpLogVO, HeatmapDayVO, MonthlyReportVO } from "../services/gamification";
import type {
  PurchasePlanItemVO,
  PurchasePlanTemplateItemVO,
  PurchasePlanTemplateVO,
  PurchasePlanVO,
  SceneTemplateVO,
} from "../services/purchase";
import type { ImportantNoticeVO } from "../services/admin";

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

/** 创建初始 Mock 消息通知数据（4 条未读 + 4 条已读） */
export function createInitialNotificationRecords(): NotificationVO[] {
  return [
    {
      id: 9001,
      title: "关于冰箱模块上线体验的通知",
      content: "冰箱管理模块已开放体验，欢迎反馈使用建议。",
      type: "IMPORTANT_NOTICE",
      typeLabel: "重要通知",
      priority: 2,
      status: "UNREAD",
      actionType: "NONE",
      actionPayload: {},
      createTime: "2026-12-18 09:00:00",
    },
    {
      id: 9002,
      title: "「牛奶」已过期",
      content: "主冰箱中的牛奶已过期，请及时处理。",
      type: "EXPIRED",
      typeLabel: "已过期",
      priority: 2,
      status: "UNREAD",
      actionType: "VIEW_ITEM",
      actionPayload: { fridgeId: 101, itemId: 1001 },
      createTime: "2026-12-23 08:30:00",
    },
    {
      id: 9003,
      title: "「生菜」将在1天内过期",
      content: "主冰箱中的生菜将在1天内过期，建议尽快食用。",
      type: "EXPIRING_CRITICAL",
      typeLabel: "1天内过期",
      priority: 2,
      status: "UNREAD",
      actionType: "VIEW_ITEM",
      actionPayload: { fridgeId: 101, itemId: 1012 },
      createTime: "2026-12-23 08:00:00",
    },
    {
      id: 9004,
      title: "冰箱容量预警",
      content: "「主冰箱」空间利用率已达 72%，建议整理或清理。",
      type: "CAPACITY_WARNING",
      typeLabel: "容量预警",
      priority: 1,
      status: "UNREAD",
      actionType: "VIEW_FRIDGE",
      actionPayload: { fridgeId: 101 },
      createTime: "2026-12-22 20:00:00",
    },
    {
      id: 9005,
      title: "绑定邮箱提醒",
      content: "绑定邮箱后可接收采购清单与账号安全通知。",
      type: "BIND_EMAIL_REMINDER",
      typeLabel: "绑定邮箱提醒",
      priority: 1,
      status: "READ",
      actionType: "BIND_EMAIL",
      actionPayload: {},
      createTime: "2026-12-21 09:00:00",
      readTime: "2026-12-21 10:00:00",
    },
    {
      id: 9006,
      title: "「酸奶」将在3天内过期",
      content: "主冰箱中的酸奶将在3天内过期，建议尽快食用。",
      type: "EXPIRING_WARNING",
      typeLabel: "3天内过期",
      priority: 1,
      status: "READ",
      actionType: "VIEW_ITEM",
      actionPayload: { fridgeId: 101, itemId: 1006 },
      createTime: "2026-12-21 08:00:00",
      readTime: "2026-12-21 10:00:00",
    },
    {
      id: 9007,
      title: "欢迎来到冰箱管家！",
      content: "感谢您注册使用冰箱管家，建议先完成新手指引，体验智能冰箱管理功能。",
      type: "SYSTEM",
      typeLabel: "系统通知",
      priority: 0,
      status: "READ",
      actionType: "VIEW_GUIDE",
      actionPayload: {},
      createTime: "2026-12-20 10:00:00",
      readTime: "2026-12-20 12:00:00",
    },
    {
      id: 9008,
      title: "「黄油」将在7天内过期",
      content: "主冰箱中的黄油将在7天内过期，建议尽快食用。",
      type: "EXPIRING_NOTICE",
      typeLabel: "7天内过期",
      priority: 0,
      status: "READ",
      actionType: "VIEW_ITEM",
      actionPayload: { fridgeId: 101, itemId: 1011 },
      createTime: "2026-12-19 08:00:00",
      readTime: "2026-12-19 09:00:00",
    },
    ...createMockHistoryNotifications(),
  ];
}

/** 创建 16 条已读历史 Mock 消息，用于覆盖消息分页加载 */
function createMockHistoryNotifications(): NotificationVO[] {
  const samples = [
    {
      type: "SYSTEM",
      typeLabel: "系统通知",
      priority: 0,
      title: "系统安全提醒",
      content: "您的账号已完成登录安全校验。",
    },
    {
      type: "EXPIRING_NOTICE",
      typeLabel: "7天内过期",
      priority: 0,
      title: "「橙汁」将在7天内过期",
      content: "主冰箱中的橙汁将在7天内过期，建议尽快饮用。",
    },
    {
      type: "EXPIRING_WARNING",
      typeLabel: "3天内过期",
      priority: 1,
      title: "「鸡胸肉」将在3天内过期",
      content: "主冰箱中的鸡胸肉将在3天内过期，建议尽快食用。",
    },
    {
      type: "CAPACITY_WARNING",
      typeLabel: "容量预警",
      priority: 1,
      title: "冰箱容量预警",
      content: "「主冰箱」空间利用率较高，建议整理或清理。",
    },
  ];
  const records: NotificationVO[] = [];
  for (let index = 0; index < 16; index++) {
    const sample = samples[index % samples.length];
    const day = String(18 - Math.floor(index / 2)).padStart(2, "0");
    const hour = String(8 + (index % 2) * 6).padStart(2, "0");
    const createTime = `2026-12-${day} ${hour}:00:00`;
    records.push({
      id: 8900 - index,
      title: sample.title,
      content: sample.content,
      type: sample.type,
      typeLabel: sample.typeLabel,
      priority: sample.priority,
      status: "READ",
      actionType: "NONE",
      actionPayload: {},
      createTime,
      readTime: createTime,
    });
  }
  return records;
}

/** Mock 消息轮询数据 */
export function createMockNotificationPoll(): NotificationPollVO {
  const records = createInitialNotificationRecords();
  const unread = records.filter((item) => item.status === "UNREAD");
  const latestImportant = unread.find((item) => item.type === "IMPORTANT_NOTICE") || null;
  return {
    unreadCount: unread.length,
    summary: {},
    latestImportantNotice: latestImportant,
  };
}

const MOCK_ITEM_CATEGORIES: ItemCategoryVO[] = [
  { id: 1, categoryName: "蔬菜", isSystemDefault: true },
  { id: 2, categoryName: "水果", isSystemDefault: true },
  { id: 3, categoryName: "肉蛋", isSystemDefault: true },
  { id: 4, categoryName: "乳制品", isSystemDefault: true },
  { id: 5, categoryName: "饮料", isSystemDefault: true },
  { id: 6, categoryName: "主食熟食", isSystemDefault: true },
  { id: 7, categoryName: "调味品", isSystemDefault: true },
  { id: 101, categoryName: "冷冻食品", isSystemDefault: false },
];

const MOCK_ITEM_UNITS: ItemUnitVO[] = [
  { id: 1, unitName: "个", unitTypeId: 1, unitTypeName: "数量", isSystemDefault: true },
  { id: 2, unitName: "盒", unitTypeId: 2, unitTypeName: "包装", isSystemDefault: true },
  { id: 3, unitName: "瓶", unitTypeId: 2, unitTypeName: "包装", isSystemDefault: true },
  { id: 4, unitName: "袋", unitTypeId: 2, unitTypeName: "包装", isSystemDefault: true },
  { id: 5, unitName: "斤", unitTypeId: 3, unitTypeName: "重量", isSystemDefault: true },
  { id: 101, unitName: "毫升", unitTypeId: 101, unitTypeName: "容量", isSystemDefault: false },
  { id: 102, unitName: "升", unitTypeId: 101, unitTypeName: "容量", isSystemDefault: false },
];

/** 创建 Mock 物品分类列表 */
export function createMockItemCategories(): ItemCategoryVO[] {
  return MOCK_ITEM_CATEGORIES.map((item) => ({ ...item }));
}

/** 创建 Mock 物品单位列表 */
export function createMockItemUnits(): ItemUnitVO[] {
  return MOCK_ITEM_UNITS.map((item) => ({ ...item }));
}

/** 创建 Mock 单位类型列表（系统默认 + 1 个自定义） */
export function createMockUnitTypes(): UnitTypeVO[] {
  return [
    { id: 1, unitTypeName: "数量", isSystemDefault: true },
    { id: 2, unitTypeName: "包装", isSystemDefault: true },
    { id: 3, unitTypeName: "重量", isSystemDefault: true },
    { id: 101, unitTypeName: "容量", isSystemDefault: false },
  ];
}

function mockItem(
  id: number,
  fridgeId: number,
  itemName: string,
  categoryId: number,
  itemUnitId: number,
  itemNum: number,
  storageLocation: string,
  storedDate: string,
  productionDate: string,
  shelfLifeDays: number,
  remark: string,
): ItemVO {
  const category = MOCK_ITEM_CATEGORIES.find((item) => item.id === categoryId);
  const unit = MOCK_ITEM_UNITS.find((item) => item.id === itemUnitId);
  return {
    id,
    fridgeId,
    itemName,
    categoryId,
    categoryName: category?.categoryName || "未分类",
    itemUnitId,
    unitName: unit?.unitName || "",
    unitTypeId: unit?.unitTypeId,
    unitTypeName: unit?.unitTypeName,
    itemNum,
    storageLocation,
    storedDate,
    productionDate,
    shelfLifeDays,
    remark,
    createTime: "2026-12-20 10:00:00",
    updateTime: "2026-12-20 10:00:00",
  };
}

/** 创建初始 Mock 物品数据（主冰箱12件、客厅小冰箱6件、备用冰柜4件） */
export function createInitialItemRecords(): ItemVO[] {
  return [
    mockItem(1001, 101, "牛奶", 4, 2, 2, "冷藏室上层", "2026-12-21", "2026-12-19", 7, "早餐饮用"),
    mockItem(1002, 101, "鸡蛋", 3, 1, 10, "冷藏室中层", "2026-12-20", "2026-12-18", 30, ""),
    mockItem(1003, 101, "西红柿", 1, 1, 4, "果蔬抽屉", "2026-12-22", "2026-12-21", 7, ""),
    mockItem(1004, 101, "黄瓜", 1, 1, 3, "果蔬抽屉", "2026-12-22", "2026-12-21", 5, ""),
    mockItem(1005, 101, "苹果", 2, 1, 6, "冷藏室下层", "2026-12-20", "2026-12-18", 14, ""),
    mockItem(1006, 101, "酸奶", 4, 2, 4, "冷藏室上层", "2026-12-21", "2026-12-18", 15, "原味"),
    mockItem(1007, 101, "鸡胸肉", 3, 4, 2, "冷藏室下层", "2026-12-21", "2026-12-21", 3, "近期食用"),
    mockItem(1008, 101, "西兰花", 1, 1, 1, "果蔬抽屉", "2026-12-23", "2026-12-22", 5, ""),
    mockItem(1009, 101, "全麦面包", 6, 4, 1, "冷藏室中层", "2026-12-22", "2026-12-22", 5, ""),
    mockItem(1010, 101, "橙汁", 5, 3, 1, "门架", "2026-12-19", "2026-12-18", 12, ""),
    mockItem(1011, 101, "黄油", 4, 2, 1, "门架", "2026-12-15", "2026-12-15", 30, ""),
    mockItem(1012, 101, "生菜", 1, 4, 1, "果蔬抽屉", "2026-12-23", "2026-12-22", 4, ""),
    mockItem(1013, 102, "可乐", 5, 3, 4, "冷藏室", "2026-12-18", "2026-12-18", 60, ""),
    mockItem(1014, 102, "矿泉水", 5, 3, 6, "冷藏室", "2026-12-18", "2026-12-18", 180, ""),
    mockItem(1015, 102, "葡萄", 2, 2, 2, "冷藏室", "2026-12-21", "2026-12-20", 5, ""),
    mockItem(1016, 102, "草莓", 2, 2, 1, "冷藏室", "2026-12-22", "2026-12-22", 3, ""),
    mockItem(1017, 102, "啤酒", 5, 3, 3, "门架", "2026-12-15", "2026-12-15", 90, ""),
    mockItem(1018, 102, "橙子", 2, 1, 4, "冷藏室", "2026-12-20", "2026-12-19", 14, ""),
    mockItem(1019, 103, "猪肉", 3, 4, 3, "冷冻层", "2026-12-10", "2026-12-10", 90, ""),
    mockItem(1020, 103, "饺子", 6, 4, 2, "冷冻层", "2026-12-12", "2026-12-12", 60, ""),
    mockItem(1021, 103, "牛肉", 3, 4, 2, "冷冻层", "2026-12-08", "2026-12-08", 120, ""),
    mockItem(1022, 103, "冰淇淋", 6, 2, 1, "冷冻层", "2026-12-01", "2026-12-01", 180, ""),
  ];
}

function mockPurchaseItem(
  categories: ItemCategoryVO[],
  units: ItemUnitVO[],
  itemName: string,
  categoryId: number,
  plannedNum: number,
  itemUnitId: number,
  status: number,
  storeInFridge: boolean,
  remark?: string,
): PurchasePlanItemVO {
  const category = categories.find((item) => item.id === categoryId);
  const unit = units.find((item) => item.id === itemUnitId);
  return {
    itemName,
    categoryId,
    categoryName: category?.categoryName || "未分类",
    plannedNum,
    itemUnitId,
    itemUnitName: unit?.unitName || "",
    unitTypeId: unit?.unitTypeId,
    unitTypeName: unit?.unitTypeName,
    storeInFridge,
    status,
    remark,
  };
}

/** 创建初始 Mock 采购方案数据（待采购 / 已完成 / 已取消各一个） */
export function createInitialPurchasePlanRecords(): PurchasePlanVO[] {
  const categories = createMockItemCategories();
  const units = createMockItemUnits();
  const fridgeRecords = createInitialFridgeRecords();
  const mainFridgeId = fridgeRecords[0].fridge.id ?? 101;
  const livingFridgeId = fridgeRecords[1].fridge.id ?? 102;
  const spareFridgeId = fridgeRecords[2].fridge.id ?? 103;
  const records: PurchasePlanVO[] = [
    {
      id: 101,
      fridgeId: mainFridgeId,
      planName: "日常补货采购",
      source: "DAILY_RECOMMEND",
      sourceDesc: "日常 AI 推荐",
      planStatus: 1,
      createTime: "2026-12-23 09:30:00",
      updateTime: "2026-12-23 09:30:00",
      items: [
        mockPurchaseItem(categories, units, "牛奶", 4, 2, 2, 1, true),
        mockPurchaseItem(categories, units, "鸡蛋", 3, 10, 1, 1, true),
        mockPurchaseItem(categories, units, "西兰花", 1, 2, 1, 1, true),
        mockPurchaseItem(categories, units, "全麦面包", 6, 1, 4, 1, true),
      ],
    },
    {
      id: 102,
      fridgeId: livingFridgeId,
      planName: "家庭周末采购",
      source: "MANUAL_CREATE",
      sourceDesc: "手动创建",
      planStatus: 2,
      createTime: "2026-12-19 16:00:00",
      updateTime: "2026-12-20 10:30:00",
      items: [
        mockPurchaseItem(categories, units, "可乐", 5, 4, 3, 2, true),
        mockPurchaseItem(categories, units, "葡萄", 2, 1, 2, 4, false),
        mockPurchaseItem(categories, units, "冰淇淋", 6, 2, 2, 3, false, "家里还有，暂时跳过"),
      ],
    },
    {
      id: 103,
      fridgeId: spareFridgeId,
      planName: "周末烧烤采购",
      source: "SPECIAL_GENERATE",
      sourceDesc: "特殊场景 AI 生成",
      planStatus: 3,
      sceneDesc: "周末和朋友在家烧烤，4 人份食材采购",
      createTime: "2026-12-22 18:45:00",
      updateTime: "2026-12-22 19:10:00",
      items: [
        mockPurchaseItem(categories, units, "鸡翅", 3, 2, 5, 1, true),
        mockPurchaseItem(categories, units, "烧烤酱", 7, 1, 3, 1, true),
      ],
    },
  ];
  records.forEach((plan) => {
    (plan.items || []).forEach((item, index) => {
      item.id = (plan.id ?? 0) * 100 + index + 1;
      item.planId = plan.id;
    });
  });
  return records;
}

/** 创建 Mock 徽章墙数据（已解锁与未解锁各若干） */
export function createMockBadges(): BadgeVO[] {
  return [
    { code: "first_item", name: "初出茅庐", iconClass: "icon-a-Number1Badge", description: "首次添加食材", unlocked: true, unlockedAt: "2026-12-01 10:00:00", expReward: 50, unlockConditionDesc: "添加第一个食材" },
    { code: "fridge_master", name: "冰箱达人", iconClass: "icon-a-AcademyAward", description: "管理冰箱数达到3个", unlocked: true, unlockedAt: "2026-12-10 09:20:00", expReward: 50, unlockConditionDesc: "管理3个冰箱" },
    { code: "first_purchase_plan", name: "采购新手", iconClass: "icon-a-MedallionAward1", description: "首次创建采购方案", unlocked: true, unlockedAt: "2026-12-20 18:40:00", expReward: 50, unlockConditionDesc: "首次创建采购方案" },
    { code: "batch_master", name: "采购达人", iconClass: "icon-a-ChampionAward", description: "累计批量入库10次", unlocked: false, expReward: 50, unlockConditionDesc: "批量入库10次" },
    { code: "security_expert", name: "安全达人", iconClass: "icon-a-AwardShield", description: "完成邮箱绑定", unlocked: false, expReward: 50, unlockConditionDesc: "绑定邮箱" },
    { code: "zero_waste", name: "零浪费先锋", iconClass: "icon-a-MovieAward", description: "连续30天无过期", unlocked: false, expReward: 100, unlockConditionDesc: "连续30天无过期" },
    { code: "streak_guardian", name: "冰鲜守护者", iconClass: "icon-a-WinnerCup", description: "连续冰鲜90天", unlocked: false, expReward: 150, unlockConditionDesc: "连续冰鲜90天" },
    { code: "anniversary", name: "周年用户", iconClass: "icon-cake", description: "注册满1年", unlocked: false, expReward: 100, unlockConditionDesc: "注册满1年" },
  ];
}

/** 创建 Mock 经验流水（25 条，覆盖分页加载） */
export function createMockExpLogs(): ExpLogVO[] {
  const samples: Array<{ actionType: string; actionDesc: string; expGained: number }> = [
    { actionType: "ADD_ITEM", actionDesc: "添加食材「牛奶」", expGained: 5 },
    { actionType: "CONSUME_EXPIRING", actionDesc: "取出临期食材「生菜」", expGained: 8 },
    { actionType: "LOGIN", actionDesc: "每日登录", expGained: 2 },
    { actionType: "ORGANIZE", actionDesc: "整理冰箱", expGained: 6 },
    { actionType: "BADGE", actionDesc: "解锁徽章「初出茅庐」", expGained: 50 },
    { actionType: "STREAK_BONUS", actionDesc: "冰鲜连续 6 天加成", expGained: 10 },
    { actionType: "NO_EXPIRE", actionDesc: "今日无过期", expGained: 5 },
    { actionType: "BIND_EMAIL", actionDesc: "绑定邮箱", expGained: 20 },
  ];
  const records: ExpLogVO[] = [];
  let balance = 620;
  for (let index = 0; index < 25; index++) {
    const sample = samples[index % samples.length];
    const day = String(24 - Math.floor(index / 3)).padStart(2, "0");
    const hour = String(20 - (index % 8)).padStart(2, "0");
    records.push({
      id: 7000 - index,
      actionType: sample.actionType,
      actionDesc: sample.actionDesc,
      expGained: sample.expGained,
      expBalance: balance,
      createdAt: `2026-12-${day} ${hour}:15:00`,
    });
    balance -= sample.expGained;
  }
  return records;
}

/** Mock AI 会话 */
export interface MockAiSession {
  sessionId: string;
  title: string;
  lastActiveTime: string;
}

/** Mock AI 消息 */
export interface MockAiMessage {
  role: string;
  content: string;
  messageType?: string;
  data?: unknown;
  attachments?: unknown;
  createTime: string;
}

/** 创建 Mock 热力图数据（近 N 天，按日期升序） */
export function createMockHeatmap(days: number): HeatmapDayVO[] {
  const list: HeatmapDayVO[] = [];
  const now = new Date();
  for (let offset = days - 1; offset >= 0; offset--) {
    const date = new Date(now.getFullYear(), now.getMonth(), now.getDate() - offset);
    const dateText = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
    const seed = date.getFullYear() * 10000 + (date.getMonth() + 1) * 100 + date.getDate();
    if (seed % 7 === 0) {
      list.push({ date: dateText, score: -1, grade: "-", hasExpired: false });
      continue;
    }
    const score = 55 + (seed % 40);
    const grade = score >= 90 ? "S" : score >= 80 ? "A" : score >= 70 ? "B" : score >= 60 ? "C" : "D";
    list.push({ date: dateText, score, grade, hasExpired: seed % 11 === 0 });
  }
  return list;
}

/** 创建 Mock 特殊场景模板列表 */
export function createMockSceneTemplates(): SceneTemplateVO[] {
  return [
    { code: "hotpot", name: "火锅" },
    { code: "bbq", name: "烧烤" },
    { code: "family", name: "家庭聚餐" },
    { code: "baby", name: "宝宝辅食" },
  ];
}

function mockTemplateItem(
  categories: ItemCategoryVO[],
  units: ItemUnitVO[],
  itemName: string,
  categoryId: number,
  plannedNum: number,
  itemUnitId: number,
  storeInFridge: boolean,
): PurchasePlanTemplateItemVO {
  const category = categories.find((item) => item.id === categoryId);
  const unit = units.find((item) => item.id === itemUnitId);
  return {
    itemName,
    categoryId,
    categoryName: category?.categoryName || "未分类",
    plannedNum,
    itemUnitId,
    itemUnitName: unit?.unitName || "",
    unitTypeId: unit?.unitTypeId,
    unitTypeName: unit?.unitTypeName,
    storeInFridge,
  };
}

/** 创建初始 Mock 采购模板数据（每周补货 / 周末火锅） */
export function createInitialPurchaseTemplateRecords(): PurchasePlanTemplateVO[] {
  const categories = createMockItemCategories();
  const units = createMockItemUnits();
  const records: PurchasePlanTemplateVO[] = [
    {
      id: 201,
      templateName: "每周补货",
      sceneDesc: "牛奶、鸡蛋与常备蔬菜的例行补货",
      createTime: "2026-12-18 09:00:00",
      updateTime: "2026-12-18 09:00:00",
      items: [
        mockTemplateItem(categories, units, "牛奶", 4, 2, 2, true),
        mockTemplateItem(categories, units, "鸡蛋", 3, 10, 1, true),
        mockTemplateItem(categories, units, "西兰花", 1, 2, 1, true),
      ],
    },
    {
      id: 202,
      templateName: "周末火锅",
      sceneDesc: "3~4 人份火锅食材",
      createTime: "2026-12-20 18:30:00",
      updateTime: "2026-12-20 18:30:00",
      items: [
        mockTemplateItem(categories, units, "牛肉", 3, 2, 5, true),
        mockTemplateItem(categories, units, "白菜", 1, 2, 1, true),
        mockTemplateItem(categories, units, "火锅底料", 7, 1, 4, true),
      ],
    },
  ];
  records.forEach((template) => {
    const items = template.items || [];
    items.forEach((item, index) => {
      item.id = (template.id ?? 0) * 100 + index + 1;
      item.templateId = template.id;
      item.sortOrder = index;
    });
    template.itemCount = items.length;
  });
  return records;
}

/** 创建 Mock 月度报告（当前月与前两个月，均为未查看） */
export function createMockMonthlyReports(): MonthlyReportVO[] {
  const now = new Date();
  const presets = [
    { avgScore: 82, maxScore: 91, minScore: 68, expiredCount: 3, expiringCount: 5, wastedAmount: 46.5, savedKg: 6.4, co2Saved: 15.8, waterSaved: 1280, itemsAdded: 22, itemsTakenOut: 18, levelStart: 2, levelEnd: 3, streakMax: 12 },
    { avgScore: 76, maxScore: 88, minScore: 60, expiredCount: 6, expiringCount: 8, wastedAmount: 88.2, savedKg: 4.1, co2Saved: 10.2, waterSaved: 860, itemsAdded: 26, itemsTakenOut: 20, levelStart: 2, levelEnd: 2, streakMax: 9 },
    { avgScore: 71, maxScore: 84, minScore: 55, expiredCount: 9, expiringCount: 7, wastedAmount: 132.8, savedKg: 3.2, co2Saved: 8.6, waterSaved: 640, itemsAdded: 19, itemsTakenOut: 15, levelStart: 1, levelEnd: 2, streakMax: 7 },
  ];
  return presets.map((preset, offset) => {
    const date = new Date(now.getFullYear(), now.getMonth() - offset, 1);
    const yearMonth = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}`;
    return {
      yearMonth,
      ...preset,
      newBadges: offset === 0
        ? [
            {
              code: "first_item",
              name: "初出茅庐",
              iconClass: "icon-a-Number1Badge",
              description: "首次添加食材",
              unlocked: true,
              unlockedAt: `${yearMonth}-01 10:00:00`,
              expReward: 50,
              unlockConditionDesc: "添加第一个食材",
            },
          ]
        : [],
      viewed: false,
      expGained: 0,
      dailyExpToday: 35,
      dailyExpLimit: 150,
      leveledUp: false,
      currentLevel: preset.levelEnd,
      badgesUnlocked: [],
    };
  });
}

/** Mock 管理台账号（走查用）：admin 为超级管理员，user 为普通用户 */
export const MOCK_ADMIN_ACCOUNT = { account: "admin", password: "admin123" };
export const MOCK_USER_ACCOUNT = { account: "user", password: "user123" };

/** 创建 Mock 超级管理员登录结果 */
export function createMockAdminLoginVO(): LoginVO {
  return {
    token: "mock-admin-token",
    username: "admin",
    mobile: "13900139000",
    email: "admin@example.com",
    roleName: "超级管理员",
    roleCode: "SUPER_ADMIN",
    createTime: "2026-01-01 09:00:00",
    roleId: 1,
    userId: 1,
    rememberMe: false,
    avatar: "bot",
    expireTime: Date.now() + 24 * 60 * 60 * 1000,
    guideCompleted: true,
    requirePasswordChange: false,
    needActivation: false,
    isActivated: true,
    leveledUp: false,
    expGained: 0,
    dailyExpToday: 0,
    dailyExpLimit: 150,
    badgesUnlocked: [],
  };
}

/** 创建 Mock 管理端看板统计 */
export function createMockAdminDashboardStats() {
  return {
    userTotal: 1286,
    userToday: 23,
    fridgeTotal: 2140,
    itemTotal: 18632,
    activeToday: 412,
  };
}

/** 创建 Mock 管理端趋势（最近 days 天） */
export function createMockAdminTrend(days = 7) {
  const list: Array<{ date: string; newUsers: number; activeUsers: number }> = [];
  const now = new Date();
  const pad = (value: number) => String(value).padStart(2, "0");
  for (let i = days - 1; i >= 0; i -= 1) {
    const date = new Date(now.getTime() - i * 24 * 60 * 60 * 1000);
    const step = days - i;
    list.push({
      date: `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`,
      newUsers: 12 + (step * 7) % 19,
      activeUsers: 320 + (step * 53) % 180,
    });
  }
  return list;
}

/** 创建 Mock 系统健康概览 */
export function createMockAdminHealthOverview() {
  const checkedAt = "2026-12-25 23:00:00";
  return {
    overallStatus: "DEGRADED",
    score: 86,
    checkedAt,
    summary: { up: 4, degraded: 1, down: 0, unknown: 0, disabled: 1 },
    systemInfo: {
      systemName: "智鲜·引擎",
      version: "1.0.0",
      profile: "dev",
      buildTime: "2026-12-20 18:30:00",
      uptimeSeconds: 3 * 24 * 3600 + 5 * 3600 + 12 * 60,
    },
    components: [
      { key: "db", name: "数据库", status: "UP", latencyMs: 12, message: "连接池正常", checkedAt },
      { key: "cache", name: "缓存", status: "UP", latencyMs: 3, message: "", checkedAt },
      { key: "mail", name: "邮件服务", status: "UP", latencyMs: 180, message: "SMTP 可用", checkedAt },
      { key: "ai", name: "AI 服务", status: "DEGRADED", latencyMs: 2600, message: "最近 10 分钟平均响应偏慢", checkedAt },
      { key: "disk", name: "磁盘空间", status: "UP", message: "已用 42%", checkedAt },
      { key: "actuator", name: "监控端点", status: "DISABLED", message: "未开启", checkedAt },
    ],
  };
}

/** 创建初始 Mock 重要通知模板 */
export function createInitialImportantNotices(): ImportantNoticeVO[] {
  return [
    {
      id: 1,
      title: "系统维护通知",
      content: "本周六凌晨 2:00-4:00 进行系统维护，期间可能短暂无法访问。",
      priority: 1,
      status: "ACTIVE",
      broadcastCount: 2,
      broadcastTime: "2026-12-20 10:00:00",
      createTime: "2026-12-20 09:30:00",
    },
    {
      id: 2,
      title: "AI 管家功能上线",
      content: "智鲜·引擎新增 AI 冰箱管家，支持库存问答、临期提醒与菜谱推荐。",
      priority: 0,
      status: "ACTIVE",
      broadcastCount: 1,
      broadcastTime: "2026-12-22 12:00:00",
      createTime: "2026-12-22 11:30:00",
    },
    {
      id: 3,
      title: "旧版接口下线提醒",
      content: "旧版数据同步接口将于下月下线，请尽快升级客户端。",
      priority: 2,
      status: "CLOSED",
      broadcastCount: 3,
      broadcastTime: "2026-12-01 09:00:00",
      createTime: "2026-12-01 08:30:00",
    },
  ];
}


