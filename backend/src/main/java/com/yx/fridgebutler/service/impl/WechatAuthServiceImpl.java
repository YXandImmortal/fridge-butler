package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.WechatMiniProgramProperties;
import com.yx.fridgebutler.dto.auth.WechatBindEmailCaptchaRequest;
import com.yx.fridgebutler.dto.auth.WechatBindEmailRequest;
import com.yx.fridgebutler.dto.auth.WechatLoginRequest;
import com.yx.fridgebutler.dto.auth.WechatRegisterRequest;
import com.yx.fridgebutler.dto.wechat.WechatSession;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.EmailTemplate;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AuthLoginService;
import com.yx.fridgebutler.service.EmailService;
import com.yx.fridgebutler.service.WechatAccountBindingService;
import com.yx.fridgebutler.service.WechatAuthService;
import com.yx.fridgebutler.service.WechatMiniProgramClient;
import com.yx.fridgebutler.util.ClientIpResolver;
import com.yx.fridgebutler.util.EmailCaptchaManager;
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

    /** 微信绑定邮箱验证码业务类型 */
    private static final String TYPE_WECHAT_BIND_CAPTCHA = "WECHAT_BIND";
    /** 普通用户角色编码 */
    private static final String NORMAL_USER_ROLE_CODE = "USER";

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

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    @Autowired
    private EmailCaptchaManager emailCaptchaManager;

    @Autowired
    private EmailService emailService;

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
            log.info("微信一键登录成功，用户ID：{}", account.user().getId());
            return WechatLoginVO.builder()
                    .needBindAccount(false)
                    .login(loginVO)
                    .build();
        }

        WechatBindTicketManager.BindTicket bindTicket =
                bindTicketManager.create(appId, session.openid(), session.unionid());
        log.info("微信用户未绑定账号，生成绑定票据");
        return WechatLoginVO.builder()
                .needBindAccount(true)
                .bindTicket(bindTicket.ticket())
                .bindTicketExpireTime(bindTicket.expireAtMillis())
                .build();
    }

    /**
     * {@inheritDoc}
     * <p>对未注册或不可绑定的邮箱保持统一成功响应，真实原因只写日志，避免账号枚举。</p>
     */
    @Override
    public void sendBindEmailCaptcha(WechatBindEmailCaptchaRequest request, HttpServletRequest httpRequest) {
        checkRateLimit(httpRequest, "微信邮箱绑定验证码");
        ensureWechatAvailable();
        requireValidBindTicket(request.getBindTicket());
        String email = normalizeEmail(request.getEmail());

        if (!emailService.isEmailEnabled()) {
            log.error("邮件服务未启用，无法发送微信绑定验证码，邮箱：{}", maskEmail(email));
            throw BusinessException.emailSendFailed();
        }

        String captcha;
        try {
            captcha = emailCaptchaManager.generateCaptcha(TYPE_WECHAT_BIND_CAPTCHA, email);
        } catch (IllegalStateException e) {
            log.warn("微信邮箱绑定验证码发送过于频繁，邮箱：{}", maskEmail(email));
            throw BusinessException.emailSendTooFrequent();
        }

        if (!isBindableEmailAccount(email)) {
            log.warn("微信邮箱绑定验证码请求未命中可绑定账号（不发送、不对外区分），邮箱：{}", maskEmail(email));
            return;
        }

        emailService.sendTemplateMail(email, EmailTemplate.WECHAT_BIND_CAPTCHA, captcha);
        log.info("微信邮箱绑定验证码已生成并提交异步发送，邮箱：{}", maskEmail(email));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public LoginVO bindEmail(WechatBindEmailRequest request, HttpServletRequest httpRequest) {
        checkRateLimit(httpRequest, "微信邮箱绑定");
        ensureWechatAvailable();
        String appId = properties.getAppId();
        WechatBindTicketManager.BindTicket bindTicket = requireValidBindTicket(request.getBindTicket());
        String email = normalizeEmail(request.getEmail());

        if (!emailCaptchaManager.verifyCaptcha(TYPE_WECHAT_BIND_CAPTCHA, email, request.getCaptcha())) {
            bindTicketManager.recordAttempt(bindTicket.ticket());
            log.warn("微信邮箱绑定失败，验证码错误或已过期，邮箱：{}", maskEmail(email));
            throw BusinessException.emailCaptchaError();
        }

        WechatAccountBindingService.BoundAccount boundAccount = wechatAccountBindingService.bindByEmail(
                appId, bindTicket.openid(), bindTicket.unionid(), email);
        consumeBindTicket(bindTicket.ticket());

        LoginVO loginVO = authLoginService.completeLogin(
                boundAccount.user(), boundAccount.role(), true, true);
        log.info("微信邮箱绑定并登录成功，用户ID：{}", boundAccount.user().getId());
        return loginVO;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public LoginVO register(WechatRegisterRequest request, HttpServletRequest httpRequest) {
        checkRateLimit(httpRequest, "微信新建账号");
        ensureWechatAvailable();
        String appId = properties.getAppId();
        WechatBindTicketManager.BindTicket bindTicket = requireValidBindTicket(request.getBindTicket());
        String username = request.getUsername().trim();

        WechatAccountBindingService.BoundAccount boundAccount = wechatAccountBindingService.registerWithUsername(
                appId, bindTicket.openid(), bindTicket.unionid(), username);
        consumeBindTicket(bindTicket.ticket());

        LoginVO loginVO = authLoginService.completeLogin(
                boundAccount.user(), boundAccount.role(), true, true);
        log.info("微信新账号注册并登录成功，用户ID：{}", boundAccount.user().getId());
        return loginVO;
    }

    private WechatBindTicketManager.BindTicket requireValidBindTicket(String ticket) {
        WechatBindTicketManager.BindTicket bindTicket = bindTicketManager.findValid(ticket);
        if (bindTicket == null || !properties.getAppId().equals(bindTicket.appId())) {
            log.warn("微信绑定票据无效或已过期");
            throw BusinessException.wechatBindTicketInvalid();
        }
        return bindTicket;
    }

    private void consumeBindTicket(String ticket) {
        if (!bindTicketManager.consume(ticket)) {
            log.warn("微信绑定票据已被使用或已过期");
            throw BusinessException.wechatBindTicketInvalid();
        }
    }

    private boolean isBindableEmailAccount(String email) {
        Optional<SysUser> userOpt = userRepository.findByEmail(email);
        if (userOpt.isEmpty() || Boolean.TRUE.equals(userOpt.get().getIsDeleted())) {
            return false;
        }
        SysUser user = userOpt.get();
        if (user.getRoleId() == null) {
            return false;
        }
        return roleRepository.findById(user.getRoleId())
                .map(role -> NORMAL_USER_ROLE_CODE.equals(role.getRoleCode()))
                .orElse(false);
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

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    private static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "****";
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return "****";
        }
        String local = email.substring(0, at);
        String maskedLocal = local.length() <= 2 ? local.charAt(0) + "***" : local.substring(0, 2) + "***";
        return maskedLocal + email.substring(at);
    }
}
