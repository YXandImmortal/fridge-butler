-- 规范 V1 遗留的 8 个用户外键名称，保持原有字段、引用关系和删除策略不变。

ALTER TABLE biz_daily_freshness_snapshot
    DROP FOREIGN KEY biz_daily_freshness_snapshot_ibfk_1,
    ADD CONSTRAINT fk_biz_daily_freshness_snapshot_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_monthly_report
    DROP FOREIGN KEY biz_monthly_report_ibfk_1,
    ADD CONSTRAINT fk_biz_monthly_report_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_user_achievement_setting
    DROP FOREIGN KEY biz_user_achievement_setting_ibfk_1,
    ADD CONSTRAINT fk_biz_user_achievement_setting_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_user_action_counter
    DROP FOREIGN KEY biz_user_action_counter_ibfk_1,
    ADD CONSTRAINT fk_biz_user_action_counter_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_user_badge
    DROP FOREIGN KEY biz_user_badge_ibfk_1,
    ADD CONSTRAINT fk_biz_user_badge_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_user_exp
    DROP FOREIGN KEY biz_user_exp_ibfk_1,
    ADD CONSTRAINT fk_biz_user_exp_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_user_exp_log
    DROP FOREIGN KEY biz_user_exp_log_ibfk_1,
    ADD CONSTRAINT fk_biz_user_exp_log_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_user_streak
    DROP FOREIGN KEY biz_user_streak_ibfk_1,
    ADD CONSTRAINT fk_biz_user_streak_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;
