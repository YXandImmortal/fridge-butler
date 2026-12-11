package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeCapacityRate;
import com.yx.fridgebutler.entity.SysUser;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CapacityStatsServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final Long FRIDGE_ID = 20L;
    private static final String USERNAME = "capacity-tester";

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

    @Test
    void shouldReturnZeroWhenUserHasNoFridges() {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of());

        CapacityStatsVO result = capacityStatsService.getCapacityStats(null);

        assertThat(result.getAvgRate()).isZero();
        assertThat(result.getFridgeRates()).isEmpty();
        verifyNoInteractions(capacityRateRepository, deepSeekService, executor);
    }

    @Test
    void shouldUseFreshCacheWithoutCallingAi() {
        BizFridge fridge = fridge();
        BizFridgeCapacityRate cache = BizFridgeCapacityRate.builder()
                .rate(45).itemCount(2).totalCapacity(100)
                .lastCalculateTime(Instant.now()).build();
        cache.setFridgeId(FRIDGE_ID);
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge));
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID)))
                .thenReturn(List.of(cache));

        CapacityStatsVO result = capacityStatsService.getCapacityStats(FRIDGE_ID);

        assertThat(result.getAvgRate()).isEqualTo(45);
        assertThat(result.getFridgeRates().getFirst().getItemCount()).isEqualTo(2);
        verify(deepSeekService, never()).chat(anyString(), anyString());
        verify(executor, never()).execute(any(Runnable.class));
    }

    @Test
    void shouldCalculateFirstTimeUsageWithAiAndSaveCache() {
        BizFridge fridge = fridge();
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge));
        BizFridgeCapacityRate calculated = BizFridgeCapacityRate.builder()
                .rate(85).itemCount(0).totalCapacity(100)
                .lastCalculateTime(Instant.now()).build();
        calculated.setFridgeId(FRIDGE_ID);
        when(capacityRateRepository.findByFridge_IdIn(List.of(FRIDGE_ID)))
                .thenReturn(List.of(), List.of(calculated));
        when(capacityRateRepository.findByFridge_Id(FRIDGE_ID)).thenReturn(Optional.empty());
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(promptLoader.getPrompt(eq("capacity-estimate-system"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(anyString(), anyString())).thenReturn("约85%");

        CapacityStatsVO result = capacityStatsService.getCapacityStats(FRIDGE_ID);

        assertThat(result.getAvgRate()).isEqualTo(85);
        verify(capacityRateRepository).save(any(BizFridgeCapacityRate.class));
        verify(notificationService).createCapacityWarningIfAbsent(fridge, 85);
        verify(executor, never()).execute(any(Runnable.class));
    }

    private BizFridge fridge() {
        return BizFridge.builder()
                .id(FRIDGE_ID)
                .fridgeName("厨房冰箱")
                .totalCapacity(100)
                .isDeleted(false)
                .build();
    }
}
