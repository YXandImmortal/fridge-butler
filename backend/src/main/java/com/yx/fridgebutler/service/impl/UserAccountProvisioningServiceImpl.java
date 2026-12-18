package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysConfigRepository;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AchievementSettingService;
import com.yx.fridgebutler.service.ExpService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.service.StreakService;
import com.yx.fridgebutler.service.UserAccountProvisioningService;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * 普通用户账号初始化服务实现。
 */
@Slf4j
@Service
public class UserAccountProvisioningServiceImpl implements UserAccountProvisioningService {

    /** 普通用户角色ID */
    private static final Long NORMAL_USER_ROLE_ID = 2L;
    /** 默认预设头像ID */
    private static final String DEFAULT_AVATAR_ID = "ice";
    /** 注册开关配置键 */
    private static final String KEY_REGISTER_OPEN = "sys.register_open";
    /** 激活开关配置键 */
    private static final String KEY_REQUIRE_ACTIVATION = "sys.require_activation_key";
    /** 微信自动注册用户名前缀 */
    private static final String WECHAT_USERNAME_PREFIX = "wx_";
    /** 微信用户名生成最大重试次数 */
    private static final int MAX_USERNAME_GENERATE_ATTEMPTS = 5;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    @Autowired
    private SysConfigRepository sysConfigRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ExpService expService;

    @Autowired
    private StreakService streakService;

    @Autowired
    private AchievementSettingService achievementSettingService;

    @Autowired
    private NotificationService notificationService;

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isRegistrationOpen() {
        return sysConfigRepository.findByConfigKey(KEY_REGISTER_OPEN)
                .map(config -> Boolean.parseBoolean(config.getConfigValue()))
                .orElse(true);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isActivationRequired() {
        return sysConfigRepository.findByConfigKey(KEY_REQUIRE_ACTIVATION)
                .map(config -> Boolean.parseBoolean(config.getConfigValue()))
                .orElse(false);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ProvisionedUser createWebUser(String username, String rawPassword, String mobile, String email) {
        ensureRegistrationOpen();
        SysRole role = findNormalUserRole();
        boolean needActivation = isActivationRequired();
        Instant now = Instant.now();

        SysUser user = SysUser.builder()
                .username(username)
                .password(passwordEncoder.encode(rawPassword))
                .mobile(mobile)
                .email(email)
                .avatar(DEFAULT_AVATAR_ID)
                .isDeleted(false)
                .guideCompleted(false)
                .isActivated(!needActivation)
                .createTime(now)
                .updateTime(now)
                .passwordUpdatedAt(now)
                .build();
        user.setRoleId(role.getId());

        return saveAndInitialize(user, role, "网页注册");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ProvisionedUser createWechatUser(String mobile) {
        ensureRegistrationOpen();
        SysRole role = findNormalUserRole();
        boolean needActivation = isActivationRequired();
        Instant now = Instant.now();
        String username = generateUniqueWechatUsername();
        String placeholderPassword = passwordEncoder.encode(UUID.randomUUID().toString());

        SysUser user = SysUser.builder()
                .username(username)
                .password(placeholderPassword)
                .mobile(mobile)
                .email(null)
                .avatar(DEFAULT_AVATAR_ID)
                .isDeleted(false)
                .guideCompleted(false)
                .isActivated(!needActivation)
                .createTime(now)
                .updateTime(now)
                .passwordUpdatedAt(now)
                .build();
        user.setRoleId(role.getId());

        return saveAndInitialize(user, role, "微信自动注册");
    }

    private void ensureRegistrationOpen() {
        if (!isRegistrationOpen()) {
            log.warn("注册未开放，拒绝创建新用户");
            throw BusinessException.registerClosed();
        }
    }

    private SysRole findNormalUserRole() {
        return roleRepository.findById(NORMAL_USER_ROLE_ID)
                .orElseThrow(() -> {
                    log.warn("创建新用户失败，普通用户角色不存在，角色ID：{}", NORMAL_USER_ROLE_ID);
                    return BusinessException.registerUserRoleNotFound();
                });
    }

    private String generateUniqueWechatUsername() {
        for (int attempt = 0; attempt < MAX_USERNAME_GENERATE_ATTEMPTS; attempt++) {
            String candidate = WECHAT_USERNAME_PREFIX
                    + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            if (!userRepository.existsByUsername(candidate)) {
                return candidate;
            }
        }
        log.warn("微信自动注册用户名生成冲突，已达到最大重试次数");
        throw BusinessException.registerUserExist();
    }

    private ProvisionedUser saveAndInitialize(SysUser user, SysRole role, String channel) {
        userRepository.save(user);
        log.info("{}成功，用户ID：{}，用户名：{}，已激活：{}",
                channel, user.getId(), user.getUsername(), user.getIsActivated());

        // 为新用户初始化成就系统数据
        expService.getOrCreateUserExp(user.getId());
        LevelInfoVO initialLevel = expService.getLevelInfo(user.getId());
        streakService.getOrCreateUserStreak(user.getId());
        achievementSettingService.getOrCreateSetting(user.getId());

        // 为新用户初始化最新重要通知
        notificationService.initializeImportantNoticeForNewUser(user.getId());

        // 未填写邮箱时立即创建绑定邮箱提醒
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            notificationService.createBindEmailReminderIfAbsent(user.getId());
        }

        // 发送新用户欢迎通知
        notificationService.createSystemNotification(
                user.getId(),
                "欢迎来到冰箱管家！",
                "感谢您注册使用冰箱管家，建议先完成新手指引，体验智能冰箱管理功能。",
                "VIEW_GUIDE"
        );

        return new ProvisionedUser(user, role, initialLevel);
    }
}
