package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.dto.auth.WechatBindEmailCaptchaRequest;
import com.yx.fridgebutler.dto.auth.WechatBindEmailRequest;
import com.yx.fridgebutler.dto.auth.WechatLoginRequest;
import com.yx.fridgebutler.dto.auth.WechatRegisterRequest;
import com.yx.fridgebutler.enums.ResultCode;
import com.yx.fridgebutler.service.WechatAuthService;
import com.yx.fridgebutler.util.ClientIpResolver;
import com.yx.fridgebutler.vo.Result;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.auth.WechatLoginVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 微信小程序认证控制器。
 * <p>提供 wx.login 一键登录、邮箱绑定已有账号与用户名新建账号接口，位于 /auth/** 匿名放行范围内。</p>
 */
@Slf4j
@RestController
@RequestMapping("/auth/wechat")
@Tag(name = "wechat-auth", description = "微信小程序一键登录与账号绑定")
public class WechatAuthController {

    /** 微信小程序认证服务 */
    @Autowired
    private WechatAuthService wechatAuthService;

    /**
     * 微信小程序一键登录。
     *
     * @param request     微信登录请求（wx.login code）
     * @param httpRequest HTTP 请求
     * @return 已绑定账号返回登录信息，未绑定返回绑定票据
     */
    @PostMapping("/login")
    @Operation(operationId = "wechatLogin", summary = "微信小程序一键登录")
    public Result<WechatLoginVO> login(@Valid @RequestBody WechatLoginRequest request,
                                       HttpServletRequest httpRequest) {
        log.info("微信小程序一键登录请求，客户端IP：{}", ClientIpResolver.resolve(httpRequest));
        WechatLoginVO response = wechatAuthService.login(request, httpRequest);
        if (Boolean.TRUE.equals(response.getNeedBindAccount())) {
            log.info("微信小程序一键登录成功，需继续绑定账号");
        } else {
            log.info("微信小程序一键登录成功，用户ID：{}",
                    response.getLogin() != null ? response.getLogin().getUserId() : null);
        }
        return Result.success(ResultCode.LOGIN_SUCCESS, response);
    }

    /**
     * 发送绑定邮箱验证码。
     *
     * @param request     绑定邮箱验证码请求
     * @param httpRequest HTTP 请求
     * @return 发送提示
     */
    @PostMapping("/bind-email/captcha")
    @Operation(operationId = "wechatBindEmailCaptcha", summary = "发送微信绑定邮箱验证码")
    public Result<Void> sendBindEmailCaptcha(@Valid @RequestBody WechatBindEmailCaptchaRequest request,
                                             HttpServletRequest httpRequest) {
        log.info("发送微信绑定邮箱验证码请求，邮箱：{}，客户端IP：{}",
                maskEmail(request.getEmail()), ClientIpResolver.resolve(httpRequest));
        wechatAuthService.sendBindEmailCaptcha(request, httpRequest);
        log.info("微信绑定邮箱验证码发送请求处理完成，邮箱：{}", maskEmail(request.getEmail()));
        return Result.success("验证码已发送，请查收邮件", null);
    }

    /**
     * 使用邮箱验证码绑定已有账号并登录。
     *
     * @param request     邮箱绑定请求
     * @param httpRequest HTTP 请求
     * @return 与网页登录一致的登录响应
     */
    @PostMapping("/bind-email")
    @Operation(operationId = "wechatBindEmail", summary = "微信绑定邮箱账号并登录")
    public Result<LoginVO> bindEmail(@Valid @RequestBody WechatBindEmailRequest request,
                                     HttpServletRequest httpRequest) {
        log.info("微信绑定邮箱登录请求，邮箱：{}，客户端IP：{}",
                maskEmail(request.getEmail()), ClientIpResolver.resolve(httpRequest));
        LoginVO response = wechatAuthService.bindEmail(request, httpRequest);
        log.info("微信绑定邮箱登录成功，用户ID：{}", response.getUserId());
        return Result.success(ResultCode.LOGIN_SUCCESS, response);
    }

    /**
     * 使用用户名创建新账号并登录。
     *
     * @param request     新建账号请求
     * @param httpRequest HTTP 请求
     * @return 与网页登录一致的登录响应
     */
    @PostMapping("/register")
    @Operation(operationId = "wechatRegister", summary = "微信新建账号并登录")
    public Result<LoginVO> register(@Valid @RequestBody WechatRegisterRequest request,
                                    HttpServletRequest httpRequest) {
        log.info("微信新建账号登录请求，用户名：{}，客户端IP：{}",
                request.getUsername(), ClientIpResolver.resolve(httpRequest));
        LoginVO response = wechatAuthService.register(request, httpRequest);
        log.info("微信新建账号登录成功，用户ID：{}，用户名：{}", response.getUserId(), response.getUsername());
        return Result.success(ResultCode.LOGIN_SUCCESS, response);
    }

    /**
     * 日志脱敏邮箱：仅保留前两位字符与域名。
     *
     * @param email 原始邮箱
     * @return 脱敏后的邮箱
     */
    private static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "****";
        }
        int atIndex = email.indexOf('@');
        if (atIndex <= 0) {
            return "****";
        }
        String localPart = email.substring(0, atIndex);
        String maskedLocal = localPart.length() <= 2
                ? localPart.charAt(0) + "***"
                : localPart.substring(0, 2) + "***";
        return maskedLocal + email.substring(atIndex);
    }
}
