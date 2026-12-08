-- 按数据库命名规范处理其余普通索引和唯一索引名称。

ALTER TABLE ai_chat_message
    RENAME INDEX idx_session_time TO idx_ai_chat_message_session_id_create_time;

ALTER TABLE ai_chat_session
    RENAME INDEX idx_user_active TO idx_ai_chat_session_user_id_last_active_time;

ALTER TABLE ai_chat_session
    RENAME INDEX uk_session TO uk_ai_chat_session_session_id;

ALTER TABLE ai_request_log
    RENAME INDEX idx_ai_request_create_time TO idx_ai_request_log_create_time;

ALTER TABLE ai_request_log
    RENAME INDEX idx_ai_request_status_time TO idx_ai_request_log_status_create_time;

ALTER TABLE biz_daily_freshness_snapshot
    RENAME INDEX uk_user_date TO uk_biz_daily_freshness_snapshot_user_id_snapshot_date;

ALTER TABLE biz_fridge
    RENAME INDEX idx_owner_id TO idx_biz_fridge_owner_id;

ALTER TABLE biz_fridge_capacity_rate
    RENAME INDEX idx_calculate_time TO idx_biz_fridge_capacity_rate_last_calculate_time;

ALTER TABLE biz_fridge_capacity_rate
    RENAME INDEX uk_fridge_id TO uk_biz_fridge_capacity_rate_fridge_id;

ALTER TABLE biz_fridge_item
    RENAME INDEX idx_fridge_id TO idx_biz_fridge_item_fridge_id;

ALTER TABLE biz_fridge_item
    RENAME INDEX idx_item_name TO idx_biz_fridge_item_item_name;

ALTER TABLE biz_item_add_record
    RENAME INDEX idx_create_time TO idx_biz_item_add_record_create_time;

ALTER TABLE biz_item_add_record
    RENAME INDEX idx_fridge_id TO idx_biz_item_add_record_fridge_id;

ALTER TABLE biz_item_add_record
    RENAME INDEX idx_item_id TO idx_biz_item_add_record_item_id;

ALTER TABLE biz_item_add_record
    RENAME INDEX idx_operator_id TO idx_biz_item_add_record_operator_id;

ALTER TABLE biz_item_category
    RENAME INDEX idx_owner_id TO idx_biz_item_category_owner_id;

ALTER TABLE biz_item_change_record
    RENAME INDEX idx_change_type TO idx_biz_item_change_record_change_type;

ALTER TABLE biz_item_change_record
    RENAME INDEX idx_create_time TO idx_biz_item_change_record_create_time;

ALTER TABLE biz_item_change_record
    RENAME INDEX idx_fridge_id TO idx_biz_item_change_record_fridge_id;

ALTER TABLE biz_item_change_record
    RENAME INDEX idx_item_id TO idx_biz_item_change_record_item_id;

ALTER TABLE biz_item_change_record
    RENAME INDEX idx_operator_id TO idx_biz_item_change_record_operator_id;

ALTER TABLE biz_item_take_out_record
    RENAME INDEX idx_create_time TO idx_biz_item_take_out_record_create_time;

ALTER TABLE biz_item_take_out_record
    RENAME INDEX idx_fridge_id TO idx_biz_item_take_out_record_fridge_id;

ALTER TABLE biz_item_take_out_record
    RENAME INDEX idx_item_id TO idx_biz_item_take_out_record_item_id;

ALTER TABLE biz_item_take_out_record
    RENAME INDEX idx_operator_id TO idx_biz_item_take_out_record_operator_id;

ALTER TABLE biz_item_unit
    RENAME INDEX idx_owner_id TO idx_biz_item_unit_owner_id;

ALTER TABLE biz_item_unit
    RENAME INDEX idx_unit_type TO idx_biz_item_unit_unit_type_id;

ALTER TABLE biz_monthly_report
    RENAME INDEX uk_user_month TO uk_biz_monthly_report_user_id_year_month;

