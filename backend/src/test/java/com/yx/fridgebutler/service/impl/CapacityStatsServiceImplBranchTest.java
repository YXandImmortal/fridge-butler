package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeCapacityRate;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizFridgeType;
import com.yx.fridgebutler.entity.BizItemCategory;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.BizFridgeCapacityRateRepository;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.BizFridgeTypeRepository;
import com.yx.fridgebutler.repository.BizItemAddRecordRepository;
import com.yx.fridgebutler.repository.BizItemCategoryRepository;
import com.yx.fridgebutler.repository.BizItemChangeRecordRepository;
import com.yx.fridgebutler.repository.BizItemTakeOutRecordRepository;
import com.yx.fridgebutler.repository.BizItemUnitRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.DeepSeekService;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.vo.fridge.CapacityStatsVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 容量利用率统计业务分支测试。
 * <p>重点覆盖缓存过期判定、异步刷新、重算触发条件、AI 失败降级、占用率解析与 Prompt 构造。</p>
 */
@ExtendWith(MockitoExtension.class)
class CapacityStatsServiceImplBranchTest {

    private static final Long USER_ID = 7L;
    private static final Long FRIDGE_ID = 20L;
    private static final Long OTHER_FRIDGE_ID = 21L;
    private static final String USERNAME = "capacity-branch-tester";
    private static final Instant TWO_HOURS_AGO = Instant.now().minus(2, ChronoUnit.HOURS);

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private BizFridgeItemRepository itemRepository;

    @Mock
    private BizFridgeCapacityRateRepository capacityRateRepository;

    @Mock
    private BizItemCategoryRepository categoryRepository;

    @Mock
    private BizItemUnitRepository unitRepository;

    @Mock
    private BizItemAddRecordRepository addRecordRepository;

    @Mock
    private BizItemTakeOutRecordRepository takeOutRecordRepository;

    @Mock
    private BizItemChangeRecordRepository changeRecordRepository;

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private BizFridgeTypeRepository fridgeTypeRepository;

    @Mock
    private DeepSeekService deepSeekService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private PromptTemplateLoader promptLoader;

    @Mock
    private Executor executor;

