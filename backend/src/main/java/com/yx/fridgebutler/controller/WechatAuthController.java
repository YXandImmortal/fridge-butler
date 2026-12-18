package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.dto.auth.WechatBindPhoneRequest;
import com.yx.fridgebutler.dto.auth.WechatLoginRequest;
import com.yx.fridgebutler.enums.ResultCode;
import com.yx.fridgebutler.service.WechatAuthService;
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
 * <p>提供 wx.login 登录与手机号绑定两个公开接口，位于 /auth/** 匿名放行范围内。</p>
 */
@Slf4j
@RestController
@RequestMapping("/auth/wechat")
@Tag(name = "wechat-auth", description = "微信小程序登录与手机号绑定")
public class WechatAuthController {

    /** 微信小程序认证服务 */
    @Autowired
    private WechatAuthService wechatAuthService;

    /**
     * 微信小程序登录。
     *
     * @param request     微信登录请求（wx.login code）
     * @param httpRequest HTTP 请求
     * @return 已绑定账号返回登录信息，未绑定返回绑定票据
     */
    @PostMapping("/login")
    @Operation(operationId = "wechatLogin", summary = "微信小程序登录")
    public Result<WechatLoginVO> login(@Valid @RequestBody WechatLoginRequest request,
                                       HttpServletRequest httpRequest) {
        WechatLoginVO response = wechatAuthService.login(request, httpRequest);
        return Result.success(ResultCode.LOGIN_SUCCESS, response);
    }

    /**
     * 微信手机号绑定并登录。
     *
     * @param request     绑定票据与手机号凭证
     * @param httpRequest HTTP 请求
     * @return 与网页登录一致的登录响应
     */
    @PostMapping("/bind-phone")
    @Operation(operationId = "wechatBindPhone", summary = "微信手机号绑定并登录")
    public Result<LoginVO> bindPhone(@Valid @RequestBody WechatBindPhoneRequest request,
                                     HttpServletRequest httpRequest) {
        LoginVO response = wechatAuthService.bindPhone(request, httpRequest);
        return Result.success(ResultCode.LOGIN_SUCCESS, response);
    }
}
