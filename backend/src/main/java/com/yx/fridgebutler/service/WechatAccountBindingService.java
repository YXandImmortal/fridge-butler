package com.yx.fridgebutler.service;

import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;

import java.util.Optional;

/**
 * 微信账号绑定与合并服务。
 * <p>负责在数据库事务内查询已绑定账号、将邮箱账号绑定到微信 openid 或注册新账号并写入绑定关系。</p>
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
     * 将 openid 绑定到邮箱对应的已有普通用户。
     *
     * @param appId   小程序 AppID
     * @param openid  微信 openid
     * @param unionid 微信 unionid，可为 null
     * @param email   已注册账号的邮箱
     * @return 绑定后的账号与角色
     */
    BoundAccount bindByEmail(String appId, String openid, String unionid, String email);

    /**
     * 使用用户名注册新普通用户并绑定 openid。
     *
     * @param appId    小程序 AppID
     * @param openid   微信 openid
     * @param unionid  微信 unionid，可为 null
     * @param username 用户输入的用户名
     * @return 创建并绑定后的账号与角色
     */
    BoundAccount registerWithUsername(String appId, String openid, String unionid, String username);

    /**
     * 绑定结果。
     *
     * @param user 用户
     * @param role 用户角色
     */
    record BoundAccount(SysUser user, SysRole role) {
    }
}
