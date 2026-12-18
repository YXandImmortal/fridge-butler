create table sys_user_wechat
(
    id bigint auto_increment primary key,
    user_id bigint not null comment '用户ID，关联 sys_user',
    app_id varchar(64) not null comment '微信小程序 AppID',
    openid varchar(64) not null comment '微信 openid',
    unionid varchar(64) null comment '微信 unionid',
    nickname varchar(64) null comment '微信昵称',
    avatar_url varchar(512) null comment '微信头像 URL',
    create_time datetime default CURRENT_TIMESTAMP not null,
    update_time datetime default CURRENT_TIMESTAMP null on update CURRENT_TIMESTAMP comment '更新时间',
    last_login_time datetime null comment '最后微信登录时间',
    constraint uk_sys_user_wechat_app_id_openid
        unique (app_id, openid),
    constraint uk_sys_user_wechat_app_id_user_id
        unique (app_id, user_id),
    constraint fk_sys_user_wechat_user_id
        foreign key (user_id) references sys_user (id)
)
comment '用户微信小程序绑定表';

create index idx_sys_user_wechat_user_id
    on sys_user_wechat (user_id);

create index idx_sys_user_wechat_unionid
    on sys_user_wechat (unionid);
