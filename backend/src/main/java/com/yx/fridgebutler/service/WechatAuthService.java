package com.yx.fridgebutler.service;

import com.yx.fridgebutler.dto.auth.WechatBindEmailCaptchaRequest;
import com.yx.fridgebutler.dto.auth.WechatBindEmailRequest;
import com.yx.fridgebutler.dto.auth.WechatLoginRequest;
import com.yx.fridgebutler.dto.auth.WechatRegisterRequest;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.auth.WechatLoginVO;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 微信小程序认证服务。
 * <p>提供 wx.login 一键登录、邮箱绑定已有账号与用户名新建账号流程。</p>
 */
public interface WechatAuthService {

    /**
     * 使用 wx.login code 完成登录；未绑定 openid 时返回短期绑定票据。
     *
     * @param request     微信登录请求
     * @param httpRequest HTTP 请求，用于按 IP 限流
     * @return 登录结果或绑定账号流程所需票据
     */
    WechatLoginVO login(WechatLoginRequest request, HttpServletRequest httpRequest);

    /**
     * 向待绑定邮箱发送验证码。
     *
     * @param request     邮箱绑定验证码请求
     * @param httpRequest HTTP 请求，用于按 IP 限流
     */
    void sendBindEmailCaptcha(WechatBindEmailCaptchaRequest request, HttpServletRequest httpRequest);

    /**
     * 使用绑定票据与邮箱验证码绑定已有账号并登录。
     *
     * @param request     邮箱绑定请求
     * @param httpRequest HTTP 请求，用于按 IP 限流
     * @return 登录响应
     */
    LoginVO bindEmail(WechatBindEmailRequest request, HttpServletRequest httpRequest);

    /**
     * 使用绑定票据与用户名创建新账号并登录。
     *
     * @param request     新建账号请求
     * @param httpRequest HTTP 请求，用于按 IP 限流
     * @return 登录响应
     */
    LoginVO register(WechatRegisterRequest request, HttpServletRequest httpRequest);
}