    @InjectMocks
    private CapacityStatsServiceImpl capacityStatsService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(USERNAME, null, List.of()));
        lenient().when(userRepository.findByUsername(USERNAME))
                .thenReturn(Optional.of(SysUser.builder().id(USER_ID).username(USERNAME).build()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ======================== 归属校验与聚合 ========================

    @Test
    void shouldRejectWhenFridgeNotOwned() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> capacityStatsService.getCapacityStats(FRIDGE_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.fridgeNotFound().getMessage());
        verifyNoInteractions(capacityRateRepository, deepSeekService, executor);
    }

    @Test
    void shouldAverageRatesAcrossAllUserFridges() {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(
                        fridge(FRIDGE_ID, "厨房冰箱", 100, null, null),
                        fridge(OTHER_FRIDGE_ID, "客厅冰箱", 200, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID, OTHER_FRIDGE_ID)))
                .thenReturn(List.of(
                        cache(FRIDGE_ID, 45, 2, 100, null, Instant.now()),
                        cache(OTHER_FRIDGE_ID, 66, 3, 200, null, Instant.now())));

        CapacityStatsVO result = capacityStatsService.getCapacityStats(null);

        assertThat(result.getFridgeRates()).hasSize(2);
        assertThat(result.getAvgRate()).isEqualTo(56);
        assertThat(result.getFridgeRates().getFirst().getFridgeName()).isEqualTo("厨房冰箱");
        assertThat(result.getFridgeRates().getLast().getTotalCapacity()).isEqualTo(200);
        verifyNoInteractions(deepSeekService, executor);
    }

    @Test
    void shouldReturnZeroRateWhenSyncCalculationFails() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of());
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.empty());
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID))
                .thenThrow(new IllegalStateException("db down"));

        CapacityStatsVO result = capacityStatsService.getCapacityStats(FRIDGE_ID);

        assertThat(result.getAvgRate()).isZero();
        assertThat(result.getFridgeRates().getFirst().getRate()).isZero();
        assertThat(result.getFridgeRates().getFirst().getItemCount()).isZero();
        verify(executor, never()).execute(any(Runnable.class));
        verifyNoInteractions(deepSeekService);
    }

    // ======================== 缓存过期与异步刷新 ========================

    @Test
    void shouldExtendCacheTimeWhenDataUnchanged() {
        BizFridgeCapacityRate cache = cache(FRIDGE_ID, 45, 2, 100, null, TWO_HOURS_AGO);
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of(cache));
        when(addRecordRepository.existsByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(false);
        when(takeOutRecordRepository.existsByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(false);
        when(changeRecordRepository.existsByFridge_IdAndCreateTimeAfterAndChangeType(
                eq(FRIDGE_ID), any(Instant.class), eq("UPDATE_NUM"))).thenReturn(false);

        CapacityStatsVO result = capacityStatsService.getCapacityStats(FRIDGE_ID);

        assertThat(result.getAvgRate()).isEqualTo(45);
        assertThat(cache.getLastCalculateTime()).isAfter(Instant.now().minus(1, ChronoUnit.HOURS));
        verify(capacityRateRepository).save(cache);
        verifyNoInteractions(deepSeekService, executor);
    }

    @Test
    void shouldScheduleAsyncRecalculationWhenAddRecordExists() {
        BizFridgeCapacityRate cache = cache(FRIDGE_ID, 45, 2, 100, null, TWO_HOURS_AGO);
        runAsyncInline();
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of(cache));
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.of(cache));
        when(addRecordRepository.existsByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(true);
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("42");

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        assertThat(cache.getRate()).isEqualTo(42);
        assertThat(cache.getItemCount()).isZero();
        verify(deepSeekService).chat(anyString(), anyString());
        verify(capacityRateRepository).save(cache);
        verify(notificationService).clearCapacityWarning(FRIDGE_ID);
    }

    @Test
    void shouldSkipExpiredRefreshWhenAnotherFridgeHasRecentCache() {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(
                        fridge(FRIDGE_ID, "厨房冰箱", 100, null, null),
                        fridge(OTHER_FRIDGE_ID, "客厅冰箱", 200, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID, OTHER_FRIDGE_ID)))
                .thenReturn(List.of(
                        cache(FRIDGE_ID, 45, 2, 100, null, Instant.now()),
                        cache(OTHER_FRIDGE_ID, 66, 3, 200, null, TWO_HOURS_AGO)));

        CapacityStatsVO result = capacityStatsService.getCapacityStats(null);

        assertThat(result.getAvgRate()).isEqualTo(56);
        verifyNoInteractions(deepSeekService, executor, addRecordRepository,
                takeOutRecordRepository, changeRecordRepository);
    }

    @Test
    void shouldRecalculateWhenTotalCapacityChanged() {
        BizFridgeCapacityRate cache = cache(FRIDGE_ID, 45, 2, 100, null, TWO_HOURS_AGO);
        runAsyncInline();
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 200, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of(cache));
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.of(cache));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("30");

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        assertThat(cache.getRate()).isEqualTo(30);
        assertThat(cache.getTotalCapacity()).isEqualTo(200);
        verify(deepSeekService).chat(anyString(), anyString());
        verifyNoInteractions(addRecordRepository, takeOutRecordRepository, changeRecordRepository);
    }

    @Test
    void shouldRecalculateWhenFridgeTypeChanged() {
        BizFridgeCapacityRate cache = cache(FRIDGE_ID, 45, 2, 100, null, TWO_HOURS_AGO);
        runAsyncInline();
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, 5L, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of(cache));
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.of(cache));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(fridgeTypeRepository.findByIdAndIsDeletedFalse(5L))
                .thenReturn(Optional.of(BizFridgeType.builder().id(5L).typeName("双门").build()));
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("35");

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        assertThat(cache.getRate()).isEqualTo(35);
        assertThat(cache.getFridgeTypeId()).isEqualTo(5L);
        verify(deepSeekService).chat(anyString(), anyString());
    }

    @Test
    void shouldRecalculateWhenTakeOutRecordExists() {
        BizFridgeCapacityRate cache = cache(FRIDGE_ID, 45, 2, 100, null, TWO_HOURS_AGO);
        runAsyncInline();
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of(cache));
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.of(cache));
        when(addRecordRepository.existsByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(false);
        when(takeOutRecordRepository.existsByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(true);
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("20");

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        assertThat(cache.getRate()).isEqualTo(20);
        verify(deepSeekService).chat(anyString(), anyString());
        verifyNoInteractions(changeRecordRepository);
    }

    @Test
    void shouldRecalculateWhenNumChangeRecordExists() {
        BizFridgeCapacityRate cache = cache(FRIDGE_ID, 45, 2, 100, null, TWO_HOURS_AGO);
        runAsyncInline();
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of(cache));
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.of(cache));
        when(addRecordRepository.existsByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(false);
        when(takeOutRecordRepository.existsByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(false);
        when(changeRecordRepository.existsByFridge_IdAndCreateTimeAfterAndChangeType(
                eq(FRIDGE_ID), any(Instant.class), eq("UPDATE_NUM"))).thenReturn(true);
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("25");

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        assertThat(cache.getRate()).isEqualTo(25);
        verify(deepSeekService).chat(anyString(), anyString());
    }

    @Test
    void shouldSkipAiWhenDataSettlesBeforeAsyncCalculation() {
        BizFridgeCapacityRate cache = cache(FRIDGE_ID, 45, 2, 100, null, TWO_HOURS_AGO);
        runAsyncInline();
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of(cache));
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.of(cache));
        when(addRecordRepository.existsByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(true, false);

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        verify(capacityRateRepository).save(cache);
        verifyNoInteractions(deepSeekService, promptLoader, itemRepository);
    }

    // ======================== 首次计算与降级 ========================

    @Test
    void shouldSaveZeroRateWhenTotalCapacityNotConfigured() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", null, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of());
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.empty());
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of(
                item(1L, "牛奶", new BigDecimal("2"), null, null),
                item(2L, "鸡蛋", new BigDecimal("10"), null, null)));

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        ArgumentCaptor<BizFridgeCapacityRate> captor = ArgumentCaptor.forClass(BizFridgeCapacityRate.class);
        verify(capacityRateRepository).save(captor.capture());
        assertThat(captor.getValue().getRate()).isZero();
        assertThat(captor.getValue().getItemCount()).isEqualTo(2);
        assertThat(captor.getValue().getTotalCapacity()).isNull();
        verify(notificationService).clearCapacityWarning(FRIDGE_ID);
        verifyNoInteractions(deepSeekService, promptLoader);
    }

    @Test
    void shouldFallbackToZeroWhenAiFailsWithoutOldCache() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of());
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.empty());
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenThrow(new RuntimeException("ai down"));

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        ArgumentCaptor<BizFridgeCapacityRate> captor = ArgumentCaptor.forClass(BizFridgeCapacityRate.class);
        verify(capacityRateRepository).save(captor.capture());
        assertThat(captor.getValue().getRate()).isZero();
        verify(notificationService).clearCapacityWarning(FRIDGE_ID);
    }

    @Test
    void shouldKeepOldCacheWhenAiFailsWithExistingCache() {
        BizFridgeCapacityRate old = cache(FRIDGE_ID, 45, 2, 100, null, TWO_HOURS_AGO);
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID)))
                .thenReturn(List.of(), List.of(old));
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID))
                .thenReturn(Optional.empty(), Optional.of(old));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenThrow(new RuntimeException("ai down"));

        CapacityStatsVO result = capacityStatsService.getCapacityStats(FRIDGE_ID);

        assertThat(result.getAvgRate()).isEqualTo(45);
        assertThat(old.getRate()).isEqualTo(45);
        verify(capacityRateRepository, never()).save(any(BizFridgeCapacityRate.class));
        verifyNoInteractions(notificationService);
    }

    // ======================== 占用率解析 ========================

    @Test
    void shouldClampRateToHundredWhenAiExceedsRange() {
        BizFridge fridge = fridge(FRIDGE_ID, "厨房冰箱", 100, null, null);
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of());
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.empty());
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("约120%");

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        ArgumentCaptor<BizFridgeCapacityRate> captor = ArgumentCaptor.forClass(BizFridgeCapacityRate.class);
        verify(capacityRateRepository).save(captor.capture());
        assertThat(captor.getValue().getRate()).isEqualTo(100);
        verify(notificationService).createCapacityWarningIfAbsent(fridge, 100);
    }

    @Test
    void shouldReturnZeroWhenAiResponseHasNoDigits() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of());
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.empty());
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("无法估算");

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        ArgumentCaptor<BizFridgeCapacityRate> captor = ArgumentCaptor.forClass(BizFridgeCapacityRate.class);
        verify(capacityRateRepository).save(captor.capture());
        assertThat(captor.getValue().getRate()).isZero();
        verify(notificationService).clearCapacityWarning(FRIDGE_ID);
    }

    @Test
    void shouldReturnZeroWhenAiResponseIsBlank() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of());
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.empty());
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("   ");

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        ArgumentCaptor<BizFridgeCapacityRate> captor = ArgumentCaptor.forClass(BizFridgeCapacityRate.class);
        verify(capacityRateRepository).save(captor.capture());
        assertThat(captor.getValue().getRate()).isZero();
    }

    @Test
    void shouldReturnZeroWhenAiNumberOverflowsInteger() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, null, null)));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of());
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.empty());
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("99999999999999");

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        ArgumentCaptor<BizFridgeCapacityRate> captor = ArgumentCaptor.forClass(BizFridgeCapacityRate.class);
        verify(capacityRateRepository).save(captor.capture());
        assertThat(captor.getValue().getRate()).isZero();
    }

    // ======================== Prompt 构造 ========================

    @Test
    void shouldBuildPromptWithFridgeTypeRemarkAndItemDetails() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, 5L, "常备饮料")));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of());
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.empty());
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of(
                item(1L, "牛奶", new BigDecimal("2.00"), 3L, 5L),
                item(2L, "鸡蛋", new BigDecimal("10"), null, null)));
        when(categoryRepository.findAllById(any())).thenReturn(List.of(
                BizItemCategory.builder().id(3L).categoryName("乳制品").build()));
        when(unitRepository.findAllById(any())).thenReturn(List.of(
                BizItemUnit.builder().id(5L).unitName("盒").build()));
        when(fridgeTypeRepository.findByIdAndIsDeletedFalse(5L))
                .thenReturn(Optional.of(BizFridgeType.builder().id(5L).typeName("双门").build()));
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("55");

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(deepSeekService).chat(anyString(), promptCaptor.capture());
        String prompt = promptCaptor.getValue();
        assertThat(prompt).contains(
                "冰箱类型：双门",
                "冰箱总容积：100 升",
                "冰箱名称：厨房冰箱",
                "冰箱备注（仅供参考）：常备饮料",
                "物品名称：牛奶",
                "分类：乳制品",
                "数量：2 盒",
                "物品名称：鸡蛋",
                "数量：10");
    }

    @Test
    void shouldBuildPromptWithoutReferencesWhenItemsHaveNoCategoryOrUnit() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID, "厨房冰箱", 100, null, "   ")));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID))).thenReturn(List.of());
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.empty());
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of(
                item(1L, "牛奶", null, null, null)));
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("10");

        capacityStatsService.getCapacityStats(FRIDGE_ID);

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(deepSeekService).chat(anyString(), promptCaptor.capture());
        String prompt = promptCaptor.getValue();
        assertThat(prompt).contains("物品名称：牛奶", "数量：0");
        assertThat(prompt).doesNotContain("分类：", "冰箱备注");
        verifyNoInteractions(categoryRepository, unitRepository, fridgeTypeRepository);
    }

    // ======================== 认证守卫 ========================

    @Test
    void shouldRejectWhenAuthenticationMissing() {
        SecurityContextHolder.clearContext();

        assertThatThrownBy(() -> capacityStatsService.getCapacityStats(FRIDGE_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.authFailed().getMessage());
        verifyNoInteractions(fridgeRepository, capacityRateRepository);
    }

    // ======================== 测试夹具 ========================

    private void runAsyncInline() {
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return null;
        }).when(executor).execute(any(Runnable.class));
    }

    private BizFridge fridge(Long id, String name, Integer totalCapacity, Long fridgeTypeId, String remark) {
        BizFridge fridge = BizFridge.builder()
                .id(id)
                .fridgeName(name)
                .totalCapacity(totalCapacity)
                .remark(remark)
                .isDeleted(false)
                .build();
        fridge.setFridgeTypeId(fridgeTypeId);
        return fridge;
    }

    private BizFridgeCapacityRate cache(Long fridgeId, int rate, int itemCount,
                                        Integer totalCapacity, Long fridgeTypeId, Instant lastCalculateTime) {
        BizFridgeCapacityRate cache = BizFridgeCapacityRate.builder()
                .rate(rate)
                .itemCount(itemCount)
                .totalCapacity(totalCapacity)
                .fridgeTypeId(fridgeTypeId)
                .lastCalculateTime(lastCalculateTime)
                .createTime(lastCalculateTime)
                .updateTime(lastCalculateTime)
                .isDeleted((byte) 0)
                .build();
        cache.setFridgeId(fridgeId);
        return cache;
    }

    private BizFridgeItem item(Long id, String name, BigDecimal itemNum, Long categoryId, Long unitId) {
        BizFridgeItem item = BizFridgeItem.builder()
                .id(id)
                .itemName(name)
                .itemNum(itemNum)
                .isDeleted(false)
                .build();
        item.setFridgeId(FRIDGE_ID);
        item.setCategoryId(categoryId);
        item.setItemUnitId(unitId);
        return item;
    }
}
