package com.yx.fridgebutler.job;

import com.yx.fridgebutler.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class NotificationGenerateJobTest {

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private NotificationGenerateJob job;

    @Test
    void shouldDelegateToNotificationService() {
        job.generateExpiringNotifications();

        verify(notificationService).generateExpiringNotifications();
    }

    @Test
    void shouldSwallowServiceException() {
        doThrow(new RuntimeException("boom")).when(notificationService).generateExpiringNotifications();

        assertThatCode(job::generateExpiringNotifications).doesNotThrowAnyException();

        verify(notificationService).generateExpiringNotifications();
    }
}
