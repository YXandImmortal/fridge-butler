package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.gamification.AchievementSettingsUpdateRequest;
import com.yx.fridgebutler.entity.BizUserAchievementSetting;
import com.yx.fridgebutler.repository.UserAchievementSettingRepository;
import com.yx.fridgebutler.vo.gamification.AchievementSettingsVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AchievementSettingServiceImplTest {

    private static final Long USER_ID = 7L;

    @Mock
    private UserAchievementSettingRepository settingRepository;

    @InjectMocks
    private AchievementSettingServiceImpl settingService;

    @Test
    void shouldCreateDefaultSetting() {
        when(settingRepository.findByUser_Id(USER_ID)).thenReturn(Optional.empty());
        when(settingRepository.save(any(BizUserAchievementSetting.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        BizUserAchievementSetting result = settingService.getOrCreateSetting(USER_ID);

        assertThat(result.getUserId()).isEqualTo(USER_ID);
        assertThat(result.getPanelHidden()).isZero();
        assertThat(result.getAutoStreakProtect()).isEqualTo((byte) 1);
        assertThat(result.getStreakProtectNotify()).isEqualTo((byte) 1);
        assertThat(result.getUpdatedAt()).isNotNull();
        verify(settingRepository).save(result);
    }

    @Test
    void shouldMapExistingSettingToViewObject() {
        BizUserAchievementSetting setting = BizUserAchievementSetting.builder()
                .user(null)
                .panelHidden((byte) 1)
                .autoStreakProtect((byte) 0)
                .streakProtectNotify((byte) 1)
                .build();
        setting.setUserId(USER_ID);
        when(settingRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(setting));

        AchievementSettingsVO result = settingService.getSettingVO(USER_ID);

        assertThat(result.getPanelHidden()).isTrue();
        assertThat(result.getAutoStreakProtect()).isFalse();
        assertThat(result.getStreakProtectNotify()).isTrue();
        verify(settingRepository, never()).save(any(BizUserAchievementSetting.class));
    }

    @Test
    void shouldUpdateOnlyProvidedFlags() {
        BizUserAchievementSetting setting = BizUserAchievementSetting.builder()
                .panelHidden((byte) 0)
                .autoStreakProtect((byte) 1)
                .streakProtectNotify((byte) 1)
                .build();
        setting.setUserId(USER_ID);
        when(settingRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(setting));
        AchievementSettingsUpdateRequest request = AchievementSettingsUpdateRequest.builder()
                .panelHidden(true)
                .autoStreakProtect(null)
                .streakProtectNotify(false)
                .build();

        settingService.updateSetting(USER_ID, request);

        assertThat(setting.getPanelHidden()).isEqualTo((byte) 1);
        assertThat(setting.getAutoStreakProtect()).isEqualTo((byte) 1);
        assertThat(setting.getStreakProtectNotify()).isZero();
        assertThat(setting.getUpdatedAt()).isNotNull();
        verify(settingRepository).save(setting);
    }
}
