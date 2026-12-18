package com.yx.fridgebutler.service.impl;

import cn.hutool.core.util.PhoneUtil;
import com.yx.fridgebutler.dto.auth.EmailCaptchaRequest;
import com.yx.fridgebutler.dto.auth.LoginRequest;
import com.yx.fridgebutler.dto.auth.RegisterRequest;
import com.yx.fridgebutler.dto.auth.ResetPasswordRequest;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.EmailTemplate;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AuthLoginService;
import com.yx.fridgebutler.service.AuthService;
import com.yx.fridgebutler.service.EmailService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.service.UserAccountProvisioningService;
import com.yx.fridgebutler.util.CaptchaManager;
import com.yx.fridgebutler.util.ClientIpResolver;
import com.yx.fridgebutler.util.EmailCaptchaManager;
import com.yx.fridgebutler.util.IpRateLimiter;
import com.yx.fridgebutler.vo.auth.LoginVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;

/**
 * 认证服务实现类，处理用户登录、注册等认证相关业务逻辑。
 * <p>
 * 登录流程包括：验证码校验、用户存在性校验、密码匹配校验、账号状态校验、角色存在性校验，最终委托登录应答服务生成 JWT Token 返回。<br>
 * 注册流程包括：验证码校验、密码一致性校验、用户名唯一性校验、手机号格式与唯一性校验，最终委托账号初始化服务创建新用户。
 */
