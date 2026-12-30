package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.report.DailyReportEmailContext;
import com.yx.fridgebutler.entity.BizDailyFreshnessSnapshot;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.SysDailyReportLog;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.DailyReportSendStatus;
import com.yx.fridgebutler.enums.EmailSendResult;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.DailyFreshnessSnapshotRepository;
import com.yx.fridgebutler.repository.DailyReportLogRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.security.DailyReportUnsubscribeTokenProvider;
import com.yx.fridgebutler.service.DailyReportSettingService;
import com.yx.fridgebutler.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 每日冰箱报告服务测试。
 */
@ExtendWith(MockitoExtension.class)
class DailyReportServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final LocalDate REPORT_DATE = LocalDate.of(2026, 12, 31);
    private static final String EMAIL = "user@example.com";
    private static final String SUBJECT = "【智鲜·引擎】管家呈报：12月31日 冰箱日报";
    private static final String RENDERED_HTML = "<html>report</html>";

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private DailyFreshnessSnapshotRepository snapshotRepository;

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private BizFridgeItemRepository itemRepository;

    @Mock
    private DailyReportSettingService settingService;

    @Mock
    private DailyReportLogRepository logRepository;

    @Mock
    private EmailService emailService;

    @Mock
    private SpringTemplateEngine templateEngine;

    @Mock
    private DailyReportUnsubscribeTokenProvider tokenProvider;

    @InjectMocks
    private DailyReportServiceImpl dailyReportService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(dailyReportService, "baseUrl", "https://fridge-butler.top");
        ReflectionTestUtils.setField(dailyReportService, "autoDisableAfterPermanentDays", 3);
    }

    @Test
    void shouldSkipWhenEmailMissingOrInvalid() {
        SysUser noEmail = SysUser.builder().id(USER_ID).isDeleted(false).build();
        SysUser blankEmail = SysUser.builder().id(USER_ID).email("   ").isDeleted(false).build();
        SysUser badEmail = SysUser.builder().id(USER_ID).email("not-an-email").isDeleted(false).build();
        SysUser deleted = SysUser.builder().id(USER_ID).email(EMAIL).isDeleted(true).build();

        assertThat(dailyReportService.trySendDailyReport(noEmail, REPORT_DATE)).isFalse();
        assertThat(dailyReportService.trySendDailyReport(blankEmail, REPORT_DATE)).isFalse();
        assertThat(dailyReportService.trySendDailyReport(badEmail, REPORT_DATE)).isFalse();
        assertThat(dailyReportService.trySendDailyReport(deleted, REPORT_DATE)).isFalse();

        verifyNoInteractions(logRepository, emailService, settingService);
    }

    @Test
    void shouldSkipWhenSettingDisabled() {
        when(settingService.isEnabled(USER_ID)).thenReturn(false);

        assertThat(dailyReportService.trySendDailyReport(user(), REPORT_DATE)).isFalse();

        verifyNoInteractions(logRepository, emailService);
    }

    @Test
    void shouldSkipWithoutSnapshotOrValidFood() {
        when(settingService.isEnabled(USER_ID)).thenReturn(true);
        when(snapshotRepository.findByUser_IdAndSnapshotDate(USER_ID, REPORT_DATE.minusDays(1)))
                .thenReturn(Optional.empty(), Optional.of(snapshot(-1, "-")));

        assertThat(dailyReportService.trySendDailyReport(user(), REPORT_DATE)).isFalse();
        assertThat(dailyReportService.trySendDailyReport(user(), REPORT_DATE)).isFalse();

        verifyNoInteractions(logRepository, emailService);
    }

    @Test
    void shouldSkipWhenAttemptClaimFails() {
        when(settingService.isEnabled(USER_ID)).thenReturn(true);
        when(snapshotRepository.findByUser_IdAndSnapshotDate(USER_ID, REPORT_DATE.minusDays(1)))
                .thenReturn(Optional.of(snapshot(82, "A")));
        when(logRepository.claimAttempt(USER_ID, REPORT_DATE, 3)).thenReturn(0);
        when(logRepository.existsByUser_IdAndReportDate(USER_ID, REPORT_DATE)).thenReturn(true);

        assertThat(dailyReportService.trySendDailyReport(user(), REPORT_DATE)).isFalse();

        verifyNoInteractions(emailService);
    }

    @Test
    void shouldInsertPendingLogWhenNoRecordExists() {
        when(settingService.isEnabled(USER_ID)).thenReturn(true);
        when(snapshotRepository.findByUser_IdAndSnapshotDate(USER_ID, REPORT_DATE.minusDays(1)))
                .thenReturn(Optional.of(snapshot(82, "A")));
        when(logRepository.claimAttempt(USER_ID, REPORT_DATE, 3)).thenReturn(0);
        when(logRepository.existsByUser_IdAndReportDate(USER_ID, REPORT_DATE)).thenReturn(false);
        when(logRepository.saveAndFlush(any(SysDailyReportLog.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(dailyReportService.trySendDailyReport(user(), REPORT_DATE)).isFalse();

        ArgumentCaptor<SysDailyReportLog> captor = ArgumentCaptor.forClass(SysDailyReportLog.class);
        verify(logRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(DailyReportSendStatus.PENDING);
        assertThat(captor.getValue().getAttemptCount()).isEqualTo((byte) 0);
        assertThat(captor.getValue().getUserId()).isEqualTo(USER_ID);
        verifyNoInteractions(emailService);
    }

    @Test
    void shouldSendReportWithGroupLimitAndAbsoluteLinks() {
        stubSendPath(expiredItems(7));
        when(emailService.sendHtmlMailSync(EMAIL, SUBJECT, RENDERED_HTML)).thenReturn(EmailSendResult.SUCCESS);

        assertThat(dailyReportService.trySendDailyReport(user(), REPORT_DATE)).isTrue();

        verify(logRepository).markSuccess(USER_ID, REPORT_DATE);
        ArgumentCaptor<Context> contextCaptor = ArgumentCaptor.forClass(Context.class);
        verify(templateEngine).process(eq("mail/daily-report"), contextCaptor.capture());
        DailyReportEmailContext report =
                (DailyReportEmailContext) contextCaptor.getValue().getVariable("report");

        assertThat(report.getReportDateText()).isEqualTo("12月31日");
        assertThat(report.getScore()).isEqualTo(82);
        assertThat(report.getScoreDeltaText()).isEqualTo("较昨日 +3");
        assertThat(report.getExpiredTotal()).isEqualTo(7);
        assertThat(report.getExpiredItems()).hasSize(5);
        assertThat(report.getExpiredMore()).isEqualTo(2);
        assertThat(report.getExpiring1dMore()).isZero();
        assertThat(report.getExpiring3dMore()).isZero();
        assertThat(report.getExpiredItems().getFirst().getItemName()).hasSize(21).endsWith("…");
        assertThat(report.getExpiredItems().getFirst().getQuantityText()).isEqualTo("2 盒");
        assertThat(report.getExpiredItems().getFirst().getFridgeName()).isEqualTo("厨房冰箱");
        assertThat(report.getExpiredItems().getFirst().getDaysText()).isEqualTo("已过期 5 天");
        assertThat(report.getExpiring1dTotal()).isZero();
        assertThat(report.getExpiring3dTotal()).isZero();
        assertThat(report.getExpiring7dCount()).isZero();
        assertThat(report.getFridgeCount()).isEqualTo(2);
        assertThat(report.getItemCount()).isEqualTo(36);
        assertThat(report.getCapacityRateText()).isEqualTo("63%");
        assertThat(report.getItemManageUrl()).isEqualTo("https://fridge-butler.top/fridge/items");
        assertThat(report.getPurchaseUrl()).isEqualTo("https://fridge-butler.top/purchase/plan");
        assertThat(report.getDataCenterUrl()).isEqualTo("https://fridge-butler.top/data-center/index");
        assertThat(report.getSettingUrl()).isEqualTo("https://fridge-butler.top/user/center");
        assertThat(report.getUnsubscribeUrl())
                .isEqualTo("https://fridge-butler.top/unsubscribe?token=token-abc");
    }

    @Test
    void shouldMarkPermanentFailureAndAutoDisableAfterConsecutiveDays() {
        stubSendPath(expiredItems(1));
        when(emailService.sendHtmlMailSync(anyString(), anyString(), anyString()))
                .thenReturn(EmailSendResult.RECIPIENT_INVALID);
        when(logRepository.countPermanentFailureDays(USER_ID, REPORT_DATE.minusDays(2), REPORT_DATE))
                .thenReturn(3L);

        assertThat(dailyReportService.trySendDailyReport(user(), REPORT_DATE)).isFalse();

        verify(logRepository).markPermanentFailure(eq(USER_ID), eq(REPORT_DATE), anyString());
        verify(settingService).disable(USER_ID);
        verify(logRepository, never()).markSuccess(any(), any());
    }

    @Test
    void shouldMarkRetryableFailureWithoutDisabling() {
        stubSendPath(expiredItems(1));
        when(emailService.sendHtmlMailSync(anyString(), anyString(), anyString()))
                .thenReturn(EmailSendResult.SERVICE_ERROR);

        assertThat(dailyReportService.trySendDailyReport(user(), REPORT_DATE)).isFalse();

        verify(logRepository).markFailure(eq(USER_ID), eq(REPORT_DATE), anyString());
        verify(logRepository, never()).markPermanentFailure(any(), any(), any());
        verify(settingService, never()).disable(any());
    }

    @Test
    void shouldMarkFailureWhenTemplateRenderingThrows() {
        stubSendPath(expiredItems(1));
        when(templateEngine.process(eq("mail/daily-report"), any(Context.class)))
                .thenThrow(new IllegalStateException("template broken"));

        assertThat(dailyReportService.trySendDailyReport(user(), REPORT_DATE)).isFalse();

        verify(logRepository).markFailure(eq(USER_ID), eq(REPORT_DATE), anyString());
        verifyNoInteractions(emailService);
    }

    @Test
    void shouldSkipDispatchWhenEmailServiceDisabled() {
        when(emailService.isEmailEnabled()).thenReturn(false);

        assertThat(dailyReportService.dispatchDailyReports(REPORT_DATE)).isZero();

        verifyNoInteractions(sysUserRepository);
    }

    @Test
    void shouldRetryOnlyPendingCandidates() {
        when(emailService.isEmailEnabled()).thenReturn(true);
        SysDailyReportLog candidate = new SysDailyReportLog();
        candidate.setUserId(USER_ID);
        when(logRepository.findRetryCandidates(REPORT_DATE, 3)).thenReturn(List.of(candidate));
        when(sysUserRepository.findById(USER_ID)).thenReturn(Optional.of(user()));
        when(settingService.isEnabled(USER_ID)).thenReturn(false);

        assertThat(dailyReportService.retryDailyReports(REPORT_DATE)).isZero();

        verify(logRepository).findRetryCandidates(REPORT_DATE, 3);
        verify(emailService).isEmailEnabled();
        verify(emailService, never()).sendHtmlMailSync(anyString(), anyString(), anyString());
    }

    private void stubSendPath(List<BizFridgeItem> items) {
        when(settingService.isEnabled(USER_ID)).thenReturn(true);
        when(snapshotRepository.findByUser_IdAndSnapshotDate(USER_ID, REPORT_DATE.minusDays(1)))
                .thenReturn(Optional.of(snapshot(82, "A")));
        when(snapshotRepository.findByUser_IdAndSnapshotDate(USER_ID, REPORT_DATE.minusDays(2)))
                .thenReturn(Optional.of(snapshot(79, "B")));
        when(logRepository.claimAttempt(USER_ID, REPORT_DATE, 3)).thenReturn(1);
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridge()));
        when(itemRepository.findByFridgeIdsWithUnit(any())).thenReturn(items);
        lenient().when(templateEngine.process(eq("mail/daily-report"), any(Context.class)))
                .thenReturn(RENDERED_HTML);
        when(tokenProvider.generateToken(USER_ID)).thenReturn("token-abc");
    }

    private SysUser user() {
        return SysUser.builder().id(USER_ID).email(EMAIL).isDeleted(false).build();
    }

    private BizFridge fridge() {
        return BizFridge.builder().id(10L).fridgeName("厨房冰箱").status(true).isDeleted(false).build();
    }

    private List<BizFridgeItem> expiredItems(int count) {
        BizFridge fridge = fridge();
        BizItemUnit unit = BizItemUnit.builder().id(1L).unitName("盒").build();
        List<BizFridgeItem> items = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String name = i == 0 ? "一二三四五六七八九十一二三四五六七八九十甲" : "牛奶" + i;
            items.add(BizFridgeItem.builder()
                    .id((long) i)
                    .itemName(name)
                    .itemNum(new BigDecimal("2"))
                    .productionDate(REPORT_DATE.minusDays(10))
                    .shelfLifeDays(5)
                    .fridge(fridge)
                    .itemUnit(unit)
                    .build());
        }
        return items;
    }

    private BizDailyFreshnessSnapshot snapshot(int score, String grade) {
        BizDailyFreshnessSnapshot snapshot = new BizDailyFreshnessSnapshot();
        snapshot.setUserId(USER_ID);
        snapshot.setSnapshotDate(REPORT_DATE.minusDays(1));
        snapshot.setFreshnessScore(score);
        snapshot.setScoreGrade(grade);
        snapshot.setFridgeCount(2);
        snapshot.setItemCount(36);
        snapshot.setCapacityRateAvg(new BigDecimal("62.50"));
        snapshot.setFreshnessScoreFreshness(new BigDecimal("88.00"));
        snapshot.setFreshnessScoreTurnover(new BigDecimal("70.00"));
        snapshot.setFreshnessScoreExpired(new BigDecimal("90.00"));
        snapshot.setFreshnessScoreCapacity(new BigDecimal("60.00"));
        return snapshot;
    }

}
