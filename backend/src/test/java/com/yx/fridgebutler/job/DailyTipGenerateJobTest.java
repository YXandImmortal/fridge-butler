package com.yx.fridgebutler.job;

import com.yx.fridgebutler.service.DailyTipService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DailyTipGenerateJobTest {

    @Mock
    private DailyTipService dailyTipService;

    @InjectMocks
    private DailyTipGenerateJob job;

    @Test
    void shouldGenerateTodayTipWhenAbsent() {
        when(dailyTipService.generateTodayTipIfAbsent()).thenReturn(true);

        job.generateDailyTip();

        verify(dailyTipService).generateTodayTipIfAbsent();
    }

    @Test
    void shouldHandleExistingTodayTip() {
        when(dailyTipService.generateTodayTipIfAbsent()).thenReturn(false);

        job.generateDailyTip();

        verify(dailyTipService).generateTodayTipIfAbsent();
    }

    @Test
    void shouldSwallowServiceException() {
        when(dailyTipService.generateTodayTipIfAbsent()).thenThrow(new RuntimeException("ai down"));

        assertThatCode(job::generateDailyTip).doesNotThrowAnyException();

        verify(dailyTipService).generateTodayTipIfAbsent();
    }
}
