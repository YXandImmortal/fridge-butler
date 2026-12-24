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
