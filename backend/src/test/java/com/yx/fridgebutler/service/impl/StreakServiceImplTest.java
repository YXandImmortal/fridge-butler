package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizUserStreak;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.UserStreakRepository;
import com.yx.fridgebutler.vo.gamification.StreakInfoVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StreakServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter MONTH_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");

    @Mock
    private UserStreakRepository userStreakRepository;

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private BizFridgeItemRepository itemRepository;

    @InjectMocks
    private StreakServiceImpl streakService;

    @Test
    void shouldCreateDefaultStreak() {
        when(userStreakRepository.findByUser_Id(USER_ID)).thenReturn(Optional.empty());
        when(userStreakRepository.save(any(BizUserStreak.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        BizUserStreak result = streakService.getOrCreateUserStreak(USER_ID);

        assertThat(result.getUserId()).isEqualTo(USER_ID);
        assertThat(result.getCurrentStreak()).isZero();
        assertThat(result.getMaxStreak()).isZero();
        assertThat(result.getProtectCountRemaining()).isEqualTo(2);
        assertThat(result.getProtectCountTotal()).isEqualTo(2);
        assertThat(result.getProtectCountUsed()).isZero();
        assertThat(result.getProtectResetMonth()).isEqualTo(currentMonth());
        assertThat(result.getAutoProtectEnabled()).isEqualTo((byte) 1);
        assertThat(result.getProtectNotifyEnabled()).isEqualTo((byte) 1);
        verify(userStreakRepository).save(result);
    }

    @Test
    void shouldResetMonthOnceAndPreserveExtraProtections() {
        BizUserStreak streak = streak(3, 4);
        streak.setProtectCountUsed(1);
        streak.setProtectResetMonth(previousMonth());
        when(userStreakRepository.save(streak)).thenReturn(streak);

        streakService.resetMonthlyProtectIfNeeded(streak);
        streakService.resetMonthlyProtectIfNeeded(streak);

        assertThat(streak.getProtectCountRemaining()).isEqualTo(3);
        assertThat(streak.getProtectCountTotal()).isEqualTo(4);
        assertThat(streak.getProtectCountUsed()).isZero();
        assertThat(streak.getProtectResetMonth()).isEqualTo(currentMonth());
        verify(userStreakRepository, times(1)).save(streak);
    }

    @Test
    void shouldRestoreTwoProtectionsWhenRemainingBelowTwo() {
        BizUserStreak streak = streak(1, 2);
        streak.setProtectCountUsed(1);
        streak.setProtectResetMonth(previousMonth());

        streakService.resetMonthlyProtectIfNeeded(streak);

        assertThat(streak.getProtectCountRemaining()).isEqualTo(2);
        assertThat(streak.getProtectCountTotal()).isEqualTo(2);
        assertThat(streak.getProtectCountUsed()).isZero();
        assertThat(streak.getProtectResetMonth()).isEqualTo(currentMonth());
        verify(userStreakRepository).save(streak);
    }

    @Test
    void shouldConsumeProtectionOnlyWhenAvailable() {
        BizUserStreak streak = streak(1, 2);
        when(userStreakRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(streak));

        boolean first = streakService.useProtect(USER_ID);
        boolean second = streakService.useProtect(USER_ID);

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        assertThat(streak.getProtectCountRemaining()).isZero();
        assertThat(streak.getProtectCountUsed()).isEqualTo(1);
        verify(userStreakRepository, times(1)).save(streak);
    }

    @Test
    void shouldIncrementThenBreakStreakWhilePreservingMaximum() {
        BizUserStreak streak = streak(2, 2);
        streak.setCurrentStreak(3);
        streak.setMaxStreak(3);
        when(userStreakRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(streak));

        streakService.incrementStreak(USER_ID);
        assertThat(streak.getCurrentStreak()).isEqualTo(4);
        assertThat(streak.getMaxStreak()).isEqualTo(4);
        assertThat(streak.getLastCheckResult()).isEqualTo((byte) 1);
        assertThat(streak.getLastCheckDate()).isEqualTo(LocalDate.now(ZONE));

        streakService.breakStreak(USER_ID);
        assertThat(streak.getCurrentStreak()).isZero();
        assertThat(streak.getMaxStreak()).isEqualTo(4);
        assertThat(streak.getLastCheckResult()).isZero();
        verify(userStreakRepository, times(2)).save(streak);
    }

    @Test
    void shouldUseCachedCheckResultForTodayWarning() {
        BizUserStreak streak = streak(2, 2);
        streak.setCurrentStreak(5);
        streak.setMaxStreak(8);
        streak.setLastCheckDate(LocalDate.now(ZONE));
        streak.setLastCheckResult((byte) 0);
        when(userStreakRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(streak));

        StreakInfoVO result = streakService.getStreakInfo(USER_ID);

        assertThat(result.getCurrentStreak()).isEqualTo(5);
        assertThat(result.getMaxStreak()).isEqualTo(8);
        assertThat(result.getProtectRemaining()).isEqualTo(2);
        assertThat(result.isMeltWarning()).isTrue();
        assertThat(result.isProtectAutoEnabled()).isTrue();
        verifyNoInteractions(fridgeRepository, itemRepository);
    }

    @Test
    void shouldDetectExpiredItemsWhenTodayHasNoCheckResult() {
        BizUserStreak streak = streak(2, 2);
        streak.setLastCheckDate(null);
        when(userStreakRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(streak));
        BizFridge fridge = BizFridge.builder().id(20L).build();
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), eq(Sort.unsorted())))
                .thenReturn(List.of(fridge));
        LocalDate today = LocalDate.now(ZONE);
        BizFridgeItem expired = BizFridgeItem.builder()
                .productionDate(today.minusDays(10))
                .shelfLifeDays(5)
                .build();
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(20L)).thenReturn(List.of(expired));

        StreakInfoVO result = streakService.getStreakInfo(USER_ID);

        assertThat(result.isMeltWarning()).isTrue();
    }

    private BizUserStreak streak(int remaining, int total) {
        BizUserStreak streak = BizUserStreak.builder()
                .currentStreak(0)
                .maxStreak(0)
                .protectCountRemaining(remaining)
                .protectCountTotal(total)
                .protectCountUsed(0)
                .protectResetMonth(currentMonth())
                .autoProtectEnabled((byte) 1)
                .protectNotifyEnabled((byte) 1)
                .lastCheckResult((byte) 0)
                .build();
        streak.setUserId(USER_ID);
        return streak;
    }

    private String currentMonth() {
        return LocalDate.now(ZONE).format(MONTH_FORMATTER);
    }

    private String previousMonth() {
        return LocalDate.now(ZONE).minusMonths(1).format(MONTH_FORMATTER);
    }
}
