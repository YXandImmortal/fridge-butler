/**
 * 成就与游戏化系统类型定义
 */

export interface LevelIconVO {
  snowman?: string
  iceCream?: string
  ice?: string
  snowflake?: string
}

export interface StreakInfoVO {
  currentStreak: number
  maxStreak: number
  protectRemaining: number
  protectTotal: number
  protectAutoEnabled: boolean
  meltWarning: boolean
}

export interface OverviewVO {
  level: LevelInfoVO
  streak: StreakInfoVO
  badges: BadgeVO[]
  todayExp: number
  todayExpLimit: number
  freshnessScore: number
  scoreGrade: string
  freshnessDimensions?: FreshnessDimensionVO[]
  heatmap?: HeatmapDayVO[]
  settings: AchievementSettingsVO
}

export interface BadgeVO {
  code: string
  name: string
  iconClass: string
  description: string
  unlocked: boolean
  unlockedAt?: string
  expReward: number
  unlockConditionDesc: string
}

export interface ExpLogRecordVO {
  id: number
  actionType: string
  actionDesc: string
  expGained: number
  expBalance: number
  createdAt: string
}

export interface ExpLogPageVO {
  records: ExpLogRecordVO[]
  total: number
  page: number
  size: number
  pages: number
}

export interface FreshnessDimensionVO {
  score: number
  label: string
}

export interface LevelInfoVO {
  currentLevel: number
  title: string
  currentExp: number
  requiredExp: number
  totalExp: number
  icons: LevelIconVO
  progressPercent: number
  nextLevel?: NextLevelInfoVO
}

export interface NextLevelInfoVO {
  level: number
  title: string
  requiredExp: number
  icons: LevelIconVO
}

export interface FreshnessScoreVO {
  score: number
  grade: string
  dimensions: FreshnessDimensionVO[]
  evaluateAt?: string
}

export interface HeatmapDayVO {
  date: string
  score: number
  grade: string
  hasExpired: boolean
}

export interface MonthlyReportVO {
  yearMonth: string
  avgScore: number
  maxScore: number
  minScore: number
  expiredCount: number
  nearExpiredCount: number
  wastedAmount: number
  ecoValue: number
  itemInCount: number
  itemOutCount: number
  newBadges?: BadgeVO[]
  levelChange?: string
  maxStreak?: number
  viewed: boolean
}

export interface AchievementSettingsVO {
  panelHidden: boolean
  autoStreakProtect: boolean
  streakProtectNotify: boolean
}

export interface ApiResponse {
  code: number
  message: string
  data: OverviewVO | BadgeVO[] | ExpLogPageVO | FreshnessScoreVO | HeatmapDayVO[] | MonthlyReportVO | AchievementSettingsVO | null
}
