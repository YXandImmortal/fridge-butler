package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.user.BindEmailRequest;
import com.yx.fridgebutler.dto.user.UserEmailCaptchaRequest;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.EmailTemplate;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.repository.SysUserWechatRepository;
import com.yx.fridgebutler.service.AccountMergeService;
import com.yx.fridgebutler.service.AchievementSettlementService;
import com.yx.fridgebutler.service.AuthLoginService;
import com.yx.fridgebutler.service.EmailService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.util.CaptchaManager;
import com.yx.fridgebutler.util.EmailCaptchaManager;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.user.BindEmailResultVO;
import com.yx.fridgebutler.vo.user.UserEmailCaptchaResultVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    private static final Long USER_ID = 7L;

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private SysRoleRepository roleRepository;

    @Mock
    private CaptchaManager captchaManager;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EmailCaptchaManager emailCaptchaManager;

    @Mock
    private EmailService emailService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private AchievementSettlementService achievementSettlementService;

    @Mock
    private SysUserWechatRepository wechatRepository;

    @Mock
    private AccountMergeService accountMergeService;

    @Mock
    private AuthLoginService authLoginService;

    @InjectMocks
    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldBindNormalizedEmailAndClearReminder() {
        SysUser currentUser = SysUser.builder().id(USER_ID).username("alice").email(null).build();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(currentUser));
        when(emailCaptchaManager.verifyCaptcha("BIND", "new@example.com", "123456"))
                .thenReturn(true);
        when(userRepository.findByEmail("new@example.com")).thenReturn(Optional.empty());
        when(achievementSettlementService.settle(
                USER_ID, ExpActionType.BIND_EMAIL, BadgeTriggerType.BIND_EMAIL, null))
                .thenReturn(AchievementSettlementResult.builder()
                        .expGained(50).dailyExpToday(50).dailyExpLimit(150)
                        .currentLevel(2).badgesUnlocked(List.of()).build());

        BindEmailResultVO result = userService.bindEmail(
                new BindEmailRequest(" New@Example.com ", "123456", null));

        assertThat(currentUser.getEmail()).isEqualTo("new@example.com");
        assertThat(currentUser.getUpdateTime()).isNotNull();
        verify(userRepository).save(currentUser);
        verify(notificationService).clearBindEmailReminder(USER_ID);
        verify(notificationService).createSystemNotification(
                eq(USER_ID), eq("邮箱绑定成功"),
                eq("您的账号已绑定邮箱 new@example.com，可用于密码找回和接收安全通知。"), eq("NONE"));
        assertThat(result.getExpGained()).isEqualTo(50);
        assertThat(result.getCurrentLevel()).isEqualTo(2);
        assertThat(result.isMerged()).isFalse();
        assertThat(result.getLogin()).isNull();
    }

    @Test
    void shouldRejectEmailAlreadyBoundByAnotherUser() {
        SysUser currentUser = SysUser.builder().id(USER_ID).username("alice").build();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(currentUser));
        when(emailCaptchaManager.verifyCaptcha("BIND", "used@example.com", "123456"))
                .thenReturn(true);
        when(userRepository.findByEmail("used@example.com")).thenReturn(Optional.of(
                SysUser.builder().id(99L).build()));

        assertThatThrownBy(() -> userService.bindEmail(
                new BindEmailRequest("used@example.com", "123456", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailAlreadyBound().getMessage());
        verify(userRepository, never()).save(any(SysUser.class));
        verifyNoInteractions(notificationService, achievementSettlementService);
    }

    @Test
    void shouldRejectEmailAlreadyBoundWhenWechatAccountHasNotConfirmed() {
        SysUser currentUser = SysUser.builder().id(USER_ID).username("alice").build();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(currentUser));
        when(emailCaptchaManager.verifyCaptcha("BIND", "used@example.com", "123456"))
                .thenReturn(true);
        when(userRepository.findByEmail("used@example.com")).thenReturn(Optional.of(
                SysUser.builder().id(99L).build()));
        when(wechatRepository.existsByUserId(USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> userService.bindEmail(
                new BindEmailRequest("used@example.com", "123456", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailAlreadyBound().getMessage());
        verifyNoInteractions(accountMergeService, authLoginService);
    }

    @Test
    void shouldRejectMergeWhenCurrentAccountIsNotWechatAccount() {
        SysUser currentUser = SysUser.builder().id(USER_ID).username("alice").build();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(currentUser));
        when(emailCaptchaManager.verifyCaptcha("BIND", "used@example.com", "123456"))
                .thenReturn(true);
        when(userRepository.findByEmail("used@example.com")).thenReturn(Optional.of(
                SysUser.builder().id(99L).build()));
        when(wechatRepository.existsByUserId(USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> userService.bindEmail(
                new BindEmailRequest("used@example.com", "123456", true)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailAlreadyBound().getMessage());
        verifyNoInteractions(accountMergeService, authLoginService);
    }

    @Test
    void shouldMergeIntoEmailOwnerAndReturnTargetLogin() {
        SysRole role = SysRole.builder().id(2L).roleCode("USER").roleName("普通用户").build();
        SysUser currentUser = SysUser.builder().id(USER_ID).username("alice").build();
        SysUser target = SysUser.builder().id(99L).username("bob")
                .email("used@example.com").role(role).build();
        SysUser mergedUser = SysUser.builder().id(99L).username("bob")
                .email("used@example.com").role(role).build();
        LoginVO login = LoginVO.builder().token("token").userId(99L).username("bob").build();

        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(currentUser));
        when(emailCaptchaManager.verifyCaptcha("BIND", "used@example.com", "123456"))
                .thenReturn(true);
        when(userRepository.findByEmail("used@example.com")).thenReturn(Optional.of(target));
        when(wechatRepository.existsByUserId(USER_ID)).thenReturn(true);
        when(userRepository.findById(99L)).thenReturn(Optional.of(mergedUser));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role));
        when(authLoginService.completeLogin(mergedUser, role, true, true)).thenReturn(login);

        BindEmailResultVO result = userService.bindEmail(
                new BindEmailRequest("used@example.com", "123456", true));

        verify(accountMergeService).mergeAccounts(currentUser, target);
        assertThat(result.isMerged()).isTrue();
        assertThat(result.getLogin()).isSameAs(login);
        verifyNoInteractions(notificationService, achievementSettlementService);
    }

    @Test
    void shouldSendMergeTemplateWhenEmailBelongsToAnotherAccount() {
        SysUser currentUser = SysUser.builder().id(USER_ID).username("alice").build();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(currentUser));
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(userRepository.findByEmail("used@example.com")).thenReturn(Optional.of(
                SysUser.builder().id(99L).build()));
        when(wechatRepository.existsByUserId(USER_ID)).thenReturn(true);
        when(emailCaptchaManager.generateCaptcha("BIND", "used@example.com")).thenReturn("123456");

        UserEmailCaptchaResultVO result = userService.sendBindEmailCaptcha(
                new UserEmailCaptchaRequest("used@example.com"));

        assertThat(result.isWillMerge()).isTrue();
        verify(emailService).sendTemplateMailSync(
                "used@example.com", EmailTemplate.EMAIL_MERGE_CAPTCHA, "123456");
    }

    @Test
    void shouldSendBindTemplateWhenEmailIsFree() {
        SysUser currentUser = SysUser.builder().id(USER_ID).username("alice").build();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(currentUser));
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(userRepository.findByEmail("new@example.com")).thenReturn(Optional.empty());
        when(emailCaptchaManager.generateCaptcha("BIND", "new@example.com")).thenReturn("123456");

        UserEmailCaptchaResultVO result = userService.sendBindEmailCaptcha(
                new UserEmailCaptchaRequest("new@example.com"));

        assertThat(result.isWillMerge()).isFalse();
        verify(emailService).sendTemplateMailSync(
                "new@example.com", EmailTemplate.EMAIL_BIND_CAPTCHA, "123456");
    }
}
