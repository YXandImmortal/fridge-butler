package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AchievementSettlementService;
import com.yx.fridgebutler.service.AuthLoginService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.service.UserAccountProvisioningService;
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;

/**
 * 登录应答与登录后处理服务实现。
 */
@Slf4j
@Service
public class AuthLoginServiceImpl implements AuthLoginService {

    /** 上海时区，用于时间格式化 */
    private static final ZoneId ZONE_ID_SHANGHAI = ZoneId.of("Asia/Shanghai");
    /** 日期时间格式化器 */
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** 普通用户角色ID */
    private static final Long NORMAL_USER_ROLE_ID = 2L;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private AchievementSettlementService achievementSettlementService;

    @Autowired
    private UserAccountProvisioningService provisioningService;

    /**
     * {@inheritDoc}
     */
    @Override
    public LoginVO completeLogin(SysUser user, SysRole role, boolean rememberMe, boolean wechatChannel) {
        // 更新最后登录时间
        user.setLastLoginTime(Instant.now());
        userRepository.save(user);

        // 检查是否需要密钥激活（仅针对普通用户）
        boolean needActivation = false;
        boolean isActivated = Boolean.TRUE.equals(user.getIsActivated());
        if (NORMAL_USER_ROLE_ID.equals(user.getRoleId()) && provisioningService.isActivationRequired()) {
            needActivation = !isActivated;
        }

        // 生成 JWT Token
        String token = jwtUtil.generateToken(
                user.getUsername(),
                user.getId(),
                role.getRoleCode(),
                rememberMe,
                !needActivation
        );
        log.info("用户登录成功，用户ID：{}，用户名：{}，渠道：{}，记住我：{}，需要激活：{}",
                user.getId(), user.getUsername(), wechatChannel ? "微信小程序" : "网页", rememberMe, needActivation);

        // 统一结算：登录 EXP + 登录徽章（周年用户、夜猫子、早起鸟）
        AchievementSettlementResult settlement = achievementSettlementService.settle(
                user.getId(),
                ExpActionType.LOGIN,
                BadgeTriggerType.LOGIN,
                user);
        LevelInfoVO levelInfo = settlement.getLevel();

        // 如果用户未绑定邮箱，发送绑定邮箱提醒（当天仅一次）
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            notificationService.createBindEmailReminderIfAbsent(user.getId());
        }

        // 计算 Token 过期时间
        Long expireTime = System.currentTimeMillis()
                + (rememberMe ? jwtUtil.getRememberMeExpiration() : jwtUtil.getExpiration());

        // 微信渠道不返回网页端强制改密提示；网页端保持 password_updated_at 为空时要求改密
        boolean requirePasswordChange = !wechatChannel && user.getPasswordUpdatedAt() == null;

        return LoginVO.builder()
                .token(token)
                .username(user.getUsername())
                .mobile(user.getMobile())
                .email(user.getEmail())
                .roleName(role.getRoleName())
                .createTime(formatCreateTime(user))
                .roleId(user.getRoleId())
                .roleCode(role.getRoleCode())
                .userId(user.getId())
                .rememberMe(rememberMe)
                .avatar(user.getAvatar())
                .expireTime(expireTime)
                .guideCompleted(user.getGuideCompleted())
                .requirePasswordChange(requirePasswordChange)
                .needActivation(needActivation)
                .isActivated(user.getIsActivated())
                .level(levelInfo)
                .expGained(settlement.getExpGained())
                .dailyExpToday(settlement.getDailyExpToday())
                .dailyExpLimit(settlement.getDailyExpLimit())
                .badgesUnlocked(settlement.getBadgesUnlocked())
                .leveledUp(settlement.isLeveledUp())
                .build();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public LoginVO buildRegisterResponse(SysUser user, SysRole role, LevelInfoVO initialLevel) {
        boolean needActivation = provisioningService.isActivationRequired();
        boolean rememberMe = true;
        String token = jwtUtil.generateToken(
                user.getUsername(),
                user.getId(),
                role.getRoleCode(),
                rememberMe,
                !needActivation
        );
        log.info("用户注册后自动登录，用户ID：{}，用户名：{}，需要激活：{}",
                user.getId(), user.getUsername(), needActivation);

        Long expireTime = System.currentTimeMillis() + jwtUtil.getRememberMeExpiration();
        return LoginVO.builder()
                .token(token)
                .username(user.getUsername())
                .mobile(user.getMobile())
                .email(user.getEmail())
                .roleName(role.getRoleName())
                .createTime(formatCreateTime(user))
                .roleId(user.getRoleId())
                .roleCode(role.getRoleCode())
                .userId(user.getId())
                .rememberMe(rememberMe)
                .avatar(user.getAvatar())
                .expireTime(expireTime)
                .guideCompleted(user.getGuideCompleted())
                .needActivation(needActivation)
                .isActivated(user.getIsActivated())
                .level(initialLevel)
                .expGained(0)
                .dailyExpToday(0)
                .dailyExpLimit(150)
                .badgesUnlocked(new ArrayList<>())
                .leveledUp(false)
                .build();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public LoginVO buildActivationResponse(SysUser user, SysRole role) {
        String roleCode = role != null ? role.getRoleCode() : "USER";
        String roleName = role != null ? role.getRoleName() : "USER";
        boolean rememberMe = true;
        String token = jwtUtil.generateToken(
                user.getUsername(),
                user.getId(),
                roleCode,
                rememberMe,
                true
        );
        Long expireTime = System.currentTimeMillis() + jwtUtil.getRememberMeExpiration();
        boolean requirePasswordChange = user.getPasswordUpdatedAt() == null;

        return LoginVO.builder()
                .token(token)
                .username(user.getUsername())
                .mobile(user.getMobile())
                .roleName(roleName)
                .roleCode(roleCode)
                .createTime(formatCreateTime(user))
                .roleId(user.getRoleId())
                .userId(user.getId())
                .rememberMe(rememberMe)
                .avatar(user.getAvatar())
                .expireTime(expireTime)
                .guideCompleted(user.getGuideCompleted())
                .requirePasswordChange(requirePasswordChange)
                .needActivation(false)
                .isActivated(true)
                .build();
    }

    private String formatCreateTime(SysUser user) {
        return user.getCreateTime() != null
                ? user.getCreateTime().atZone(ZONE_ID_SHANGHAI).format(DATE_TIME_FORMATTER)
                : null;
    }
}
