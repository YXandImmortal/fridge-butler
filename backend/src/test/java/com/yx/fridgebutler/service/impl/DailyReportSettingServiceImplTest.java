package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.report.DailyReportSettingUpdateRequest;
import com.yx.fridgebutler.entity.BizDailyReportSetting;
import com.yx.fridgebutler.repository.DailyReportSettingRepository;
import com.yx.fridgebutler.vo.report.DailyReportSettingVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 每日冰箱报告设置服务测试。
 */
@ExtendWith(MockitoExtension.class)
class DailyReportSettingServiceImplTest {

    private static final Long USER_ID = 7L;

    @Mock
    private DailyReportSettingRepository settingRepository;

    @InjectMocks
    private DailyReportSettingServiceImpl settingService;

    @Test
    void shouldTreatMissingRecordAsEnabledWithoutCreating() {
        when(settingRepository.findByUser_Id(USER_ID)).thenReturn(Optional.empty());

        assertThat(settingService.isEnabled(USER_ID)).isTrue();
        verify(settingRepository, never()).save(any());
    }

    @Test
    void shouldReadEnabledFlagFromRecord() {
        BizDailyReportSetting enabled = BizDailyReportSetting.builder().id(1L).enabled((byte) 1).build();
        BizDailyReportSetting disabled = BizDailyReportSetting.builder().id(1L).enabled((byte) 0).build();
        when(settingRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(enabled), Optional.of(disabled));

        assertThat(settingService.isEnabled(USER_ID)).isTrue();
        assertThat(settingService.isEnabled(USER_ID)).isFalse();
    }

    @Test
    void shouldCreateDefaultEnabledSettingWhenMissing() {
        when(settingRepository.findByUser_Id(USER_ID)).thenReturn(Optional.empty());
        when(settingRepository.save(any(BizDailyReportSetting.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        DailyReportSettingVO vo = settingService.getSettingVO(USER_ID);

        assertThat(vo.getEnabled()).isTrue();
        ArgumentCaptor<BizDailyReportSetting> captor = ArgumentCaptor.forClass(BizDailyReportSetting.class);
        verify(settingRepository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(captor.getValue().getEnabled()).isEqualTo((byte) 1);
    }

    @Test
    void shouldUpdateSettingToDisabled() {
        BizDailyReportSetting existing = BizDailyReportSetting.builder().id(1L).enabled((byte) 1).build();
        when(settingRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(existing));

        settingService.updateSetting(USER_ID, DailyReportSettingUpdateRequest.builder().enabled(false).build());

        assertThat(existing.getEnabled()).isEqualTo((byte) 0);
        assertThat(existing.getUpdateTime()).isNotNull();
        verify(settingRepository).save(existing);
    }

    @Test
    void shouldDisableOnlyWhenStillEnabled() {
        BizDailyReportSetting enabled = BizDailyReportSetting.builder().id(1L).enabled((byte) 1).build();
        BizDailyReportSetting disabled = BizDailyReportSetting.builder().id(1L).enabled((byte) 0).build();
        when(settingRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(enabled), Optional.of(disabled));

        settingService.disable(USER_ID);
        settingService.disable(USER_ID);

        assertThat(enabled.getEnabled()).isEqualTo((byte) 0);
        verify(settingRepository).save(enabled);
        verify(settingRepository, never()).save(disabled);
    }
}
