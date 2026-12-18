package com.yx.fridgebutler.service;

import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;

/**
 * 登录应答与登录后处理服务。
 * <p>统一负责最后登录时间、JWT、登录奖励结算及 LoginVO 组装，供网页登录、网页注册、激活密钥和微信登录复用。</p>
 */
public interface AuthLoginService {

    /**
     * 完成一次登录流程并构建登录响应。
     *
     * @param user         已通过状态校验的用户
     * @param role         用户角色
     * @param rememberMe   是否记住我
     * @param wechatChannel 是否微信小程序渠道（微信渠道不返回强制改密）
     * @return 登录响应
     */
    LoginVO completeLogin(SysUser user, SysRole role, boolean rememberMe, boolean wechatChannel);

    /**
     * 构建网页注册成功后的登录响应（不结算登录奖励）。
     *
     * @param user         已创建并初始化的用户
     * @param role         普通用户角色
     * @param initialLevel 初始化后的等级信息
     * @return 注册登录响应
     */
    LoginVO buildRegisterResponse(SysUser user, SysRole role, LevelInfoVO initialLevel);

    /**
     * 构建激活密钥验证成功后的登录响应。
     *
     * @param user 已激活用户
     * @param role 用户角色，可为 null（回退为 USER）
     * @return 新的登录响应
     */
    LoginVO buildActivationResponse(SysUser user, SysRole role);
}
