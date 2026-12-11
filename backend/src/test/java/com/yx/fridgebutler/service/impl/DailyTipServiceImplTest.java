package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.entity.SysDailyTip;
import com.yx.fridgebutler.enums.DailyTipType;
import com.yx.fridgebutler.repository.DailyTipRepository;
import com.yx.fridgebutler.service.DeepSeekService;
import com.yx.fridgebutler.vo.dailytip.DailyTipVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DailyTipServiceImplTest {

    @Mock
    private DailyTipRepository dailyTipRepository;

    @Mock
    private PromptTemplateLoader promptLoader;

    @Mock
    private DeepSeekService deepSeekService;

    @InjectMocks
    private DailyTipServiceImpl dailyTipService;

    @Test
    void shouldUseExistingTipAndSkipGeneration() {
        LocalDate today = LocalDate.now();
        SysDailyTip existing = SysDailyTip.builder()
                .id(1L)
                .tipType(DailyTipType.RIDDLE)
                .emoji("🧊")
                .title("今日谜语")
                .content("什么越冷越热？")
                .answer("冰箱")
                .tipDate(today)
                .build();
        when(dailyTipRepository.findByTipDate(today)).thenReturn(Optional.of(existing));
        when(dailyTipRepository.existsByTipDate(today)).thenReturn(true);

        DailyTipVO result = dailyTipService.getTodayTip();
        boolean generated = dailyTipService.generateTodayTipIfAbsent();

        assertThat(result.getType()).isEqualTo("RIDDLE");
        assertThat(result.getTypeLabel()).isEqualTo("谜语");
        assertThat(result.getAnswer()).isEqualTo("冰箱");
        assertThat(generated).isFalse();
        assertThat(dailyTipService.getTipByDate(today).getId()).isEqualTo(1L);
        verify(deepSeekService, never()).chat(anyString(), anyString());
        verify(dailyTipRepository, never()).save(any(SysDailyTip.class));
    }

    @Test
    void shouldRetryAndSaveValidTipWithRequiredFieldDefaults() {
        LocalDate today = LocalDate.now();
        when(dailyTipRepository.existsByTipDate(today)).thenReturn(false);
        when(promptLoader.getPrompt(eq("daily-tip"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString()))
                .thenReturn("not-json")
                .thenReturn("{\"type\":\"TIP\",\"emoji\":\"🥶\",\"title\":null,\"content\":\"先进的食物先取出。\",\"answer\":null}");
        when(dailyTipRepository.save(any(SysDailyTip.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        boolean generated = dailyTipService.generateTodayTipIfAbsent();

        assertThat(generated).isTrue();
        ArgumentCaptor<SysDailyTip> captor = ArgumentCaptor.forClass(SysDailyTip.class);
        verify(dailyTipRepository).save(captor.capture());
        assertThat(captor.getValue().getTipType()).isEqualTo(DailyTipType.TIP);
        assertThat(captor.getValue().getTitle()).isEqualTo("冰箱小贴士");
        assertThat(captor.getValue().getEmoji()).isEqualTo("🥶");
        assertThat(captor.getValue().getContent()).isEqualTo("先进的食物先取出。");
        assertThat(captor.getValue().getAnswer()).isEmpty();
        verify(deepSeekService, times(2)).chat(anyString(), anyString());
    }

    @Test
    void shouldUseFallbackTipAfterTwoInvalidResponses() {
        LocalDate today = LocalDate.now();
        when(dailyTipRepository.existsByTipDate(today)).thenReturn(false);
        when(promptLoader.getPrompt(eq("daily-tip"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("invalid", "{}");
        when(dailyTipRepository.save(any(SysDailyTip.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        boolean generated = dailyTipService.generateTodayTipIfAbsent();

        assertThat(generated).isTrue();
        ArgumentCaptor<SysDailyTip> captor = ArgumentCaptor.forClass(SysDailyTip.class);
        verify(dailyTipRepository).save(captor.capture());
        assertThat(captor.getValue().getTipType()).isEqualTo(DailyTipType.FACT);
        assertThat(captor.getValue().getTitle()).isEqualTo("冰箱小贴士");
        assertThat(captor.getValue().getEmoji()).isEqualTo("🧊");
        assertThat(captor.getValue().getContent()).contains("冰箱门不要频繁开关");
        verify(deepSeekService, times(2)).chat(anyString(), anyString());
    }
}
