package com.yx.fridgebutler.service;

import com.yx.fridgebutler.dto.auth.WechatBindPhoneRequest;
import com.yx.fridgebutler.dto.auth.WechatLoginRequest;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.auth.WechatLoginVO;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 微信小程序认证服务。
 * <p>提供 wx.login 登录、手机号绑定合并/自动注册两步流程。</p>
 */
public interface WechatAuthService {

    /**
     * 使用 wx.login code 完成登录；未绑定 openid 时返回短期绑定票据。
     *
     * @param request     微信登录请求
     * @param httpRequest HTTP 请求，用于按 IP 限流
     * @return 登录结果或绑定手机号流程所需票据
     */
    WechatLoginVO login(WechatLoginRequest request, HttpServletRequest httpRequest);

    /**
     * 使用绑定票据与微信手机号凭证完成绑定/自动注册并登录。
     *
     * @param request     手机号绑定请求
     * @param httpRequest HTTP 请求，用于按 IP 限流
     * @return 登录响应
     */
    LoginVO bindPhone(WechatBindPhoneRequest request, HttpServletRequest httpRequest);
}
