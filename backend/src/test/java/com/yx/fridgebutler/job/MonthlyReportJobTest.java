package com.yx.fridgebutler.job;

import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.NotificationType;
import com.yx.fridgebutler.repository.SysNotificationRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.MonthlyReportService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.vo.gamification.MonthlyReportVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MonthlyReportJobTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter YEAR_MONTH_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final String TITLE = "📊 上月月度报告已生成";
    private static final String ACTION_TYPE = "VIEW_MONTHLY_REPORT";

    @Mock
    private SysUserRepository sysUserRepository;
    @Mock
    private MonthlyReportService monthlyReportService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private SysNotificationRepository notificationRepository;

    @InjectMocks
    private MonthlyReportJob job;

    @Test
    void shouldGenerateReportAndSendNotificationWhenBothMissing() {
        LocalDate today = LocalDate.now(ZONE);
        String yearMonth = today.minusMonths(1).format(YEAR_MONTH_FORMATTER);
        Instant monthStart = today.withDayOfMonth(1).atStartOfDay(ZONE).toInstant();
        givenUsers(user(1L));

        job.generateMonthlyReports();

        verify(monthlyReportService).generate(1L, yearMonth);
        verifyNotificationSent(1L, yearMonth);
        verify(notificationRepository).existsByUser_IdAndTypeAndActionTypeAndCreateTimeGreaterThanEqual(
                1L, NotificationType.SYSTEM.name(), ACTION_TYPE, monthStart);
    }

    @Test
    void shouldOnlySendNotificationWhenReportExistsAndNotificationMissing() {
        LocalDate today = LocalDate.now(ZONE);
        String yearMonth = today.minusMonths(1).format(YEAR_MONTH_FORMATTER);
        givenUsers(user(1L));
        when(monthlyReportService.getReport(1L, yearMonth)).thenReturn(mock(MonthlyReportVO.class));

        job.generateMonthlyReports();

        verify(monthlyReportService, never()).generate(anyLong(), anyString());
        verifyNotificationSent(1L, yearMonth);
    }

    @Test
    void shouldSkipWhenReportAndNotificationBothExist() {
        LocalDate today = LocalDate.now(ZONE);
        String yearMonth = today.minusMonths(1).format(YEAR_MONTH_FORMATTER);
        Instant monthStart = today.withDayOfMonth(1).atStartOfDay(ZONE).toInstant();
        givenUsers(user(1L));
        when(monthlyReportService.getReport(1L, yearMonth)).thenReturn(mock(MonthlyReportVO.class));
        when(notificationRepository.existsByUser_IdAndTypeAndActionTypeAndCreateTimeGreaterThanEqual(
                1L, NotificationType.SYSTEM.name(), ACTION_TYPE, monthStart)).thenReturn(true);

        job.generateMonthlyReports();

        verify(monthlyReportService, never()).generate(anyLong(), anyString());
        verifyNoInteractions(notificationService);
    }

    @Test
    void shouldOnlyGenerateReportWhenNotificationAlreadyExists() {
        LocalDate today = LocalDate.now(ZONE);
        String yearMonth = today.minusMonths(1).format(YEAR_MONTH_FORMATTER);
        Instant monthStart = today.withDayOfMonth(1).atStartOfDay(ZONE).toInstant();
        givenUsers(user(1L));
        when(notificationRepository.existsByUser_IdAndTypeAndActionTypeAndCreateTimeGreaterThanEqual(
                1L, NotificationType.SYSTEM.name(), ACTION_TYPE, monthStart)).thenReturn(true);

        job.generateMonthlyReports();

        verify(monthlyReportService).generate(1L, yearMonth);
        verifyNoInteractions(notificationService);
    }

    @Test
    void shouldContinueNextUserWhenReportGenerationFails() {
        LocalDate today = LocalDate.now(ZONE);
        String yearMonth = today.minusMonths(1).format(YEAR_MONTH_FORMATTER);
        givenUsers(user(1L), user(2L));
        when(monthlyReportService.generate(1L, yearMonth)).thenThrow(new RuntimeException("boom"));

        job.generateMonthlyReports();

        verify(monthlyReportService).generate(1L, yearMonth);
        verify(monthlyReportService).generate(2L, yearMonth);
        verifyNotificationSent(2L, yearMonth);
        verify(notificationService, never()).createSystemNotification(eq(1L), anyString(), anyString(), anyString());
    }

    @Test
    void shouldNotFailTaskWhenNotificationThrows() {
        LocalDate today = LocalDate.now(ZONE);
        String yearMonth = today.minusMonths(1).format(YEAR_MONTH_FORMATTER);
        givenUsers(user(1L));
        doThrow(new RuntimeException("notify failed")).when(notificationService)
                .createSystemNotification(eq(1L), anyString(), anyString(), anyString());

        assertThatCode(job::generateMonthlyReports).doesNotThrowAnyException();

        verify(monthlyReportService).generate(1L, yearMonth);
    }

    private SysUser user(long id) {
        return SysUser.builder().id(id).isDeleted(false).build();
    }

    private void givenUsers(SysUser... users) {
        when(sysUserRepository.findAll(any(PageRequest.class))).thenReturn(new PageImpl<>(List.of(users)));
    }

    private void verifyNotificationSent(long userId, String yearMonth) {
        verify(notificationService).createSystemNotification(
                eq(userId),
                eq(TITLE),
                eq("你的 " + yearMonth + " 月度冰箱管理报告已生成，快来看看你的保鲜成绩吧！"),
                eq(ACTION_TYPE));
    }
}
