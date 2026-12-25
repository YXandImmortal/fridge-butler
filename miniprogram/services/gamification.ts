import { http } from "./request";

/** 等级图标数量 */
export interface LevelIconsVO {
  snowman?: number;
  iceCream?: number;
  ice?: number;
  snowflake?: number;
}

/** 下一等级信息 */
export interface NextLevelInfoVO {
  level?: number;
  title?: string;
  requiredExp?: number;
  icons?: LevelIconsVO;
}

/** 等级信息 */
export interface LevelInfoVO {
  currentLevel?: number;
  title?: string;
  currentExp?: number;
  requiredExp?: number;
  totalExp?: number;
  icons?: LevelIconsVO;
  progressPercent?: number;
  nextLevel?: NextLevelInfoVO;
}

/** 冰鲜连续信息 */
export interface StreakInfoVO {
  currentStreak?: number;
  maxStreak?: number;
  protectRemaining?: number;
  protectTotal?: number;
  protectAutoEnabled?: boolean;
  meltWarning?: boolean;
}

/** 徽章 */
export interface BadgeVO {
  code?: string;
  name?: string;
  iconClass?: string;
  description?: string;
  unlocked?: boolean;
  unlockedAt?: string;
  expReward?: number;
  unlockConditionDesc?: string;
}

/** 保鲜评分维度 */
export interface FreshnessDimensionVO {
  label?: string;
  score?: number;
}

/** 成就设置 */
export interface AchievementSettingsVO {
  panelHidden?: boolean;
  autoStreakProtect?: boolean;
  streakProtectNotify?: boolean;
}

/** 本次操作解锁的徽章 */
export interface BadgeUnlockInfo {
  code?: string;
  name?: string;
  iconClass?: string;
  description?: string;
  expReward?: number;
}

/** 成就总览 */
export interface UserAchievementOverviewVO {
  level?: LevelInfoVO;
  streak?: StreakInfoVO;
  badges?: BadgeVO[];
  todayExp?: number;
  todayExpLimit?: number;
  freshnessScore?: number;
  scoreGrade?: string;
  freshnessDimensions?: FreshnessDimensionVO[];
  heatmap?: HeatmapDayVO[];
  settings?: AchievementSettingsVO;
  expGained?: number;
  leveledUp?: boolean;
  badgesUnlocked?: BadgeUnlockInfo[];
}

/**
 * 查询当前用户的成就总览（等级、经验、冰鲜连续、保鲜评分、徽章）。
 */
export function getAchievementOverview(): Promise<UserAchievementOverviewVO> {
  return http.get<UserAchievementOverviewVO>("/gamification/overview");
}

/** 经验流水 */
export interface ExpLogVO {
  id?: number;
  actionType?: string;
  actionDesc?: string;
  expGained?: number;
  expBalance?: number;
  createdAt?: string;
}

/** 分页结果 */
export interface PageResult<T> {
  list?: T[];
  total?: number;
}

/**
 * 查询徽章墙（全部徽章，含未解锁）。
 */
export function listBadges(): Promise<BadgeVO[]> {
  return http.get<BadgeVO[]>("/gamification/badges");
}

/**
 * 分页查询经验流水。
 * @param page 页码，从 1 开始
 * @param size 每页数量，1~100
 */
export function getExpLog(page: number, size: number): Promise<PageResult<ExpLogVO>> {
  return http.get<PageResult<ExpLogVO>>("/gamification/exp-log", { page, size });
}

/** 保鲜评分 */
export interface FreshnessScoreVO {
  score?: number;
  grade?: string;
  freshnessScore?: number;
  turnoverScore?: number;
  expiredControlScore?: number;
  capacityScore?: number;
}

/** 月度报告 */
export interface MonthlyReportVO {
  yearMonth?: string;
  avgScore?: number;
  maxScore?: number;
  minScore?: number;
  expiredCount?: number;
  expiringCount?: number;
  wastedAmount?: number;
  savedKg?: number;
  co2Saved?: number;
  waterSaved?: number;
  itemsAdded?: number;
  itemsTakenOut?: number;
  newBadges?: BadgeVO[];
  levelStart?: number;
  levelEnd?: number;
  streakMax?: number;
  viewed?: boolean;
  expGained?: number;
  dailyExpToday?: number;
  dailyExpLimit?: number;
  leveledUp?: boolean;
  currentLevel?: number;
  level?: LevelInfoVO;
  badgesUnlocked?: BadgeUnlockInfo[];
}

/** 月度报告查看奖励 */
export interface MonthlyReportRewardVO {
  firstView?: boolean;
  expGained?: number;
  dailyExpToday?: number;
  dailyExpLimit?: number;
  leveledUp?: boolean;
  level?: LevelInfoVO;
  badgesUnlocked?: BadgeVO[];
}

/** 成就设置更新参数（至少提交一项） */
export interface AchievementSettingsUpdatePayload {
  panelHidden?: boolean;
  autoStreakProtect?: boolean;
  streakProtectNotify?: boolean;
}

/**
 * 查询指定月份的月度报告。
 * @param yearMonth 年月，如 2026-12
 * @returns 月度报告；报告不存在时返回 null
 */
export function getMonthlyReport(yearMonth: string): Promise<MonthlyReportVO | null> {
  return http.get<MonthlyReportVO | null>("/gamification/monthly-report", { yearMonth });
}

/**
 * 标记月度报告为已查看，首次查看时发放经验与徽章。
 * @param yearMonth 年月，如 2026-12
 */
export function viewMonthlyReport(yearMonth: string): Promise<MonthlyReportRewardVO> {
  return http.post<MonthlyReportRewardVO>("/gamification/monthly-report/view", { yearMonth });
}

/**
 * 查询当日实时保鲜评分（含四个维度得分）。
 */
export function getFreshnessScore(): Promise<FreshnessScoreVO> {
  return http.get<FreshnessScoreVO>("/gamification/freshness-score");
}

/**
 * 查询成就系统设置。
 */
export function getAchievementSettings(): Promise<AchievementSettingsVO> {
  return http.get<AchievementSettingsVO>("/gamification/settings");
}

/**
 * 更新成就系统设置（支持仅更新部分字段，至少提交一项）。
 */
export function updateAchievementSettings(payload: AchievementSettingsUpdatePayload): Promise<void> {
  return http.post<void>("/gamification/settings/update", payload);
}

/** 热力图单日数据 */
export interface HeatmapDayVO {
  date?: string;
  /** 评分，-1 表示无数据 */
  score?: number;
  /** 评分等级，无数据时为 "-" */
  grade?: string;
  hasExpired?: boolean;
}

/**
 * 查询热力图数据。
 * @param days 天数（90 / 180 / 365），其他值后端按 90 处理
 */
export function getHeatmap(days: number): Promise<HeatmapDayVO[]> {
  return http.get<HeatmapDayVO[]>("/gamification/heatmap", { days });
}

/** 进入数据中心的结果 */
export interface DataCenterEnterVO {
  expGained?: number;
  dailyExpToday?: number;
  dailyExpLimit?: number;
  leveledUp?: boolean;
  currentLevel?: number;
  level?: LevelInfoVO;
  badgesUnlocked?: BadgeUnlockInfo[];
}

/**
 * 进入数据中心（后端统一发放经验并触发徽章判定）。
 */
export function enterDataCenter(): Promise<DataCenterEnterVO> {
  return http.post<DataCenterEnterVO>("/gamification/data-center/enter");
}
