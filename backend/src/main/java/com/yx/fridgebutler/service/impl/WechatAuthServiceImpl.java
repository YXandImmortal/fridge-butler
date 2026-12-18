package com.yx.fridgebutler.service.impl;

import cn.hutool.core.util.PhoneUtil;
import com.yx.fridgebutler.config.WechatMiniProgramProperties;
import com.yx.fridgebutler.dto.auth.WechatBindPhoneRequest;
import com.yx.fridgebutler.dto.auth.WechatLoginRequest;
import com.yx.fridgebutler.dto.wechat.WechatSession;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.service.AuthLoginService;
import com.yx.fridgebutler.service.WechatAccountBindingService;
import com.yx.fridgebutler.service.WechatAuthService;
import com.yx.fridgebutler.service.WechatMiniProgramClient;
import com.yx.fridgebutler.util.ClientIpResolver;
import com.yx.fridgebutler.util.WechatBindTicketManager;
import com.yx.fridgebutler.util.WechatRateLimiter;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.auth.WechatLoginVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * 微信小程序认证服务实现。
 * <p>外部微信 HTTP 调用在数据库事务外完成，账号绑定/创建在独立事务服务中执行。</p>
 */
@Slf4j
@Service
public class WechatAuthServiceImpl implements WechatAuthService {

    @Autowired
    private WechatMiniProgramProperties properties;

    @Autowired
    private WechatMiniProgramClient wechatMiniProgramClient;

    @Autowired
    private WechatAccountBindingService wechatAccountBindingService;

    @Autowired
    private WechatBindTicketManager bindTicketManager;

    @Autowired
    private WechatRateLimiter wechatRateLimiter;

    @Autowired
    private AuthLoginService authLoginService;

    /**
     * {@inheritDoc}
     */
    @Override
    public WechatLoginVO login(WechatLoginRequest request, HttpServletRequest httpRequest) {
        checkRateLimit(httpRequest, "微信登录");
        ensureWechatAvailable();
        String appId = properties.getAppId();

        WechatSession session = wechatMiniProgramClient.code2Session(request.getCode());
        Optional<WechatAccountBindingService.BoundAccount> boundAccount =
                wechatAccountBindingService.findBoundAccount(appId, session.openid());
        if (boundAccount.isPresent()) {
            WechatAccountBindingService.BoundAccount account = boundAccount.get();
            LoginVO loginVO = authLoginService.completeLogin(
                    account.user(), account.role(), true, true);
            log.info("微信登录成功，用户ID：{}", account.user().getId());
            return WechatLoginVO.builder()
                    .needBindPhone(false)
                    .login(loginVO)
                    .build();
        }

        WechatBindTicketManager.BindTicket bindTicket =
                bindTicketManager.create(appId, session.openid(), session.unionid());
        log.info("微信用户未绑定手机号，生成绑定票据");
        return WechatLoginVO.builder()
                .needBindPhone(true)
                .bindTicket(bindTicket.ticket())
                .bindTicketExpireTime(bindTicket.expireAtMillis())
                .build();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public LoginVO bindPhone(WechatBindPhoneRequest request, HttpServletRequest httpRequest) {
        checkRateLimit(httpRequest, "微信手机号绑定");
        ensureWechatAvailable();
        String appId = properties.getAppId();

        WechatBindTicketManager.BindTicket bindTicket = bindTicketManager.findValid(request.getBindTicket());
        if (bindTicket == null || !appId.equals(bindTicket.appId())) {
            log.warn("微信手机号绑定失败，绑定票据无效或已过期");
            throw BusinessException.wechatBindTicketInvalid();
        }

        String phone;
        try {
            phone = wechatMiniProgramClient.getPhoneNumber(request.getPhoneCode());
        } catch (BusinessException e) {
            bindTicketManager.recordAttempt(request.getBindTicket());
            log.warn("微信手机号获取失败，已记录绑定票据尝试次数");
            throw e;
        }
        if (phone == null || !PhoneUtil.isMobile(phone)) {
            log.warn("微信返回手机号格式不受支持，暂仅支持中国大陆手机号");
            throw BusinessException.wechatPhoneUnsupported();
        }

        WechatAccountBindingService.BoundAccount boundAccount = wechatAccountBindingService.bindOrCreate(
                appId, bindTicket.openid(), bindTicket.unionid(), phone);
        bindTicketManager.consume(bindTicket.ticket());

        LoginVO loginVO = authLoginService.completeLogin(
                boundAccount.user(), boundAccount.role(), true, true);
        log.info("微信手机号绑定并登录成功，用户ID：{}", boundAccount.user().getId());
        return loginVO;
    }

    private void checkRateLimit(HttpServletRequest httpRequest, String scene) {
        String ip = ClientIpResolver.resolve(httpRequest);
        if (!wechatRateLimiter.tryAcquire(ip)) {
            log.warn("{}请求触发 IP 限流，客户端IP：{}", scene, ip);
            throw BusinessException.wechatRateLimited();
        }
    }

    private void ensureWechatAvailable() {
        if (!properties.isEnabled()) {
            log.warn("微信小程序登录未启用");
            throw BusinessException.wechatDisabled();
        }
        if (properties.getAppId() == null || properties.getAppId().isBlank()
                || properties.getAppSecret() == null || properties.getAppSecret().isBlank()) {
            log.warn("微信小程序登录配置不完整");
            throw BusinessException.wechatConfigError();
        }
    }
}
