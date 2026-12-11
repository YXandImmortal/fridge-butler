package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.admin.SystemConfigUpdateRequest;
import com.yx.fridgebutler.entity.SysConfig;
import com.yx.fridgebutler.repository.SysConfigRepository;
import com.yx.fridgebutler.vo.admin.SystemConfigVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminSystemServiceImplTest {

    @Mock
    private SysConfigRepository sysConfigRepository;

    @InjectMocks
    private AdminSystemServiceImpl adminSystemService;

    @Test
    void shouldInitializeMissingConfigsWithDefaults() {
        when(sysConfigRepository.findByConfigKey(anyString())).thenReturn(Optional.empty());
        when(sysConfigRepository.save(any(SysConfig.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SystemConfigVO result = adminSystemService.getSystemConfig();

        assertThat(result.getAnnouncement()).isEmpty();
        assertThat(result.getSystemDescription()).isEmpty();
        assertThat(result.getRegisterOpen()).isTrue();
        assertThat(result.getAiChatOpen()).isTrue();
        assertThat(result.getRequireActivationKey()).isFalse();
        assertThat(result.getAdminEmail()).isEmpty();
        verify(sysConfigRepository, times(6)).save(any(SysConfig.class));
    }

    @Test
    void shouldUpdateOnlyProvidedConfigsAndCreateMissingOnes() {
        SysConfig announcement = SysConfig.builder()
                .configKey("sys.announcement").configValue("旧公告").build();
        when(sysConfigRepository.findByConfigKey("sys.announcement"))
                .thenReturn(Optional.of(announcement));
        when(sysConfigRepository.findByConfigKey("sys.ai_chat_open"))
                .thenReturn(Optional.empty());
        SystemConfigUpdateRequest request = new SystemConfigUpdateRequest();
        request.setAnnouncement("新公告");
        request.setAiChatOpen(false);

        adminSystemService.updateSystemConfig(request);

        ArgumentCaptor<SysConfig> captor = ArgumentCaptor.forClass(SysConfig.class);
        verify(sysConfigRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(SysConfig::getConfigKey)
                .containsExactly("sys.announcement", "sys.ai_chat_open");
        assertThat(captor.getAllValues()).extracting(SysConfig::getConfigValue)
                .containsExactly("新公告", "false");
        assertThat(announcement.getDescription()).isEqualTo("系统公告内容");
        assertThat(captor.getAllValues().get(1).getDescription()).isEqualTo("AI聊天功能开关");
    }
}