ALTER TABLE biz_purchase_plan
    RENAME INDEX idx_fridge_id TO idx_biz_purchase_plan_fridge_id;

ALTER TABLE biz_purchase_plan
    RENAME INDEX idx_status TO idx_biz_purchase_plan_plan_status;

ALTER TABLE biz_purchase_plan
    RENAME INDEX idx_user_id TO idx_biz_purchase_plan_user_id;

ALTER TABLE biz_purchase_plan_item
    RENAME INDEX idx_plan_id TO idx_biz_purchase_plan_item_plan_id;

ALTER TABLE biz_purchase_plan_item
    RENAME INDEX idx_status TO idx_biz_purchase_plan_item_status;

ALTER TABLE biz_purchase_plan_template
    RENAME INDEX idx_user_id TO idx_biz_purchase_plan_template_user_id;

ALTER TABLE biz_purchase_plan_template_item
    RENAME INDEX idx_template_id TO idx_biz_purchase_plan_template_item_template_id;

ALTER TABLE biz_unit_type
    RENAME INDEX idx_owner_id TO idx_biz_unit_type_owner_id;

ALTER TABLE biz_user_achievement_setting
    RENAME INDEX user_id TO uk_biz_user_achievement_setting_user_id;

ALTER TABLE biz_user_action_counter
    RENAME INDEX uk_user_type_date TO uk_biz_user_action_counter_user_id_counter_type_count_date;

ALTER TABLE biz_user_badge
    RENAME INDEX uk_user_badge TO uk_biz_user_badge_user_id_badge_code;

ALTER TABLE biz_user_exp
    RENAME INDEX user_id TO uk_biz_user_exp_user_id;

ALTER TABLE biz_user_exp_log
    RENAME INDEX idx_user_date TO idx_biz_user_exp_log_user_id_created_at;

ALTER TABLE biz_user_streak
    RENAME INDEX user_id TO uk_biz_user_streak_user_id;

ALTER TABLE sys_activation_key
    RENAME INDEX idx_bound_user_id TO idx_sys_activation_key_bound_user_id;

ALTER TABLE sys_activation_key
    RENAME INDEX idx_status TO idx_sys_activation_key_status;

ALTER TABLE sys_activation_key
    RENAME INDEX uk_key_code TO uk_sys_activation_key_key_code;

ALTER TABLE sys_config
    RENAME INDEX config_key TO uk_sys_config_config_key;

ALTER TABLE sys_daily_tip
    RENAME INDEX uk_tip_date TO uk_sys_daily_tip_tip_date;

ALTER TABLE sys_important_notice
    RENAME INDEX idx_important_notice_create_time TO idx_sys_important_notice_create_time;

ALTER TABLE sys_notification
    RENAME INDEX idx_notification_fridge_type_status TO idx_sys_notification_fridge_id_type_status_is_deleted;

ALTER TABLE sys_notification
    RENAME INDEX idx_notification_user_item_type TO idx_sys_notification_user_id_item_id_type_status_is_deleted;

ALTER TABLE sys_notification
    RENAME INDEX idx_notification_user_status TO idx_sys_notification_user_id_status_is_deleted;

ALTER TABLE sys_notification
    RENAME INDEX idx_notification_user_time TO idx_sys_notification_user_id_is_deleted_create_time;

ALTER TABLE sys_notification
    RENAME INDEX idx_notification_user_type TO idx_sys_notification_user_id_type_status_is_deleted;

ALTER TABLE sys_role
    RENAME INDEX uk_role_code TO uk_sys_role_role_code;

ALTER TABLE sys_user
    RENAME INDEX email TO uk_sys_user_email;

ALTER TABLE sys_user
    RENAME INDEX uk_mobile TO uk_sys_user_mobile;

ALTER TABLE sys_user
    RENAME INDEX uk_username TO uk_sys_user_username;
