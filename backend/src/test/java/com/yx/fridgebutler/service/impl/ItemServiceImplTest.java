package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.item.ItemBatchTakeOutRequest;
import com.yx.fridgebutler.dto.item.ItemCreateRequest;
import com.yx.fridgebutler.dto.item.ItemTakeOutRequest;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizItemAddRecord;
import com.yx.fridgebutler.entity.BizItemCategory;
import com.yx.fridgebutler.entity.BizItemTakeOutRecord;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.BizItemAddRecordRepository;
import com.yx.fridgebutler.repository.BizItemCategoryRepository;
import com.yx.fridgebutler.repository.BizItemChangeRecordRepository;
import com.yx.fridgebutler.repository.BizItemTakeOutRecordRepository;
import com.yx.fridgebutler.repository.BizItemUnitRepository;
import com.yx.fridgebutler.repository.BizUnitTypeRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AchievementSettlementService;
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.gamification.ExpActionRequest;
import com.yx.fridgebutler.vo.item.ExpiringSummaryVO;
import com.yx.fridgebutler.vo.item.ItemCreateVO;
import com.yx.fridgebutler.vo.item.ItemTakeOutResultVO;
import com.yx.fridgebutler.vo.item.TakeOutDailyStatisticsVO;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ItemServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final Long FRIDGE_ID = 20L;
    private static final String USERNAME = "item-tester";

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private BizFridgeItemRepository itemRepository;

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private BizItemCategoryRepository categoryRepository;

    @Mock
    private BizItemUnitRepository unitRepository;

    @Mock
    private BizUnitTypeRepository unitTypeRepository;

    @Mock
    private BizItemTakeOutRecordRepository takeOutRecordRepository;

    @Mock
    private BizItemAddRecordRepository addRecordRepository;

    @Mock
    private BizItemChangeRecordRepository changeRecordRepository;

    @Mock
    private AchievementSettlementService achievementSettlementService;

    @InjectMocks
    private ItemServiceImpl itemService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(USERNAME, null, List.of()));
        SysUser user = SysUser.builder().id(USER_ID).username(USERNAME).build();
        lenient().when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(user));
        lenient().when(userRepository.getReferenceById(USER_ID)).thenReturn(user);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldCreateItemWithAddRecordAndRewards() {
        LocalDate today = LocalDate.now();
        ItemCreateRequest request = new ItemCreateRequest(
                FRIDGE_ID, "牛奶", 5L, today, today, 10, 3L,
                new BigDecimal("2"), "备注", "冷藏室");
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(BizFridge.builder().id(FRIDGE_ID).build()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
                BizItemCategory.builder().id(3L).isDeleted(false).build()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(itemRepository.save(any(BizFridgeItem.class))).thenAnswer(invocation -> {
            BizFridgeItem saved = invocation.getArgument(0);
            saved.setId(100L);
            return saved;
        });
        when(achievementSettlementService.settle(
                USER_ID, ExpActionType.ADD_ITEM, BadgeTriggerType.ADD_ITEM, null))
                .thenReturn(AchievementSettlementResult.builder()
                        .expGained(3).dailyExpToday(3).dailyExpLimit(150)
                        .currentLevel(1).badgesUnlocked(List.of()).build());

        ItemCreateVO result = itemService.createItem(request);

        assertThat(result.getItemId()).isEqualTo(100L);
        assertThat(result.getExpGained()).isEqualTo(3);
        ArgumentCaptor<BizItemAddRecord> captor = ArgumentCaptor.forClass(BizItemAddRecord.class);
        verify(addRecordRepository).save(captor.capture());
        assertThat(captor.getValue().getItemName()).isEqualTo("牛奶");
        assertThat(captor.getValue().getAddNum()).isEqualByComparingTo("2");
        assertThat(captor.getValue().getRemainingNum()).isEqualByComparingTo("2");
        assertThat(captor.getValue().getUnitName()).isEqualTo("盒");
        assertThat(captor.getValue().getOperatorId()).isEqualTo(USER_ID);
    }

    @Test
    void shouldTakeOutPartOfItemAndSaveRemainingRecord() {
        BizFridgeItem item = item(100L, "牛奶", "2", null, null);
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(BizFridge.builder().id(FRIDGE_ID).build()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(
                eq(USER_ID), any(), any())).thenReturn(0L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(
                eq(USER_ID), any(), any())).thenReturn(0L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(AchievementSettlementResult.builder()
                        .expGained(2).badgesUnlocked(List.of()).build());

        ItemTakeOutResultVO result = itemService.takeOutItem(
                new ItemTakeOutRequest(100L, BigDecimal.ONE));

        assertThat(result.getExpGained()).isEqualTo(2);
        assertThat(item.getItemNum()).isEqualByComparingTo("1");
        assertThat(item.getIsDeleted()).isFalse();
        ArgumentCaptor<BizItemTakeOutRecord> captor = ArgumentCaptor.forClass(BizItemTakeOutRecord.class);
        verify(takeOutRecordRepository).save(captor.capture());
        assertThat(captor.getValue().getTakeOutNum()).isEqualByComparingTo("1");
        assertThat(captor.getValue().getRemainingNum()).isEqualByComparingTo("1");
        ArgumentCaptor<List<com.yx.fridgebutler.vo.gamification.BadgeTriggerRequest>> triggersCaptor = ArgumentCaptor.captor();
        verify(achievementSettlementService).settle(eq(USER_ID), anyList(), triggersCaptor.capture());
        assertThat(triggersCaptor.getValue()).hasSize(1);
        assertThat(triggersCaptor.getValue().getFirst().triggerType())
                .isEqualTo(BadgeTriggerType.TAKE_OUT_ITEM);
    }

    @Test
    void shouldBatchTakeOutAndCountExpiringItems() {
        LocalDate today = LocalDate.now();
        BizFridgeItem fresh = item(1L, "牛奶", "5", today, 10);
        BizFridgeItem expiring = item(2L, "临期酸奶", "2", today.minusDays(4), 5);
        when(itemRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(fresh, expiring));
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), eq(Sort.unsorted())))
                .thenReturn(List.of(BizFridge.builder().id(FRIDGE_ID).build()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(
                eq(USER_ID), any(), any())).thenReturn(0L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(
                eq(USER_ID), any(), any())).thenReturn(0L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(AchievementSettlementResult.builder()
                        .expGained(10).badgesUnlocked(List.of()).build());
        ItemBatchTakeOutRequest request = new ItemBatchTakeOutRequest();
        request.setItems(List.of(
                new ItemTakeOutRequest(1L, BigDecimal.ONE),
                new ItemTakeOutRequest(2L, new BigDecimal("2"))
        ));

        ItemTakeOutResultVO result = itemService.batchTakeOutItem(request);

        assertThat(result.getExpGained()).isEqualTo(10);
        assertThat(fresh.getItemNum()).isEqualByComparingTo("4");
        assertThat(fresh.getIsDeleted()).isFalse();
        assertThat(expiring.getItemNum()).isZero();
        assertThat(expiring.getIsDeleted()).isTrue();
        verify(itemRepository).saveAll(argThat(items -> StreamSupport.stream(items.spliterator(), false).count() == 2));
        verify(takeOutRecordRepository).saveAll(argThat(records -> StreamSupport.stream(records.spliterator(), false).count() == 2));
        ArgumentCaptor<List<ExpActionRequest>> actionsCaptor = ArgumentCaptor.captor();
        ArgumentCaptor<List<com.yx.fridgebutler.vo.gamification.BadgeTriggerRequest>> triggersCaptor = ArgumentCaptor.captor();
        verify(achievementSettlementService).settle(eq(USER_ID), actionsCaptor.capture(), triggersCaptor.capture());
        assertThat(actionsCaptor.getValue()).hasSize(1);
        assertThat(actionsCaptor.getValue().getFirst().actionType()).isEqualTo(ExpActionType.CONSUME_EXPIRING);
        assertThat(triggersCaptor.getValue()).anyMatch(trigger ->
                trigger.triggerType() == BadgeTriggerType.TAKE_OUT_EXPIRING
                && trigger.context().equals(java.util.Map.of("count", 1)));
    }

    @Test
    void shouldSummarizeExpiredAndExpiringItems() {
        LocalDate today = LocalDate.now();
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), eq(Sort.unsorted())))
                .thenReturn(List.of(BizFridge.builder().id(FRIDGE_ID).build()));
        when(itemRepository.findExpiringCandidates(List.of(FRIDGE_ID))).thenReturn(List.of(
                item(1L, "已过期", "1", today.minusDays(10), 5),
                item(2L, "临期", "1", today.minusDays(5), 6),
                item(3L, "新鲜", "1", today, 10)
        ));

        ExpiringSummaryVO result = itemService.getExpiringSummary();

        assertThat(result.getExpiredCount()).isEqualTo(1);
        assertThat(result.getExpiringCount()).isEqualTo(1);
        assertThat(result.getTotalExpiring()).isEqualTo(2);
    }

    @Test
    void shouldReturnThirtyDayTakeOutStatisticsWithZeroFill() {
        LocalDate today = LocalDate.now();
        when(takeOutRecordRepository.countDailyByOperator_IdAndTimeRange(
                eq(USER_ID), eq(FRIDGE_ID), any(Instant.class))).thenReturn(List.<Object[]>of(
                new Object[]{today.minusDays(1).toString(), 1L},
                new Object[]{today.toString(), 2L}
        ));

        List<TakeOutDailyStatisticsVO> result = itemService.getRecent30DaysTakeOutStatistics(FRIDGE_ID);

        assertThat(result).hasSize(30);
        assertThat(result.getFirst().getCount()).isZero();
        assertThat(result.get(result.size() - 2).getCount()).isEqualTo(1L);
        assertThat(result.getLast().getCount()).isEqualTo(2L);
    }

    private BizFridgeItem item(Long id, String name, String itemNum, LocalDate productionDate, Integer shelfLifeDays) {
        BizFridgeItem item = BizFridgeItem.builder()
                .id(id)
                .itemName(name)
                .itemNum(new BigDecimal(itemNum))
                .productionDate(productionDate)
                .shelfLifeDays(shelfLifeDays)
                .isDeleted(false)
                .build();
        item.setFridgeId(FRIDGE_ID);
        item.setItemUnitId(5L);
        return item;
    }

    private BizItemUnit unit() {
        return BizItemUnit.builder().id(5L).unitName("盒").isDeleted(false).build();
    }
}
