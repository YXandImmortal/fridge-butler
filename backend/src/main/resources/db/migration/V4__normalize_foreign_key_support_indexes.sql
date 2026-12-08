-- 删除被唯一索引覆盖的冗余普通索引，并规范非唯一外键支撑索引名称。

ALTER TABLE sys_daily_tip
    DROP INDEX idx_tip_date;

ALTER TABLE sys_user
    DROP INDEX idx_sys_user_mobile;

ALTER TABLE biz_fridge
    RENAME INDEX fk_biz_fridge_fridge_type_id TO idx_biz_fridge_fridge_type_id;

ALTER TABLE biz_fridge_item
    RENAME INDEX fk_biz_fridge_item_category_id TO idx_biz_fridge_item_category_id;

ALTER TABLE biz_fridge_item
    RENAME INDEX fk_biz_fridge_item_item_unit_id TO idx_biz_fridge_item_item_unit_id;

ALTER TABLE biz_fridge_item
    RENAME INDEX fk_biz_fridge_item_operator_id TO idx_biz_fridge_item_operator_id;

ALTER TABLE biz_item_add_record
    RENAME INDEX fk_biz_item_add_record_item_unit_id TO idx_biz_item_add_record_item_unit_id;

ALTER TABLE biz_item_take_out_record
    RENAME INDEX fk_biz_item_take_out_record_item_unit_id TO idx_biz_item_take_out_record_item_unit_id;

ALTER TABLE biz_purchase_plan_item
    RENAME INDEX fk_biz_purchase_plan_item_category_id TO idx_biz_purchase_plan_item_category_id;

ALTER TABLE biz_purchase_plan_item
    RENAME INDEX fk_biz_purchase_plan_item_item_unit_id TO idx_biz_purchase_plan_item_item_unit_id;

ALTER TABLE biz_purchase_plan_template_item
    RENAME INDEX fk_biz_purchase_plan_template_item_category_id TO idx_biz_purchase_plan_template_item_category_id;

ALTER TABLE biz_purchase_plan_template_item
    RENAME INDEX fk_biz_purchase_plan_template_item_item_unit_id TO idx_biz_purchase_plan_template_item_item_unit_id;

ALTER TABLE sys_notification
    RENAME INDEX fk_sys_notification_item_id TO idx_sys_notification_item_id;

ALTER TABLE sys_oper_log
    RENAME INDEX fk_sys_oper_log_user_id TO idx_sys_oper_log_user_id;

ALTER TABLE sys_user
    RENAME INDEX fk_sys_user_role_id TO idx_sys_user_role_id;
