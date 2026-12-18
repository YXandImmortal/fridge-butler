package com.yx.fridgebutler.service;

import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;

/**
 * 普通用户账号初始化服务。
 * <p>统一负责注册开关/激活开关读取、新用户创建及成就、通知等初始化数据，供网页注册与微信自动注册复用。</p>
 */
public interface UserAccountProvisioningService {

    /**
     * 是否开放新用户注册（读取 sys.register_open，缺省开放）。
     *
     * @return true 表示允许注册
     */
    boolean isRegistrationOpen();

    /**
     * 是否需要密钥激活（读取 sys.require_activation_key，缺省关闭）。
     *
     * @return true 表示新用户默认未激活
     */
    boolean isActivationRequired();

    /**
     * 创建网页注册普通用户并初始化相关数据。
     *
     * @param username    用户名
     * @param rawPassword 明文密码
     * @param mobile      手机号，可为 null
     * @param email       邮箱，可为 null
     * @return 新用户、角色及初始等级信息
     */
    ProvisionedUser createWebUser(String username, String rawPassword, String mobile, String email);

    /**
     * 创建微信手机号自动注册普通用户并初始化相关数据。
     *
     * @param mobile 微信手机号（大陆 11 位）
     * @return 新用户、角色及初始等级信息
     */
    ProvisionedUser createWechatUser(String mobile);

    /**
     * 新用户创建结果。
     *
     * @param user         已保存的新用户
     * @param role         普通用户角色
     * @param initialLevel 初始化后的等级信息
     */
    record ProvisionedUser(SysUser user, SysRole role, LevelInfoVO initialLevel) {
    }
}
