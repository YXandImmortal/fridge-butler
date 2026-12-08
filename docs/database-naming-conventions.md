# 数据库外键与索引命名规范

## 1. 目标

本规范用于 Fridge Butler 数据库迁移、结构审计和后续运维，确保外键与索引名称具有以下特性：

- 能直接识别所属表和字段。
- 能区分外键约束、普通索引和唯一索引。
- 复合索引能反映字段的真实顺序。
- 命名稳定、可读、可自动生成，避免日期、随机数和无意义序号。

## 2. 通用规则

1. 全部使用小写 `snake_case`。
2. 只使用英文字母、数字和下划线。
3. 表名使用迁移完成后的名称，例如 V2 后的 `biz_user_exp`。
4. 字段使用完整字段名，不使用含义不明的缩写。
5. 不添加日期、环境名、随机数或 `_1`、`_ibfk_1` 等无业务含义的后缀。
6. 复合索引严格按照字段在索引中的先后顺序命名。
7. 单个标识符不得超过 MySQL 的 64 字符限制；如果未来超长，使用事先约定的业务缩写，不直接机械截断。
8. 即使数据库只要求表内唯一，也应按全库可审计、可读的原则命名。

## 3. 外键约束

### 3.1 格式

```text
fk_<子表名>_<子字段名>
```

### 3.2 示例

| 外键关系 | 约束名称 |
|---|---|
| `sys_user.role_id → sys_role.id` | `fk_sys_user_role_id` |
| `ai_chat_message.session_id → ai_chat_session.session_id` | `fk_ai_chat_message_session_id` |
| `biz_fridge.owner_id → sys_user.id` | `fk_biz_fridge_owner_id` |
| `biz_fridge_item.category_id → biz_item_category.id` | `fk_biz_fridge_item_category_id` |
| `biz_purchase_plan_item.plan_id → biz_purchase_plan.id` | `fk_biz_purchase_plan_item_plan_id` |

如果同一个子字段需要引用多个父表，应优先重新审视表设计，而不是使用 `_1`、`_2` 区分。

## 4. 普通索引

### 4.1 格式

```text
idx_<表名>_<字段1>_<字段2>
```

单字段索引只保留一个字段名，复合索引按照实际字段顺序排列。

### 4.2 示例

| 索引定义 | 索引名称 |
|---|---|
| `biz_fridge(owner_id)` | `idx_biz_fridge_owner_id` |
| `biz_fridge_item(fridge_id)` | `idx_biz_fridge_item_fridge_id` |
| `ai_chat_message(session_id, create_time)` | `idx_ai_chat_message_session_id_create_time` |
| `ai_chat_session(user_id, last_active_time)` | `idx_ai_chat_session_user_id_last_active_time` |
| `sys_notification(user_id, status, is_deleted)` | `idx_sys_notification_user_id_status_is_deleted` |
| `sys_notification(user_id, is_deleted, create_time)` | `idx_sys_notification_user_id_is_deleted_create_time` |

## 5. 唯一索引和唯一约束

### 5.1 格式

```text
uk_<表名>_<字段1>_<字段2>
```

唯一约束及其对应的唯一索引在这里视为同一个逻辑对象，不再额外创建同字段的普通 `idx_` 索引。

### 5.2 示例

| 唯一约束定义 | 推荐名称 |
|---|---|
| `ai_chat_session(session_id)` | `uk_ai_chat_session_session_id` |
| `biz_fridge_capacity_rate(fridge_id)` | `uk_biz_fridge_capacity_rate_fridge_id` |
| `sys_activation_key(key_code)` | `uk_sys_activation_key_key_code` |
| `sys_role(role_code)` | `uk_sys_role_role_code` |
| `sys_user(username)` | `uk_sys_user_username` |
| `sys_user(mobile)` | `uk_sys_user_mobile` |
| `sys_user(email)` | `uk_sys_user_email` |
| `sys_config(config_key)` | `uk_sys_config_config_key` |
| `biz_daily_freshness_snapshot(user_id, snapshot_date)` | `uk_biz_daily_freshness_snapshot_user_id_snapshot_date` |
| `biz_monthly_report(user_id, year_month)` | `uk_biz_monthly_report_user_id_year_month` |
| `biz_user_badge(user_id, badge_code)` | `uk_biz_user_badge_user_id_badge_code` |
| `biz_user_action_counter(user_id, counter_type, count_date)` | `uk_biz_user_action_counter_user_id_counter_type_count_date` |

主键保持 MySQL 的 `PRIMARY`，不需要人为命名为 `pk_...`。

## 6. 外键支撑索引

外键约束和外键支撑索引不是同一个对象，必须分别命名：

```text
外键约束：fk_biz_fridge_item_fridge_id
支撑索引：idx_biz_fridge_item_fridge_id
```

### 6.1 最左匹配原则

只要外键字段位于已有索引的最左侧，该索引就可以作为支撑索引，不应重复创建单字段索引。例如：

```text
idx_ai_chat_message_session_id_create_time
```

可以同时服务于 `fk_ai_chat_message_session_id` 和按会话、时间查询消息。

如果字段不在最左侧，则不能作为该外键的支撑索引。例如：

```text
idx_sys_notification_user_id_item_id_type_status_is_deleted
```

可以支撑 `user_id` 外键，但不能支撑 `item_id` 外键；后者需要独立的 `idx_sys_notification_item_id`。

父表的主键或唯一索引不能替代子表的外键支撑索引。

### 6.2 避免自动命名

添加外键前，应检查子表是否存在最左匹配索引。缺失时，应显式创建符合本规范的索引，避免依赖数据库自动生成的索引名称。

## 7. 其他数据库对象

后续如增加其他对象，可沿用以下扩展规则：

```text
全文索引：ft_<表名>_<字段名>
空间索引：sp_<表名>_<字段名>
CHECK 约束：ck_<表名>_<业务含义>
```

外键支撑索引仍然只使用 `idx_`，不使用 `fk_`，以便在审计时区分约束和索引。

## 8. 审计与迁移要求

1. 已执行的迁移脚本不因命名调整而修改，应通过新的版本处理。
2. 重命名或新增索引前，先检查是否存在同字段、同顺序或可复用的索引，避免重复。
3. 外键审计必须同时检查约束名称、子表支撑索引和父表引用键。
4. 索引审计必须结合查询用途和最左匹配原则，不能只按字段逐项机械添加。
5. 外键或索引重命名应先在独立数据库副本中验证，再安排到现有环境。
