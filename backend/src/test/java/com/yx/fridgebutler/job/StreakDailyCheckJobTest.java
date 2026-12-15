package com.yx.fridgebutler.job;

import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizUserStreak;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.repository.UserStreakRepository;
import com.yx.fridgebutler.service.BadgeService;
import com.yx.fridgebutler.service.ExpService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.service.StreakService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StreakDailyCheckJobTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Mock
    private SysUserRepository sysUserRepository;
    @Mock
    private BizFridgeRepository fridgeRepository;
    @Mock
    private BizFridgeItemRepository itemRepository;
    @Mock
    private StreakService streakService;
    @Mock
    private ExpService expService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private UserStreakRepository userStreakRepository;
    @Mock
    private BadgeService badgeService;
    @Mock
    private TransactionTemplate transactionTemplate;

    @InjectMocks
    private StreakDailyCheckJob job;

    @BeforeEach
    void setUp() {
        lenient().doAnswer(invocation -> {
            Consumer<TransactionStatus> callback = invocation.getArgument(0);
            callback.accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
    }

    @Test
    void shouldIncrementStreakGrantExpAndBadgeWhenNoExpiredItems() {
        LocalDate today = LocalDate.now(ZONE);
        SysUser user = SysUser.builder().id(1L).isDeleted(false).build();
        when(sysUserRepository.findAll(any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(user)));
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(1L, Sort.unsorted()))
                .thenReturn(List.of());
        BizUserStreak streakBefore = BizUserStreak.builder()
                .currentStreak(2).lastCheckDate(today.minusDays(1)).build();
        BizUserStreak streakAfter = BizUserStreak.builder()
                .currentStreak(3).lastCheckDate(today.minusDays(1)).build();
        when(streakService.getOrCreateUserStreak(1L)).thenReturn(streakBefore, streakAfter);

        job.dailyStreakCheck();

        verify(streakService).resetMonthlyProtectIfNeeded(streakBefore);
        verify(streakService).incrementStreak(1L);
        verify(expService).addExp(1L, ExpActionType.NO_EXPIRE);
        verify(expService).addExpBypassDailyCap(1L, ExpActionType.STREAK_BONUS, 9, null, "连续冰鲜 3 天加成");
        verify(badgeService).checkAndUnlock(1L, BadgeTriggerType.STREAK_CHECK, 3);
        assertThat(streakAfter.getLastCheckDate()).isEqualTo(today);
        verify(userStreakRepository).save(streakAfter);
        verify(transactionTemplate).executeWithoutResult(any());
    }

    @Test
    void shouldSkipUserAlreadyCheckedToday() {
        LocalDate today = LocalDate.now(ZONE);
        SysUser user = SysUser.builder().id(1L).isDeleted(false).build();
        when(sysUserRepository.findAll(any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(user)));
        BizUserStreak streak = BizUserStreak.builder()
                .currentStreak(2).lastCheckDate(today).build();
        when(streakService.getOrCreateUserStreak(1L)).thenReturn(streak);

        job.dailyStreakCheck();

        verify(streakService, never()).resetMonthlyProtectIfNeeded(any());
        verify(streakService, never()).incrementStreak(any());
        verify(expService, never()).addExp(any(), any());
        verify(userStreakRepository, never()).save(any());
    }

    @Test
    void shouldUseProtectWhenExpiredAndAutoProtectAvailable() {
        LocalDate today = LocalDate.now(ZONE);
        SysUser user = SysUser.builder().id(2L).isDeleted(false).build();
        when(sysUserRepository.findAll(any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(user)));
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(2L, Sort.unsorted()))
                .thenReturn(List.of(BizFridge.builder().id(20L).build()));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(20L))
                .thenReturn(List.of(BizFridgeItem.builder()
                        .productionDate(today.minusDays(10)).shelfLifeDays(5).build()));
        BizUserStreak before = BizUserStreak.builder()
                .currentStreak(5).lastCheckDate(today.minusDays(1))
                .autoProtectEnabled((byte) 1).protectCountRemaining(1).protectNotifyEnabled((byte) 1).build();
        BizUserStreak after = BizUserStreak.builder()
                .currentStreak(5).lastCheckDate(today.minusDays(1))
                .autoProtectEnabled((byte) 1).protectCountRemaining(0).protectNotifyEnabled((byte) 1).build();
        when(streakService.getOrCreateUserStreak(2L)).thenReturn(before, after);

        job.dailyStreakCheck();

        verify(streakService).useProtect(2L);
        verify(notificationService).createSystemNotification(
                2L,
                "🧊 冰鲜保护已使用",
                "你的冰鲜差点融化了！已使用 1 次保护次数重新冻住，本月剩余 0 次。记得及时清理冰箱哦~",
                "NONE");
        verify(streakService, never()).incrementStreak(any());
        assertThat(after.getLastCheckDate()).isEqualTo(today);
        verify(userStreakRepository).save(after);
    }

    @Test
    void shouldBreakStreakWhenExpiredAndProtectionUnavailable() {
        LocalDate today = LocalDate.now(ZONE);
        SysUser user = SysUser.builder().id(3L).isDeleted(false).build();
        when(sysUserRepository.findAll(any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(user)));
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(3L, Sort.unsorted()))
                .thenReturn(List.of(BizFridge.builder().id(30L).build()));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(30L))
                .thenReturn(List.of(BizFridgeItem.builder()
                        .productionDate(today.minusDays(10)).shelfLifeDays(5).build()));
        BizUserStreak before = BizUserStreak.builder()
                .currentStreak(4).lastCheckDate(today.minusDays(1))
                .autoProtectEnabled((byte) 0).protectCountRemaining(0).build();
        BizUserStreak after = BizUserStreak.builder()
                .currentStreak(0).lastCheckDate(today.minusDays(1)).build();
        when(streakService.getOrCreateUserStreak(3L)).thenReturn(before, after);

        job.dailyStreakCheck();

        verify(streakService).breakStreak(3L);
        verify(notificationService).createSystemNotification(
                3L,
                "🧊 冰鲜已融化",
                "冰鲜已融化，连续 4 天纪录中断。明天开始新的冰鲜之旅吧！",
                "NONE");
        verify(streakService, never()).useProtect(any());
        assertThat(after.getLastCheckDate()).isEqualTo(today);
        verify(userStreakRepository).save(after);
    }

    @Test
    void shouldContinueWithNextUserWhenProcessingThrows() {
        LocalDate today = LocalDate.now(ZONE);
        SysUser first = SysUser.builder().id(1L).isDeleted(false).build();
        SysUser second = SysUser.builder().id(2L).isDeleted(false).build();
        when(sysUserRepository.findAll(any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(first, second)));
        when(streakService.getOrCreateUserStreak(1L)).thenThrow(new RuntimeException("boom"));
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(2L, Sort.unsorted()))
                .thenReturn(List.of());
        BizUserStreak before2 = BizUserStreak.builder()
                .currentStreak(1).lastCheckDate(today.minusDays(1)).build();
        BizUserStreak after2 = BizUserStreak.builder()
                .currentStreak(2).lastCheckDate(today.minusDays(1)).build();
        when(streakService.getOrCreateUserStreak(2L)).thenReturn(before2, after2);

        job.dailyStreakCheck();

        verify(transactionTemplate, times(2)).executeWithoutResult(any());
        verify(streakService).incrementStreak(2L);
        verify(expService).addExp(2L, ExpActionType.NO_EXPIRE);
        verify(userStreakRepository).save(after2);
    }
}
