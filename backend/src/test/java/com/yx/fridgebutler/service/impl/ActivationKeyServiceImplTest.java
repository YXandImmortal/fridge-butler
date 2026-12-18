package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.SysActivationKey;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysActivationKeyRepository;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AuthLoginService;
import com.yx.fridgebutler.vo.auth.LoginVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
class ActivationKeyServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Mock
    private SysActivationKeyRepository activationKeyRepository;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysRoleRepository sysRoleRepository;

    @Mock
    private AuthLoginService authLoginService;

    @InjectMocks
    private ActivationKeyServiceImpl activationKeyService;

    @Test
    void shouldBindKeyActivateUserAndReturnDelegatedLoginResponse() {
        SysActivationKey key = SysActivationKey.builder().keyCode("FB-ABC").status("ISSUED").build();
        when(activationKeyRepository.findByKeyCode("FB-ABC")).thenReturn(Optional.of(key));
        SysUser user = SysUser.builder()
                .id(USER_ID).username("alice").mobile("13800000000").avatar("bot")
                .isActivated(false).guideCompleted(false).createTime(BASE_TIME).build();
        user.setRoleId(2L);
        SysRole role = SysRole.builder().id(2L).roleCode("USER").roleName("普通用户").build();
        when(sysUserRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(sysRoleRepository.findById(2L)).thenReturn(Optional.of(role));
        LoginVO expected = LoginVO.builder()
                .token("jwt-token")
                .roleName("普通用户")
                .isActivated(true)
                .needActivation(false)
                .requirePasswordChange(true)
                .build();
        when(authLoginService.buildActivationResponse(user, role)).thenReturn(expected);

        LoginVO result = activationKeyService.verifyKey("fb-abc", USER_ID);

        assertThat(result).isSameAs(expected);
        assertThat(key.getStatus()).isEqualTo("BOUND");
        assertThat(key.getBoundUserId()).isEqualTo(USER_ID);
        assertThat(key.getBoundTime()).isNotNull();
        assertThat(user.getIsActivated()).isTrue();
        verify(activationKeyRepository).save(key);
        verify(sysUserRepository).save(user);
        verify(authLoginService).buildActivationResponse(user, role);
    }

    @Test
    void shouldDelegateActivationResponseWithNullRoleWhenRoleMissing() {
        SysActivationKey key = SysActivationKey.builder().keyCode("FB-NOROLE").status("UNUSED").build();
        when(activationKeyRepository.findByKeyCode("FB-NOROLE")).thenReturn(Optional.of(key));
        SysUser user = SysUser.builder()
                .id(USER_ID).username("alice").mobile("13800000000").avatar("bot")
                .isActivated(false).guideCompleted(false).createTime(BASE_TIME).build();
        user.setRoleId(99L);
        when(sysUserRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(sysRoleRepository.findById(99L)).thenReturn(Optional.empty());
        LoginVO expected = LoginVO.builder().token("jwt-token").roleName("USER").build();
        when(authLoginService.buildActivationResponse(user, null)).thenReturn(expected);

        LoginVO result = activationKeyService.verifyKey("fb-norole", USER_ID);

        assertThat(result).isSameAs(expected);
        assertThat(user.getIsActivated()).isTrue();
        verify(authLoginService).buildActivationResponse(user, null);
    }

    @Test
    void shouldRejectUsedOrRevokedKeyWithoutSaving() {
        SysActivationKey used = SysActivationKey.builder().keyCode("USED").status("BOUND").build();
        when(activationKeyRepository.findByKeyCode("USED")).thenReturn(Optional.of(used));
        assertThatThrownBy(() -> activationKeyService.verifyKey("used", USER_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.activationKeyAlreadyUsed().getMessage());

        SysActivationKey revoked = SysActivationKey.builder().keyCode("REVOKED").status("REVOKED").build();
        when(activationKeyRepository.findByKeyCode("REVOKED")).thenReturn(Optional.of(revoked));
        assertThatThrownBy(() -> activationKeyService.verifyKey("revoked", USER_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.activationKeyRevoked().getMessage());

        verify(activationKeyRepository, never()).save(any(SysActivationKey.class));
        verifyNoInteractions(authLoginService);
    }

    @Test
    void shouldRejectDestroyedKeyWithDestroyedError() {
        SysActivationKey destroyed = SysActivationKey.builder().keyCode("DESTROYED").status("DESTROYED").build();
        when(activationKeyRepository.findByKeyCode("DESTROYED")).thenReturn(Optional.of(destroyed));

        assertThatThrownBy(() -> activationKeyService.verifyKey("destroyed", USER_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.activationKeyDestroyed().getMessage());

        verify(activationKeyRepository, never()).save(any(SysActivationKey.class));
        verifyNoInteractions(authLoginService);
    }

    @Test
    void shouldRejectUnknownKey() {
        when(activationKeyRepository.findByKeyCode("MISSING")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> activationKeyService.verifyKey("missing", USER_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.activationKeyInvalid().getMessage());
        verify(activationKeyRepository, never()).save(any(SysActivationKey.class));
        verifyNoInteractions(authLoginService);
    }
}
