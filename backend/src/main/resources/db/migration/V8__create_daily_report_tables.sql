create table biz_daily_report_setting
(
    id bigint auto_increment primary key,
    user_id bigint not null comment '用户ID，关联 sys_user',
    enabled tinyint default 1 not null comment '是否开启每日冰箱报告邮件：1=开启，0=关闭',
    create_time datetime default CURRENT_TIMESTAMP not null,
    update_time datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间',
    constraint uk_biz_daily_report_setting_user_id
        unique (user_id),
    constraint fk_biz_daily_report_setting_user_id
        foreign key (user_id) references sys_user (id)
)
comment '用户每日冰箱报告邮件设置表';

create table sys_daily_report_log
(
    id bigint auto_increment primary key,
    user_id bigint not null comment '用户ID，关联 sys_user',
    report_date date not null comment '报告业务日期（Asia/Shanghai）',
    attempt_count tinyint default 0 not null comment '当日已尝试发送次数，上限 3',
    status varchar(16) default 'PENDING' not null comment '发送状态：PENDING/SUCCESS/FAILED',
    permanent_failure tinyint default 0 not null comment '是否不可重试（收件人无效）：1=是',
    last_error varchar(255) null comment '最近一次失败原因摘要',
    last_attempt_at datetime null comment '最近一次尝试时间',
    create_time datetime default CURRENT_TIMESTAMP not null,
    update_time datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间',
    constraint uk_sys_daily_report_log_user_id_report_date
        unique (user_id, report_date),
    constraint fk_sys_daily_report_log_user_id
        foreign key (user_id) references sys_user (id)
)
comment '每日冰箱报告邮件发送记录表';

create index idx_sys_daily_report_log_report_date_status
    on sys_daily_report_log (report_date, status);
