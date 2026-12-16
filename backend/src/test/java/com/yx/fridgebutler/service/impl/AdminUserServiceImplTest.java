package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.admin.AdminUserQueryRequest;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.vo.admin.AdminUserVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceImplTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysRoleRepository sysRoleRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private AdminUserServiceImpl adminUserService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldListUsersWithInvertedStatusAndRoleDetails() {
        SysUser user = user(7L, "alice", 2L, false);
        when(sysUserRepository.findByKeywordAndStatus(
                eq("alice"), eq(false), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(user), PageRequest.of(0, 10), 1));
        when(sysRoleRepository.findById(2L)).thenReturn(Optional.of(
                SysRole.builder().id(2L).roleName("普通用户").build()));
        AdminUserQueryRequest request = new AdminUserQueryRequest();
        request.setKeyword("alice");
        request.setStatus(true);

        var result = adminUserService.getUserList(request);

        assertThat(result.getTotalElements()).isEqualTo(1);
        AdminUserVO vo = result.getContent().getFirst();
        assertThat(vo.getUsername()).isEqualTo("alice");
        assertThat(vo.getRoleName()).isEqualTo("普通用户");
        assertThat(vo.getStatus()).isTrue();
        assertThat(vo.getCreateTime()).isEqualTo("2026-12-09 08:00:00");
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(sysUserRepository).findByKeywordAndStatus(eq("alice"), eq(false), captor.capture());
        assertThat(captor.getValue().getPageNumber()).isZero();
        assertThat(captor.getValue().getSort().getOrderFor("createTime").getDirection())
                .isEqualTo(org.springframework.data.domain.Sort.Direction.DESC);
    }

    @Test
    void shouldRejectDisablingSelfButAllowDisablingAnotherUser() {
        SysUser admin = user(1L, "admin", 1L, false);
        when(sysUserRepository.findById(1L)).thenReturn(Optional.of(admin));
        assertThatThrownBy(() -> adminUserService.updateUserStatus(1L, false))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.adminCannotDisableSelf().getMessage());
        verify(sysUserRepository, never()).save(any(SysUser.class));

        SysUser other = user(2L, "alice", 2L, false);
        when(sysUserRepository.findById(2L)).thenReturn(Optional.of(other));
        adminUserService.updateUserStatus(2L, false);
        assertThat(other.getIsDeleted()).isTrue();
        verify(sysUserRepository).save(other);
    }

    @Test
    void shouldEnableDisabledUserWhenStatusTrue() {
        SysUser disabled = user(3L, "bob", 2L, true);
        when(sysUserRepository.findById(3L)).thenReturn(Optional.of(disabled));

        adminUserService.updateUserStatus(3L, true);

        assertThat(disabled.getIsDeleted()).isFalse();
        verify(sysUserRepository).save(disabled);
    }

    @Test
    void shouldResetPasswordWithEncodedRandomValueAndNotification() {
        SysUser user = user(7L, "alice", 2L, false);
        when(sysUserRepository.findById(7L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode(anyString())).thenAnswer(invocation ->
                "encoded-" + invocation.getArgument(0, String.class));

        String rawPassword = adminUserService.resetUserPassword(7L);

        assertThat(rawPassword).hasSize(12);
        assertThat(user.getPassword()).isEqualTo("encoded-" + rawPassword);
        assertThat(user.getPasswordUpdatedAt()).isNull();
        verify(sysUserRepository).save(user);
        verify(notificationService).createSystemNotification(
                eq(7L), eq("系统通知：密码已被重置"),
                eq("管理员已重置您的账号密码，请使用新密码登录，建议登录后尽快修改。"), eq("NONE"));
    }

    private SysUser user(Long id, String username, Long roleId, boolean deleted) {
        SysUser user = SysUser.builder()
                .id(id)
                .username(username)
                .mobile("13800000000")
                .email("user@example.com")
                .avatar("bot")
                .isDeleted(deleted)
                .isActivated(true)
                .guideCompleted(true)
                .createTime(BASE_TIME)
                .lastLoginTime(BASE_TIME)
                .build();
        user.setRoleId(roleId);
        return user;
    }
}
