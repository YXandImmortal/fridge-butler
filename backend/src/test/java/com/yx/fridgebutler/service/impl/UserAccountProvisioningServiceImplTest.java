package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.SysConfig;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.EmailTemplate;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAccountProvisioningServiceImplTest {

    private static final Long USER_ID = 21L;
    private static final String KEY_REGISTER_OPEN = "sys.register_open";
    private static final String KEY_REQUIRE_ACTIVATION = "sys.require_activation_key";

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private SysRoleRepository roleRepository;

    @Mock
    private SysConfigRepository sysConfigRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private ExpService expService;

    @Mock
    private StreakService streakService;

    @Mock
    private AchievementSettingService achievementSettingService;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private UserAccountProvisioningServiceImpl provisioningService;

    @Test
    void shouldUseSafeDefaultsWhenConfigsAreMissing() {
        when(sysConfigRepository.findByConfigKey(KEY_REGISTER_OPEN)).thenReturn(Optional.empty());
        when(sysConfigRepository.findByConfigKey(KEY_REQUIRE_ACTIVATION)).thenReturn(Optional.empty());

        assertThat(provisioningService.isRegistrationOpen()).isTrue();
        assertThat(provisioningService.isActivationRequired()).isFalse();
    }

    @Test
    void shouldReadRegistrationClosedAndActivationEnabled() {
        when(sysConfigRepository.findByConfigKey(KEY_REGISTER_OPEN))
                .thenReturn(Optional.of(config("false")));
        when(sysConfigRepository.findByConfigKey(KEY_REQUIRE_ACTIVATION))
                .thenReturn(Optional.of(config("true")));

        assertThat(provisioningService.isRegistrationOpen()).isFalse();
        assertThat(provisioningService.isActivationRequired()).isTrue();
    }

    @Test
    void shouldRejectWebRegistrationWhenRegistrationClosed() {
        when(sysConfigRepository.findByConfigKey(KEY_REGISTER_OPEN))
                .thenReturn(Optional.of(config("false")));

        assertThatThrownBy(() -> provisioningService.createWebUser("new-user", "pw", null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.registerClosed().getMessage());

        verifyNoInteractions(roleRepository, passwordEncoder, userRepository, expService,
                streakService, achievementSettingService, notificationService);
    }

    @Test
    void shouldRejectWhenNormalRoleMissing() {
        when(sysConfigRepository.findByConfigKey(KEY_REGISTER_OPEN))
                .thenReturn(Optional.of(config("true")));
        when(roleRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> provisioningService.createWebUser("new-user", "pw", null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.registerUserRoleNotFound().getMessage());

        verifyNoInteractions(passwordEncoder, userRepository);
    }

    @Test
    void shouldCreateWebUserAndInitializeGrowthAndNotifications() {
        SysRole role = role();
        when(sysConfigRepository.findByConfigKey(KEY_REGISTER_OPEN))
                .thenReturn(Optional.of(config("true")));
        when(sysConfigRepository.findByConfigKey(KEY_REQUIRE_ACTIVATION))
                .thenReturn(Optional.of(config("true")));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role));
        when(passwordEncoder.encode("password")).thenReturn("encoded-password");
        when(userRepository.save(any(SysUser.class))).thenAnswer(invocation -> {
            SysUser saved = invocation.getArgument(0);
            saved.setId(USER_ID);
            return saved;
        });
        LevelInfoVO level = LevelInfoVO.builder().currentLevel(1).build();
        when(expService.getLevelInfo(USER_ID)).thenReturn(level);

        UserAccountProvisioningService.ProvisionedUser result =
                provisioningService.createWebUser("new-user", "password", "13800000000", "user@example.com");

        SysUser user = result.user();
        assertThat(user.getId()).isEqualTo(USER_ID);
        assertThat(user.getUsername()).isEqualTo("new-user");
        assertThat(user.getPassword()).isEqualTo("encoded-password");
        assertThat(user.getMobile()).isEqualTo("13800000000");
        assertThat(user.getEmail()).isEqualTo("user@example.com");
        assertThat(user.getAvatar()).isEqualTo("ice");
        assertThat(user.getIsDeleted()).isFalse();
        assertThat(user.getGuideCompleted()).isFalse();
        assertThat(user.getIsActivated()).isFalse();
        assertThat(user.getPasswordUpdatedAt()).isNotNull();
        assertThat(user.getCreateTime()).isNotNull();
        assertThat(user.getUpdateTime()).isNotNull();
        assertThat(user.getRoleId()).isEqualTo(2L);
        assertThat(result.role()).isSameAs(role);
        assertThat(result.initialLevel()).isSameAs(level);

        verify(expService).getOrCreateUserExp(USER_ID);
        verify(expService).getLevelInfo(USER_ID);
        verify(streakService).getOrCreateUserStreak(USER_ID);
        verify(achievementSettingService).getOrCreateSetting(USER_ID);
        verify(notificationService).initializeImportantNoticeForNewUser(USER_ID);
        verify(notificationService, never()).createBindEmailReminderIfAbsent(USER_ID);
        verify(notificationService).createSystemNotification(
                eq(USER_ID), eq("欢迎来到冰箱管家！"), anyString(), eq("VIEW_GUIDE"));
    }

    @Test
    void shouldCreateWechatUserWithGeneratedUsernamePlaceholderPasswordAndEmailReminder() {
        SysRole role = role();
        when(sysConfigRepository.findByConfigKey(KEY_REGISTER_OPEN))
                .thenReturn(Optional.of(config("true")));
        when(sysConfigRepository.findByConfigKey(KEY_REQUIRE_ACTIVATION))
                .thenReturn(Optional.of(config("false")));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role));
        when(userRepository.existsByUsername(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-placeholder");
        when(userRepository.save(any(SysUser.class))).thenAnswer(invocation -> {
            SysUser saved = invocation.getArgument(0);
            saved.setId(USER_ID);
            return saved;
        });
        when(expService.getLevelInfo(USER_ID)).thenReturn(LevelInfoVO.builder().currentLevel(1).build());

        UserAccountProvisioningService.ProvisionedUser result =
                provisioningService.createWechatUser("13900000001");

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userRepository).save(captor.capture());
        SysUser user = captor.getValue();
        assertThat(user.getUsername()).startsWith("wx_").hasSizeLessThanOrEqualTo(50);
        assertThat(user.getPassword()).isEqualTo("encoded-placeholder");
        assertThat(user.getMobile()).isEqualTo("13900000001");
        assertThat(user.getEmail()).isNull();
        assertThat(user.getAvatar()).isEqualTo("ice");
        assertThat(user.getIsDeleted()).isFalse();
        assertThat(user.getGuideCompleted()).isFalse();
        assertThat(user.getIsActivated()).isTrue();
        assertThat(user.getPasswordUpdatedAt()).isNotNull();
        assertThat(user.getRoleId()).isEqualTo(2L);
        assertThat(result.role()).isSameAs(role);
        assertThat(result.user()).isSameAs(user);
        verify(passwordEncoder).encode(anyString());
        verify(notificationService).createBindEmailReminderIfAbsent(USER_ID);
        verify(notificationService).initializeImportantNoticeForNewUser(USER_ID);
        verify(notificationService).createSystemNotification(
                eq(USER_ID), eq("欢迎来到冰箱管家！"), anyString(), eq("VIEW_GUIDE"));
    }

    @Test
    void shouldFailWechatUserCreationWhenUsernameGenerationKeepsColliding() {
        when(sysConfigRepository.findByConfigKey(KEY_REGISTER_OPEN))
                .thenReturn(Optional.of(config("true")));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role()));
        when(sysConfigRepository.findByConfigKey(KEY_REQUIRE_ACTIVATION))
                .thenReturn(Optional.of(config("false")));
        when(userRepository.existsByUsername(anyString())).thenReturn(true);

        assertThatThrownBy(() -> provisioningService.createWechatUser("13900000002"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.registerUserExist().getMessage());

        verifyNoInteractions(passwordEncoder);
        verify(userRepository, never()).save(any(SysUser.class));
    }

    private SysConfig config(String value) {
        return SysConfig.builder().configValue(value).build();
    }

    private SysRole role() {
        return SysRole.builder().id(2L).roleCode("USER").roleName("普通用户").build();
    }
}
