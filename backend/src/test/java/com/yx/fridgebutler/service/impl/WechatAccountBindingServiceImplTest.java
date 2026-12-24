package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.entity.SysUserWechat;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.repository.SysUserWechatRepository;
import com.yx.fridgebutler.service.UserAccountProvisioningService;
import com.yx.fridgebutler.service.WechatAccountBindingService;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WechatAccountBindingServiceImplTest {

    private static final Long USER_ID = 31L;
    private static final String APP_ID = "wx-app";
    private static final String OPENID = "openid-1";
    private static final String EMAIL = "user@example.com";
    private static final String USERNAME = "new-user";
    private static final Instant BASE_TIME = Instant.parse("2026-12-18T00:00:00Z");

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private SysRoleRepository roleRepository;

    @Mock
    private SysUserWechatRepository wechatRepository;

    @Mock
    private UserAccountProvisioningService provisioningService;

    @InjectMocks
    private WechatAccountBindingServiceImpl bindingService;

    @Test
    void shouldReturnEmptyWhenOpenidNotBound() {
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());

        Optional<WechatAccountBindingService.BoundAccount> result =
                bindingService.findBoundAccount(APP_ID, OPENID);

        assertThat(result).isEmpty();
        verifyNoInteractions(userRepository, roleRepository, provisioningService);
    }

    @Test
    void shouldFindBoundAccountAndUpdateLastLoginTime() {
        SysUser user = user(USER_ID, "alice", false);
        SysRole role = normalRole();
        SysUserWechat binding = binding(user);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.of(binding));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role));

        Optional<WechatAccountBindingService.BoundAccount> result =
                bindingService.findBoundAccount(APP_ID, OPENID);

        assertThat(result).isPresent();
        assertThat(result.get().user()).isSameAs(user);
        assertThat(result.get().role()).isSameAs(role);
        assertThat(binding.getLastLoginTime()).isNotNull();
        assertThat(binding.getUpdateTime()).isNotNull();
        verify(wechatRepository).save(binding);
        verifyNoInteractions(provisioningService);
    }

    @Test
    void shouldRejectDisabledBoundAccount() {
        SysUser user = user(USER_ID, "alice", true);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID))
                .thenReturn(Optional.of(binding(user)));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> bindingService.findBoundAccount(APP_ID, OPENID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginForbidden().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
    }

    @Test
    void shouldRejectBoundAccountWithNonNormalRole() {
        SysUser user = user(USER_ID, "admin", false);
        user.setRoleId(1L);
        SysRole adminRole = SysRole.builder().id(1L).roleCode("SUPER_ADMIN").roleName("超级管理员").build();
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID))
                .thenReturn(Optional.of(binding(user)));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(roleRepository.findById(1L)).thenReturn(Optional.of(adminRole));

        assertThatThrownBy(() -> bindingService.findBoundAccount(APP_ID, OPENID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatEmailUnmergeable().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
    }

    @Test
    void shouldBindExistingNormalUserByEmailWithoutOverwritingProfile() {
        SysUser user = user(USER_ID, "existing-user", false);
        user.setPassword("existing-password");
        user.setEmail(EMAIL);
        user.setIsActivated(false);
        SysRole role = normalRole();
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role));
        when(wechatRepository.existsByAppIdAndUserId(APP_ID, USER_ID)).thenReturn(false);

        WechatAccountBindingService.BoundAccount result =
                bindingService.bindByEmail(APP_ID, OPENID, "union-1", EMAIL);

        assertThat(result.user()).isSameAs(user);
        assertThat(result.role()).isSameAs(role);
        assertThat(user.getUsername()).isEqualTo("existing-user");
        assertThat(user.getPassword()).isEqualTo("existing-password");
        assertThat(user.getEmail()).isEqualTo(EMAIL);
        assertThat(user.getIsActivated()).isFalse();

        ArgumentCaptor<SysUserWechat> captor = ArgumentCaptor.forClass(SysUserWechat.class);
        verify(wechatRepository).save(captor.capture());
        SysUserWechat saved = captor.getValue();
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getAppId()).isEqualTo(APP_ID);
        assertThat(saved.getOpenid()).isEqualTo(OPENID);
        assertThat(saved.getUnionid()).isEqualTo("union-1");
        assertThat(saved.getCreateTime()).isNotNull();
        assertThat(saved.getLastLoginTime()).isNotNull();
        verifyNoInteractions(provisioningService);
    }

    @Test
    void shouldRejectWhenEmailAccountNotFound() {
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bindingService.bindByEmail(APP_ID, OPENID, null, EMAIL))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatEmailAccountUnavailable().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
        verifyNoInteractions(provisioningService);
    }

    @Test
    void shouldRejectDeletedEmailAccount() {
        SysUser user = user(USER_ID, "disabled", true);
        user.setEmail(EMAIL);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> bindingService.bindByEmail(APP_ID, OPENID, null, EMAIL))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatEmailAccountUnavailable().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
        verifyNoInteractions(provisioningService);
    }

    @Test
    void shouldRejectAdminAccountOnEmailBind() {
        SysUser user = user(USER_ID, "admin", false);
        user.setRoleId(1L);
        user.setEmail(EMAIL);
        SysRole adminRole = SysRole.builder().id(1L).roleCode("SUPER_ADMIN").roleName("超级管理员").build();
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(roleRepository.findById(1L)).thenReturn(Optional.of(adminRole));

        assertThatThrownBy(() -> bindingService.bindByEmail(APP_ID, OPENID, null, EMAIL))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatEmailUnmergeable().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
        verifyNoInteractions(provisioningService);
    }

    @Test
    void shouldRejectWhenUserAlreadyBoundToAnotherOpenidInSameApp() {
        SysUser user = user(USER_ID, "existing", false);
        user.setEmail(EMAIL);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(normalRole()));
        when(wechatRepository.existsByAppIdAndUserId(APP_ID, USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> bindingService.bindByEmail(APP_ID, OPENID, null, EMAIL))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatEmailBoundOther().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
    }

    @Test
    void shouldRejectEmailBindWhenRoleMissing() {
        SysUser user = user(USER_ID, "existing", false);
        user.setEmail(EMAIL);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(roleRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bindingService.bindByEmail(APP_ID, OPENID, null, EMAIL))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginRoleNotFound().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
    }

    @Test
    void shouldRegisterNewUserWithUsernameAndBindOpenid() {
        SysUser newUser = user(USER_ID, USERNAME, false);
        newUser.setMobile(null);
        newUser.setEmail(null);
        SysRole role = normalRole();
        LevelInfoVO level = LevelInfoVO.builder().currentLevel(1).build();
        UserAccountProvisioningService.ProvisionedUser provisioned =
                new UserAccountProvisioningService.ProvisionedUser(newUser, role, level);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.existsByUsername(USERNAME)).thenReturn(false);
        when(provisioningService.createWechatUser(USERNAME)).thenReturn(provisioned);

        WechatAccountBindingService.BoundAccount result =
                bindingService.registerWithUsername(APP_ID, OPENID, null, USERNAME);

        assertThat(result.user()).isSameAs(newUser);
        assertThat(result.role()).isSameAs(role);
        ArgumentCaptor<SysUserWechat> captor = ArgumentCaptor.forClass(SysUserWechat.class);
        verify(wechatRepository).save(captor.capture());
        assertThat(captor.getValue().getUser()).isSameAs(newUser);
        assertThat(captor.getValue().getOpenid()).isEqualTo(OPENID);
        assertThat(captor.getValue().getUnionid()).isNull();
        verify(provisioningService).createWechatUser(USERNAME);
    }

    @Test
    void shouldRejectRegisterWhenUsernameExists() {
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.existsByUsername(USERNAME)).thenReturn(true);

        assertThatThrownBy(() -> bindingService.registerWithUsername(APP_ID, OPENID, null, USERNAME))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.registerUserExist().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
        verifyNoInteractions(provisioningService);
    }

    @Test
    void shouldPropagateRegisterClosedWhenRegisterRejected() {
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.existsByUsername(USERNAME)).thenReturn(false);
        when(provisioningService.createWechatUser(USERNAME))
                .thenThrow(BusinessException.registerClosed());

        assertThatThrownBy(() -> bindingService.registerWithUsername(APP_ID, OPENID, null, USERNAME))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.registerClosed().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
    }

    @Test
    void shouldReturnExistingBindingWhenConcurrentBindAlreadyCreated() {
        SysUser user = user(USER_ID, "existing", false);
        SysRole role = normalRole();
        SysUserWechat binding = binding(user);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.of(binding));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role));

        WechatAccountBindingService.BoundAccount result =
                bindingService.bindByEmail(APP_ID, OPENID, "union-new", EMAIL);

        assertThat(result.user()).isSameAs(user);
        assertThat(result.role()).isSameAs(role);
        assertThat(binding.getUnionid()).isEqualTo("union-new");
        assertThat(binding.getLastLoginTime()).isNotNull();
        verify(wechatRepository).save(binding);
        verifyNoInteractions(provisioningService);
    }

    @Test
    void shouldConvertUniqueConstraintConflictToEmailBoundOtherError() {
        SysUser user = user(USER_ID, "existing", false);
        user.setEmail(EMAIL);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(normalRole()));
        when(wechatRepository.existsByAppIdAndUserId(APP_ID, USER_ID)).thenReturn(false);
        when(wechatRepository.save(any(SysUserWechat.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(() -> bindingService.bindByEmail(APP_ID, OPENID, null, EMAIL))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatEmailBoundOther().getMessage());
    }

    @Test
    void shouldConvertUniqueConstraintConflictOnRegisterToUserExistError() {
        SysUser newUser = user(USER_ID, USERNAME, false);
        SysRole role = normalRole();
        UserAccountProvisioningService.ProvisionedUser provisioned =
                new UserAccountProvisioningService.ProvisionedUser(newUser, role,
                        LevelInfoVO.builder().currentLevel(1).build());
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.existsByUsername(USERNAME)).thenReturn(false);
        when(provisioningService.createWechatUser(USERNAME)).thenReturn(provisioned);
        when(wechatRepository.save(any(SysUserWechat.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(() -> bindingService.registerWithUsername(APP_ID, OPENID, null, USERNAME))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.registerUserExist().getMessage());
    }

    private SysUser user(Long id, String username, boolean deleted) {
        SysUser user = SysUser.builder()
                .id(id)
                .username(username)
                .password("encoded-password")
                .mobile(null)
                .email(null)
                .avatar("bot")
                .isDeleted(deleted)
                .isActivated(true)
                .guideCompleted(false)
                .createTime(BASE_TIME)
                .build();
        user.setRoleId(2L);
        return user;
    }

    private SysRole normalRole() {
        return SysRole.builder().id(2L).roleCode("USER").roleName("普通用户").build();
    }

    private SysUserWechat binding(SysUser user) {
        return SysUserWechat.builder()
                .id(1L)
                .user(user)
                .appId(APP_ID)
                .openid(OPENID)
                .unionid("union-old")
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .build();
    }
}
