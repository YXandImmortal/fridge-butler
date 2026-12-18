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
    private static final String MOBILE = "13900000001";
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
                .hasMessage(BusinessException.wechatPhoneUnmergeable().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
    }

    @Test
    void shouldMergeExistingNormalUserByMobileWithoutOverwritingProfile() {
        SysUser user = user(USER_ID, "existing-user", false);
        user.setPassword("existing-password");
        user.setEmail("existing@example.com");
        user.setIsActivated(false);
        SysRole role = normalRole();
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByMobile(MOBILE)).thenReturn(Optional.of(user));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role));
        when(wechatRepository.existsByAppIdAndUserId(APP_ID, USER_ID)).thenReturn(false);

        WechatAccountBindingService.BoundAccount result =
                bindingService.bindOrCreate(APP_ID, OPENID, "union-1", MOBILE);

        assertThat(result.user()).isSameAs(user);
        assertThat(result.role()).isSameAs(role);
        assertThat(user.getUsername()).isEqualTo("existing-user");
        assertThat(user.getPassword()).isEqualTo("existing-password");
        assertThat(user.getEmail()).isEqualTo("existing@example.com");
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
    void shouldRejectDisabledExistingUserOnPhoneMerge() {
        SysUser user = user(USER_ID, "disabled", true);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByMobile(MOBILE)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> bindingService.bindOrCreate(APP_ID, OPENID, null, MOBILE))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginForbidden().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
        verifyNoInteractions(provisioningService);
    }

    @Test
    void shouldRejectAdminAccountOnPhoneMerge() {
        SysUser user = user(USER_ID, "admin", false);
        user.setRoleId(1L);
        SysRole adminRole = SysRole.builder().id(1L).roleCode("SUPER_ADMIN").roleName("超级管理员").build();
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByMobile(MOBILE)).thenReturn(Optional.of(user));
        when(roleRepository.findById(1L)).thenReturn(Optional.of(adminRole));

        assertThatThrownBy(() -> bindingService.bindOrCreate(APP_ID, OPENID, null, MOBILE))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatPhoneUnmergeable().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
        verifyNoInteractions(provisioningService);
    }

    @Test
    void shouldRejectWhenUserAlreadyBoundToAnotherOpenidInSameApp() {
        SysUser user = user(USER_ID, "existing", false);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByMobile(MOBILE)).thenReturn(Optional.of(user));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(normalRole()));
        when(wechatRepository.existsByAppIdAndUserId(APP_ID, USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> bindingService.bindOrCreate(APP_ID, OPENID, null, MOBILE))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatPhoneBoundOther().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
    }

    @Test
    void shouldRejectPhoneMergeWhenRoleMissing() {
        SysUser user = user(USER_ID, "existing", false);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByMobile(MOBILE)).thenReturn(Optional.of(user));
        when(roleRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bindingService.bindOrCreate(APP_ID, OPENID, null, MOBILE))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.loginRoleNotFound().getMessage());
        verify(wechatRepository, never()).save(any(SysUserWechat.class));
    }

    @Test
    void shouldAutoRegisterAndBindWhenMobileNotFound() {
        SysUser newUser = user(USER_ID, "wx_abc", false);
        newUser.setMobile(MOBILE);
        newUser.setIsActivated(true);
        SysRole role = normalRole();
        LevelInfoVO level = LevelInfoVO.builder().currentLevel(1).build();
        UserAccountProvisioningService.ProvisionedUser provisioned =
                new UserAccountProvisioningService.ProvisionedUser(newUser, role, level);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByMobile(MOBILE)).thenReturn(Optional.empty());
        when(provisioningService.createWechatUser(MOBILE)).thenReturn(provisioned);
        when(wechatRepository.existsByAppIdAndUserId(APP_ID, USER_ID)).thenReturn(false);

        WechatAccountBindingService.BoundAccount result =
                bindingService.bindOrCreate(APP_ID, OPENID, null, MOBILE);

        assertThat(result.user()).isSameAs(newUser);
        assertThat(result.role()).isSameAs(role);
        ArgumentCaptor<SysUserWechat> captor = ArgumentCaptor.forClass(SysUserWechat.class);
        verify(wechatRepository).save(captor.capture());
        assertThat(captor.getValue().getUser()).isSameAs(newUser);
        assertThat(captor.getValue().getOpenid()).isEqualTo(OPENID);
        assertThat(captor.getValue().getUnionid()).isNull();
        verify(provisioningService).createWechatUser(MOBILE);
    }

    @Test
    void shouldPropagateRegisterClosedWhenAutoRegisterRejected() {
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByMobile(MOBILE)).thenReturn(Optional.empty());
        when(provisioningService.createWechatUser(MOBILE))
                .thenThrow(BusinessException.registerClosed());

        assertThatThrownBy(() -> bindingService.bindOrCreate(APP_ID, OPENID, null, MOBILE))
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
                bindingService.bindOrCreate(APP_ID, OPENID, "union-new", MOBILE);

        assertThat(result.user()).isSameAs(user);
        assertThat(result.role()).isSameAs(role);
        assertThat(binding.getUnionid()).isEqualTo("union-new");
        assertThat(binding.getLastLoginTime()).isNotNull();
        verify(wechatRepository).save(binding);
        verifyNoInteractions(provisioningService);
    }

    @Test
    void shouldConvertUniqueConstraintConflictToBoundOtherError() {
        SysUser user = user(USER_ID, "existing", false);
        when(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID)).thenReturn(Optional.empty());
        when(userRepository.findByMobile(MOBILE)).thenReturn(Optional.of(user));
        when(roleRepository.findById(2L)).thenReturn(Optional.of(normalRole()));
        when(wechatRepository.existsByAppIdAndUserId(APP_ID, USER_ID)).thenReturn(false);
        when(wechatRepository.save(any(SysUserWechat.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(() -> bindingService.bindOrCreate(APP_ID, OPENID, null, MOBILE))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.wechatPhoneBoundOther().getMessage());
    }

    private SysUser user(Long id, String username, boolean deleted) {
        SysUser user = SysUser.builder()
                .id(id)
                .username(username)
                .password("encoded-password")
                .mobile(MOBILE)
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
