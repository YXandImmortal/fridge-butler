-- 为游戏化与用户业务数据表补齐 biz_ 前缀。
-- 仅重命名表，不改变字段、索引、约束或业务数据。
RENAME TABLE
    daily_freshness_snapshot TO biz_daily_freshness_snapshot,
    monthly_report TO biz_monthly_report,
    user_achievement_setting TO biz_user_achievement_setting,
    user_action_counter TO biz_user_action_counter,
    user_badge TO biz_user_badge,
    user_exp TO biz_user_exp,
    user_exp_log TO biz_user_exp_log,
    user_streak TO biz_user_streak;
