-- 补全 19 张表之间的 39 个外键关系。
-- CASCADE 仅用于组合关系或缓存；SET NULL 仅用于可空且需保留记录的引用；其余使用 RESTRICT。

ALTER TABLE ai_chat_message
    ADD CONSTRAINT fk_ai_chat_message_session_id
        FOREIGN KEY (session_id) REFERENCES ai_chat_session (session_id)
        ON DELETE CASCADE;

ALTER TABLE ai_chat_session
    ADD CONSTRAINT fk_ai_chat_session_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_fridge
    ADD CONSTRAINT fk_biz_fridge_owner_id
        FOREIGN KEY (owner_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_fridge_fridge_type_id
        FOREIGN KEY (fridge_type_id) REFERENCES biz_fridge_type (id)
        ON DELETE SET NULL;

ALTER TABLE biz_fridge_capacity_rate
    ADD CONSTRAINT fk_biz_fridge_capacity_rate_fridge_id
        FOREIGN KEY (fridge_id) REFERENCES biz_fridge (id)
        ON DELETE CASCADE;

ALTER TABLE biz_fridge_item
    ADD CONSTRAINT fk_biz_fridge_item_fridge_id
        FOREIGN KEY (fridge_id) REFERENCES biz_fridge (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_fridge_item_item_unit_id
        FOREIGN KEY (item_unit_id) REFERENCES biz_item_unit (id)
        ON DELETE SET NULL,
    ADD CONSTRAINT fk_biz_fridge_item_operator_id
        FOREIGN KEY (operator_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_fridge_item_category_id
        FOREIGN KEY (category_id) REFERENCES biz_item_category (id)
        ON DELETE SET NULL;

ALTER TABLE biz_item_add_record
    ADD CONSTRAINT fk_biz_item_add_record_item_id
        FOREIGN KEY (item_id) REFERENCES biz_fridge_item (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_item_add_record_fridge_id
        FOREIGN KEY (fridge_id) REFERENCES biz_fridge (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_item_add_record_operator_id
        FOREIGN KEY (operator_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_item_add_record_item_unit_id
        FOREIGN KEY (item_unit_id) REFERENCES biz_item_unit (id)
        ON DELETE SET NULL;

ALTER TABLE biz_item_category
    ADD CONSTRAINT fk_biz_item_category_owner_id
        FOREIGN KEY (owner_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_item_change_record
    ADD CONSTRAINT fk_biz_item_change_record_item_id
        FOREIGN KEY (item_id) REFERENCES biz_fridge_item (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_item_change_record_fridge_id
        FOREIGN KEY (fridge_id) REFERENCES biz_fridge (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_item_change_record_operator_id
        FOREIGN KEY (operator_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_item_take_out_record
    ADD CONSTRAINT fk_biz_item_take_out_record_item_id
        FOREIGN KEY (item_id) REFERENCES biz_fridge_item (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_item_take_out_record_fridge_id
        FOREIGN KEY (fridge_id) REFERENCES biz_fridge (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_item_take_out_record_operator_id
        FOREIGN KEY (operator_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_item_take_out_record_item_unit_id
        FOREIGN KEY (item_unit_id) REFERENCES biz_item_unit (id)
        ON DELETE SET NULL;

ALTER TABLE biz_item_unit
    ADD CONSTRAINT fk_biz_item_unit_unit_type_id
        FOREIGN KEY (unit_type_id) REFERENCES biz_unit_type (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_item_unit_owner_id
        FOREIGN KEY (owner_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_unit_type
    ADD CONSTRAINT fk_biz_unit_type_owner_id
        FOREIGN KEY (owner_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_purchase_plan
    ADD CONSTRAINT fk_biz_purchase_plan_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_biz_purchase_plan_fridge_id
        FOREIGN KEY (fridge_id) REFERENCES biz_fridge (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_purchase_plan_item
    ADD CONSTRAINT fk_biz_purchase_plan_item_plan_id
        FOREIGN KEY (plan_id) REFERENCES biz_purchase_plan (id)
        ON DELETE CASCADE,
    ADD CONSTRAINT fk_biz_purchase_plan_item_category_id
        FOREIGN KEY (category_id) REFERENCES biz_item_category (id)
        ON DELETE SET NULL,
    ADD CONSTRAINT fk_biz_purchase_plan_item_item_unit_id
        FOREIGN KEY (item_unit_id) REFERENCES biz_item_unit (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_purchase_plan_template
    ADD CONSTRAINT fk_biz_purchase_plan_template_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE biz_purchase_plan_template_item
    ADD CONSTRAINT fk_biz_purchase_plan_template_item_template_id
        FOREIGN KEY (template_id) REFERENCES biz_purchase_plan_template (id)
        ON DELETE CASCADE,
    ADD CONSTRAINT fk_biz_purchase_plan_template_item_category_id
        FOREIGN KEY (category_id) REFERENCES biz_item_category (id)
        ON DELETE SET NULL,
    ADD CONSTRAINT fk_biz_purchase_plan_template_item_item_unit_id
        FOREIGN KEY (item_unit_id) REFERENCES biz_item_unit (id)
        ON DELETE RESTRICT;

ALTER TABLE sys_activation_key
    ADD CONSTRAINT fk_sys_activation_key_bound_user_id
        FOREIGN KEY (bound_user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT;

ALTER TABLE sys_notification
    ADD CONSTRAINT fk_sys_notification_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_sys_notification_fridge_id
        FOREIGN KEY (fridge_id) REFERENCES biz_fridge (id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_sys_notification_item_id
        FOREIGN KEY (item_id) REFERENCES biz_fridge_item (id)
        ON DELETE RESTRICT;

ALTER TABLE sys_oper_log
    ADD CONSTRAINT fk_sys_oper_log_user_id
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE SET NULL;

ALTER TABLE sys_user
    ADD CONSTRAINT fk_sys_user_role_id
        FOREIGN KEY (role_id) REFERENCES sys_role (id)
        ON DELETE RESTRICT;