@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    /**
     * 密码重置业务类型。
     */
    private static final String TYPE_RESET = "RESET";
    /**
     * 注册业务类型。
     */
    private static final String TYPE_REGISTER = "REGISTER";

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CaptchaManager captchaManager;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private EmailService emailService;

    @Autowired
    private EmailCaptchaManager emailCaptchaManager;

    @Autowired
    private IpRateLimiter ipRateLimiter;

    @Autowired
    private UserAccountProvisioningService provisioningService;

    @Autowired
    private AuthLoginService authLoginService;

    /**
     * {@inheritDoc}
     * <p>
     * 登录流程：
     * <ol>
     *   <li>校验验证码是否正确</li>
     *   <li>根据账号（用户名或手机号）查询用户</li>
     *   <li>校验密码是否匹配</li>
     *   <li>校验账号是否被禁用</li>
     *   <li>查询用户角色信息</li>
     *   <li>委托登录应答服务完成激活检查、登录奖励结算并生成 JWT Token</li>
     * </ol>
     */
    @Override
    public LoginVO login(LoginRequest request, HttpServletRequest httpRequest) {
        log.info("用户登录请求，账号：{}", maskAccount(request.getAccount()));

        // 验证验证码
        if (request.getCaptchaId() == null || !captchaManager.verifyCaptcha(request.getCaptchaId(), request.getCaptcha())) {
            log.warn("登录失败，验证码错误：{}，验证码ID：{}", request.getCaptcha(), request.getCaptchaId());
            throw BusinessException.loginCaptchaError();
        }

        // 根据用户名或手机号查询用户
        SysUser user = userRepository.findByUsernameOrMobile(
                        request.getAccount() == null ? "" : request.getAccount().trim(),
                        request.getAccount() == null ? "" : request.getAccount().trim()
                )
                .orElseThrow(() -> {
                    log.warn("登录失败，用户不存在：账号：{}", maskAccount(request.getAccount()));
                    return BusinessException.loginAuthFailed();
                });

        // 校验密码
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            log.warn("登录失败，账号：{}密码错误", maskAccount(request.getAccount()));
            throw BusinessException.loginAuthFailed();
        }

        // 校验账号是否被禁用
        if (user.getIsDeleted() != null && user.getIsDeleted()) {
            log.warn("登录失败，账号：{}已被禁用", maskAccount(request.getAccount()));
            throw BusinessException.loginForbidden();
        }

        // 查询用户角色
        SysRole role = roleRepository.findById(user.getRoleId())
                .orElseThrow(() -> {
                    log.warn("登录失败，账号：{}的角色ID：{}不存在", maskAccount(request.getAccount()), user.getRoleId());
                    return BusinessException.loginRoleNotFound();
                });

        boolean rememberMe = request.getRememberMe() != null && request.getRememberMe();
        return authLoginService.completeLogin(user, role, rememberMe, false);
    }

    /**
     * {@inheritDoc}
     * <p>
     * 注册流程：
     * <ol>
     *   <li>校验验证码是否正确</li>
     *   <li>校验两次输入的密码是否一致</li>
     *   <li>校验用户名是否已存在</li>
     *   <li>校验手机号格式及是否已存在（如有填写）</li>
     *   <li>校验邮箱验证码与邮箱唯一性（如有填写；先校验验证码，避免账号枚举）</li>
     *   <li>委托账号初始化服务创建新用户并初始化成就/通知数据（内部统一校验注册开关与角色）</li>
     *   <li>委托登录应答服务生成 JWT Token 并返回登录凭证（默认记住我）</li>
     * </ol>
     */
    @Override
    public LoginVO registerUser(RegisterRequest request, HttpServletRequest httpRequest) {
        log.info("普通用户注册请求，用户名：{}", request.getUsername());

        // 校验验证码
        if (request.getCaptchaId() == null || !captchaManager.verifyCaptcha(request.getCaptchaId(), request.getCaptcha())) {
            log.warn("注册失败，验证码错误：{}，验证码ID：{}", request.getCaptcha(), request.getCaptchaId());
            throw BusinessException.loginCaptchaError();
        }

        // 校验两次密码是否一致
        if (!request.getPassword().equals(request.getConfirmPassword())) {
            log.warn("普通用户注册失败，用户名：{}两次密码不一致", request.getUsername());
            throw BusinessException.registerPasswordNotMatch();
        }

        // 校验用户名是否已存在
        if (userRepository.existsByUsername(request.getUsername())) {
            log.warn("普通用户注册失败，用户名：{}已存在", request.getUsername());
            throw BusinessException.registerUserExist();
        }

        String mobile = request.getMobile();
        // 将空白手机号统一转为 null，避免空字符串触发唯一键冲突
        if (mobile != null && mobile.isBlank()) {
            mobile = null;
        }

        // 校验手机号格式及唯一性
        if (mobile != null) {
            if (!PhoneUtil.isMobile(mobile)) {
                log.warn("普通用户注册失败，手机号：{}格式错误", maskMobile(mobile));
                throw BusinessException.registerPhoneFormatError();
            }
            if (userRepository.existsByMobile(mobile)) {
                log.warn("普通用户注册失败，手机号：{}已存在", maskMobile(mobile));
                throw BusinessException.registerPhoneExist();
            }
        }

        // 处理邮箱：去除空白并转小写
        String email = request.getEmail();
        if (email != null && email.isBlank()) {
            email = null;
        }
        if (email != null) {
            email = normalizeEmail(email);
        }

        // 校验邮箱验证码：如果填写了邮箱，必须提供正确的验证码
        // （必须早于邮箱唯一性校验：没有有效验证码就无法探测邮箱是否已被注册）
        String emailCaptcha = request.getEmailCaptcha();
        if (email != null) {
            if (emailCaptcha == null || emailCaptcha.isBlank()) {
                log.warn("普通用户注册失败，邮箱：{}已填写但未提供邮箱验证码", email);
                throw BusinessException.emailCaptchaError();
            }
            if (!emailCaptchaManager.verifyCaptcha(TYPE_REGISTER, email, emailCaptcha)) {
                log.warn("普通用户注册失败，邮箱验证码错误，邮箱：{}", email);
                throw BusinessException.emailCaptchaError();
            }
            // 校验邮箱唯一性（放在验证码通过之后）
            if (userRepository.existsByEmail(email)) {
                log.warn("普通用户注册失败，邮箱：{}已存在", email);
                throw BusinessException.emailAlreadyBound();
            }
        } else if (emailCaptcha != null && !emailCaptcha.isBlank()) {
            log.warn("普通用户注册失败，提供了邮箱验证码但未填写邮箱");
            throw BusinessException.emailCaptchaError();
        }

        // 共享账号初始化服务：校验注册开关与默认角色，保存用户并初始化成就/通知数据
        UserAccountProvisioningService.ProvisionedUser provisioned = provisioningService.createWebUser(
                request.getUsername(), request.getPassword(), mobile, email);
        log.info("普通用户注册成功，用户名：{}", request.getUsername());

        return authLoginService.buildRegisterResponse(
                provisioned.user(), provisioned.role(), provisioned.initialLevel());
    }

    /**
     * {@inheritDoc}
     * <p>
     * 发送通用邮箱验证码流程：
     * <ol>
     *   <li>RESET 走统一响应流程；未知业务类型直接拒绝</li>
     *   <li>按 IP 限流（与重置路径共用配额，对所有邮箱一致，防止批量探测与刷发信）</li>
     *   <li>生成 6 位数字验证码（含 60 秒发送频率限制，对所有邮箱一致）</li>
     *   <li>邮箱已注册时不发送、也不报错，对外与未注册完全一致（避免账号枚举）</li>
     *   <li>发送验证码邮件</li>
     * </ol>
     */
    @Override
    public void sendEmailCaptcha(EmailCaptchaRequest request, HttpServletRequest httpRequest) {
        String email = normalizeEmail(request.getEmail());
        String type = request.getType();
        log.info("发送邮箱验证码请求，类型：{}，邮箱：{}", type, email);

        // 密码重置走统一响应流程：不区分邮箱是否注册，避免账号枚举
        // （必须早于邮件服务状态判断，保证未绑定邮箱与正常邮箱的响应完全一致）
        if (TYPE_RESET.equals(type)) {
            sendResetCaptcha(email, httpRequest);
            return;
        }

        // 仅允许注册类型；未知类型直接拒绝，避免绕过前置校验发送验证码
        if (!TYPE_REGISTER.equals(type)) {
            log.warn("不支持的验证码业务类型：{}", type);
            throw BusinessException.emailCaptchaTypeUnsupported();
        }

        // 按 IP 限流：与重置路径共用配额，防止批量探测与刷发信
        if (!ipRateLimiter.tryAcquire(ClientIpResolver.resolve(httpRequest))) {
            log.warn("注册验证码请求被 IP 限流拦截，邮箱：{}", email);
            throw BusinessException.emailSendTooFrequent();
        }

        // 检查邮件服务是否启用
        if (!emailService.isEmailEnabled()) {
            log.error("邮件服务未启用，无法发送验证码到：{}", email);
            throw BusinessException.emailSendFailed();
        }

        // 统一占用发送名额：无论邮箱是否已注册都走 60 秒频次限制，避免用 429 差异探测账号
        String captcha;
        try {
            captcha = emailCaptchaManager.generateCaptcha(type, email);
        } catch (IllegalStateException e) {
            log.warn("邮箱验证码发送过于频繁，类型：{}，邮箱：{}", type, email);
            throw BusinessException.emailSendTooFrequent();
        }

        // 已注册邮箱：对外与未注册完全一致（不抛异常、不发信），避免账号枚举
        if (userRepository.existsByEmail(email)) {
            log.warn("注册验证码请求的邮箱已注册（不发送、不对外区分），邮箱：{}", email);
            return;
        }

        emailService.sendTemplateMailSync(email, EmailTemplate.REGISTER_CAPTCHA, captcha);
        log.info("邮箱验证码已生成并发送，类型：{}，邮箱：{}", type, email);
    }

    /**
     * 发送密码重置验证码（统一响应，不泄露账号是否存在）。
     * <p>邮箱未绑定、账号已禁用与正常账号对外返回完全相同的响应（HTTP 200 + 固定提示），
     * 真实原因只写内部日志；IP 限流、邮件服务状态与 60 秒频次限制对所有邮箱一致，
     * 避免通过差异响应或响应耗时探测账号状态。</p>
     *
     * @param email       已标准化的邮箱
     * @param httpRequest HTTP 请求，用于解析客户端 IP
     */
    private void sendResetCaptcha(String email, HttpServletRequest httpRequest) {
        // 按 IP 限流：对所有邮箱一致，防止批量探测与刷发信
        if (!ipRateLimiter.tryAcquire(ClientIpResolver.resolve(httpRequest))) {
            log.warn("重置验证码请求被 IP 限流拦截，邮箱：{}", email);
            throw BusinessException.emailSendTooFrequent();
        }

        // 邮件服务未启用：对所有邮箱返回同一错误，真实故障仍然可见
        if (!emailService.isEmailEnabled()) {
            log.error("邮件服务未启用，无法发送重置验证码，邮箱：{}", email);
            throw BusinessException.emailSendFailed();
        }

        // 统一占用发送名额：无论账号是否存在都走 60 秒频次限制，保证 429 对所有邮箱一致
        String captcha;
        try {
            captcha = emailCaptchaManager.generateCaptcha(TYPE_RESET, email);
        } catch (IllegalStateException e) {
            log.warn("重置验证码发送过于频繁，邮箱：{}", email);
            throw BusinessException.emailSendTooFrequent();
        }

        // 账号维度：未绑定 / 已禁用 → 只记日志，不发送、不抛异常（对外与成功完全一致）
        Optional<SysUser> user = userRepository.findByEmail(email);
        if (user.isEmpty() || Boolean.TRUE.equals(user.get().getIsDeleted())) {
            log.warn("重置验证码请求未命中可用账号（不发送、不对外区分），邮箱：{}", email);
            return;
        }

        // 异步发送：发送失败只写日志，不产生差异响应，也压掉耗时差异
        emailService.sendTemplateMail(email, EmailTemplate.PASSWORD_RESET, captcha);
        log.info("重置验证码已生成并提交异步发送，邮箱：{}", email);
    }

    /**
     * {@inheritDoc}
     * <p>
     * 重置密码流程：
     * <ol>
     *   <li>校验两次新密码是否一致（与账号无关，先行校验）</li>
     *   <li>校验邮箱验证码，并确认账号存在且未被禁用；三者任一不满足均返回同一「验证码错误或已过期」，不泄露账号状态</li>
     *   <li>校验新密码不能与旧密码相同</li>
     *   <li>更新密码及密码更新时间，并发送安全提醒通知</li>
     * </ol>
     */
    @Override
    public void resetPassword(ResetPasswordRequest request, HttpServletRequest httpRequest) {
        String email = normalizeEmail(request.getEmail());
        log.info("重置密码请求，邮箱：{}", email);

        // 与账号无关的输入校验先行
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            log.warn("重置密码失败，两次新密码不一致，邮箱：{}", email);
            throw BusinessException.changePasswordNotMatch();
        }

        // 统一闸门：验证码错误 / 账号不存在 / 账号已禁用 → 同一固定错误，不泄露账号状态
        boolean captchaValid = emailCaptchaManager.verifyCaptcha(TYPE_RESET, email, request.getCaptcha());
        Optional<SysUser> userOpt = userRepository.findByEmail(email);
        if (!captchaValid || userOpt.isEmpty() || Boolean.TRUE.equals(userOpt.get().getIsDeleted())) {
            log.warn("重置密码失败（验证码无效或账号不可用，不对外区分），邮箱：{}", email);
            throw BusinessException.emailCaptchaError();
        }
        SysUser user = userOpt.get();

        // 校验新密码不能与旧密码相同
        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            log.warn("重置密码失败，新密码与旧密码相同，邮箱：{}", email);
            throw BusinessException.resetPasswordSameAsOld();
        }

        // 更新密码
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setPasswordUpdatedAt(Instant.now());
        user.setUpdateTime(Instant.now());
        userRepository.save(user);

        // 发送密码重置成功通知
        notificationService.createSystemNotification(
                user.getId(),
                "安全提醒：密码已重置",
                "您的账号密码已通过邮箱验证重置。如非本人操作，请立即联系管理员。",
                "NONE"
        );

        log.info("重置密码成功，邮箱：{}，用户：{}", email, user.getUsername());
    }

    /**
     * 日志脱敏账号：手机号脱敏，用户名原样保留。
     *
     * @param account 登录账号
     * @return 脱敏后的账号
     */
    private String maskAccount(String account) {
        if (account == null) {
            return null;
        }
        String trimmed = account.trim();
        return PhoneUtil.isMobile(trimmed) ? maskMobile(trimmed) : account;
    }

    /**
     * 手机号脱敏。
     *
     * @param mobile 手机号
     * @return 脱敏后的手机号
     */
    private String maskMobile(String mobile) {
        if (mobile == null || mobile.length() < 7) {
            return "****";
        }
        return mobile.substring(0, 3) + "****" + mobile.substring(mobile.length() - 4);
    }

    /**
     * 标准化邮箱地址
     *
     * @param email 原始邮箱
     * @return 去除首尾空格并转小写后的邮箱
     */
    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }
}
