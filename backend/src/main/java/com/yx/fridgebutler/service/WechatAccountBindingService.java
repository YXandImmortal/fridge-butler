package com.yx.fridgebutler.service;

import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;

import java.util.Optional;

/**
 * 微信账号绑定与合并服务。
 * <p>负责在数据库事务内查询已绑定账号、合并已有手机号账号或自动注册新账号并写入绑定关系。</p>
 */
public interface WechatAccountBindingService {

    /**
     * 查询当前小程序下已绑定的账号，并更新绑定记录的最后登录时间。
     *
     * @param appId  小程序 AppID
     * @param openid 微信 openid
     * @return 已绑定账号；未绑定时返回空
     */
    Optional<BoundAccount> findBoundAccount(String appId, String openid);

    /**
     * 将 openid 绑定到手机号对应的已有普通用户，或自动注册新用户并绑定。
     *
     * @param appId   小程序 AppID
     * @param openid  微信 openid
     * @param unionid 微信 unionid，可为 null
     * @param mobile  大陆 11 位手机号
     * @return 绑定或创建后的账号与角色
     */
    BoundAccount bindOrCreate(String appId, String openid, String unionid, String mobile);

    /**
     * 绑定结果。
     *
     * @param user 用户
     * @param role 用户角色
     */
    record BoundAccount(SysUser user, SysRole role) {
    }
}
