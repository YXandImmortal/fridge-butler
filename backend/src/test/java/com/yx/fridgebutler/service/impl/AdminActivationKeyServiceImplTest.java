package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.admin.ActivationKeyGenerateRequest;
import com.yx.fridgebutler.dto.admin.ActivationKeyQueryRequest;
import com.yx.fridgebutler.entity.SysActivationKey;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysActivationKeyRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.vo.admin.ActivationKeyVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminActivationKeyServiceImplTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Mock
    private SysActivationKeyRepository activationKeyRepository;

    @Mock
    private SysUserRepository sysUserRepository;

    @InjectMocks
    private AdminActivationKeyServiceImpl adminActivationKeyService;

    @Test
    void shouldGenerateRequestedNumberOfUniqueKeys() {
        ActivationKeyGenerateRequest request = new ActivationKeyGenerateRequest();
        request.setCount(2);
        request.setRemark("测试批次");
        when(activationKeyRepository.existsByKeyCode(anyString())).thenReturn(false);

        List<ActivationKeyVO> result = adminActivationKeyService.generateKeys(request);

        assertThat(result).hasSize(2);
        assertThat(result).extracting(ActivationKeyVO::getKeyCode)
                .allMatch(code -> code.startsWith("FB-") && code.length() == 11)
                .doesNotHaveDuplicates();
        assertThat(result).allMatch(key -> key.getStatus().equals("UNUSED")
                && key.getRemark().equals("测试批次"));
        verify(activationKeyRepository, times(2)).save(any(SysActivationKey.class));
    }

    @Test
    void shouldListKeysWithBoundUserAndSortedPagination() {
        SysActivationKey key = SysActivationKey.builder()
                .id(1L).keyCode("FB-ABC").status("BOUND")
                .boundTime(BASE_TIME).createTime(BASE_TIME).build();
        key.setBoundUserId(7L);
        when(activationKeyRepository.findByKeywordAndStatus(
                eq("FB"), eq("BOUND"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(key), PageRequest.of(0, 10), 1));
        when(sysUserRepository.findById(7L)).thenReturn(Optional.of(
                SysUser.builder().id(7L).username("alice").build()));
        ActivationKeyQueryRequest request = new ActivationKeyQueryRequest();
        request.setKeyword("FB");
        request.setStatus("BOUND");

        var result = adminActivationKeyService.getKeyList(request);

        assertThat(result.getContent().getFirst().getBoundUsername()).isEqualTo("alice");
        assertThat(result.getContent().getFirst().getBoundTime()).isEqualTo("2026-12-09 08:00:00");
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(activationKeyRepository).findByKeywordAndStatus(
                eq("FB"), eq("BOUND"), captor.capture());
        assertThat(captor.getValue().getSort().getOrderFor("createTime").getDirection())
                .isEqualTo(org.springframework.data.domain.Sort.Direction.DESC);
    }

    @Test
    void shouldIssueOnlyUnusedKey() {
        SysActivationKey key = SysActivationKey.builder().id(1L).status("UNUSED").build();
        when(activationKeyRepository.findById(1L)).thenReturn(Optional.of(key));

        adminActivationKeyService.issueKey(1L);

        assertThat(key.getStatus()).isEqualTo("ISSUED");
        verify(activationKeyRepository).save(key);
        SysActivationKey bound = SysActivationKey.builder().id(2L).status("BOUND").build();
        when(activationKeyRepository.findById(2L)).thenReturn(Optional.of(bound));
        assertThatThrownBy(() -> adminActivationKeyService.issueKey(2L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.activationKeyInvalid().getMessage());
        verify(activationKeyRepository, times(1)).save(any(SysActivationKey.class));
    }

    @Test
    void shouldRevokeBoundKeyAndDeactivateUser() {
        SysActivationKey key = SysActivationKey.builder().id(1L).status("BOUND").build();
        key.setBoundUserId(7L);
        SysUser user = SysUser.builder().id(7L).username("alice").isActivated(true).build();
        when(activationKeyRepository.findById(1L)).thenReturn(Optional.of(key));
        when(sysUserRepository.findById(7L)).thenReturn(Optional.of(user));

        adminActivationKeyService.revokeKey(1L);

        assertThat(key.getStatus()).isEqualTo("REVOKED");
        assertThat(user.getIsActivated()).isFalse();
        verify(sysUserRepository).save(user);
        verify(activationKeyRepository).save(key);
    }

    @Test
    void shouldDestroyIssuedKeyAndRejectBoundKey() {
        SysActivationKey issued = SysActivationKey.builder().id(1L).status("ISSUED").build();
        when(activationKeyRepository.findById(1L)).thenReturn(Optional.of(issued));
        adminActivationKeyService.destroyKey(1L);
        assertThat(issued.getStatus()).isEqualTo("DESTROYED");
        verify(activationKeyRepository).save(issued);

        SysActivationKey bound = SysActivationKey.builder().id(2L).status("BOUND").build();
        when(activationKeyRepository.findById(2L)).thenReturn(Optional.of(bound));
        assertThatThrownBy(() -> adminActivationKeyService.destroyKey(2L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.activationKeyInvalid().getMessage());
        verify(activationKeyRepository, times(1)).save(any(SysActivationKey.class));
    }
}
