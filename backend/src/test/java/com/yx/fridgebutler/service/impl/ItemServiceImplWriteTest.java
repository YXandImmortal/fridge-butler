package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.item.ItemBatchTakeOutRequest;
import com.yx.fridgebutler.dto.item.ItemCreateRequest;
import com.yx.fridgebutler.dto.item.ItemTakeOutRequest;
import com.yx.fridgebutler.dto.item.ItemUpdateRequest;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizItemAddRecord;
import com.yx.fridgebutler.entity.BizItemCategory;
import com.yx.fridgebutler.entity.BizItemChangeRecord;
import com.yx.fridgebutler.entity.BizItemTakeOutRecord;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.exception.BusinessException;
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
import com.yx.fridgebutler.vo.gamification.BadgeTriggerRequest;
import com.yx.fridgebutler.vo.gamification.ExpActionRequest;
import com.yx.fridgebutler.vo.item.ItemCreateVO;
import com.yx.fridgebutler.vo.item.ItemTakeOutResultVO;
import com.yx.fridgebutler.vo.item.ItemUpdateResultVO;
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
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 物品写操作（新增、更新、删除、取出、批量取出）的业务分支测试。
 * <p>重点覆盖权限与存在性校验、变更记录生成、临期判定与整理冰箱奖励阈值。</p>
 */
@ExtendWith(MockitoExtension.class)
class ItemServiceImplWriteTest {

    private static final Long USER_ID = 7L;
    private static final Long FRIDGE_ID = 20L;
    private static final String USERNAME = "item-write-tester";
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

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
        lenient().when(itemRepository.getReferenceById(anyLong()))
                .thenReturn(BizFridgeItem.builder().id(100L).build());
        lenient().when(fridgeRepository.getReferenceById(anyLong()))
                .thenReturn(BizFridge.builder().id(FRIDGE_ID).build());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ======================== 新增物品 ========================

    @Test
    void shouldCreateItemWithoutCategoryAndUnit() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(itemRepository.save(any(BizFridgeItem.class))).thenAnswer(invocation -> {
            BizFridgeItem saved = invocation.getArgument(0);
            saved.setId(100L);
            return saved;
        });
        when(achievementSettlementService.settle(
                USER_ID, ExpActionType.ADD_ITEM, BadgeTriggerType.ADD_ITEM, null))
                .thenReturn(settlement(3));

        ItemCreateVO result = itemService.createItem(new ItemCreateRequest(
                FRIDGE_ID, "牛奶", null, today(), null, null, null, new BigDecimal("2"), null, null));

        assertThat(result.getItemId()).isEqualTo(100L);
        assertThat(result.getExpGained()).isEqualTo(3);
        ArgumentCaptor<BizItemAddRecord> captor = ArgumentCaptor.forClass(BizItemAddRecord.class);
        verify(addRecordRepository).save(captor.capture());
        assertThat(captor.getValue().getUnitName()).isNull();
        assertThat(captor.getValue().getItemUnitId()).isNull();
        verifyNoInteractions(categoryRepository, unitRepository);
    }

    @Test
    void shouldRejectCreateItemWhenFridgeNotOwned() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.createItem(createRequest(3L, 5L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.fridgeNotFound().getMessage());
        verify(itemRepository, never()).save(any(BizFridgeItem.class));
        verifyNoInteractions(addRecordRepository);
    }

    @Test
    void shouldRejectCreateItemWhenCategoryMissing() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.createItem(createRequest(3L, 5L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNotFound().getMessage());
        verify(itemRepository, never()).save(any(BizFridgeItem.class));
    }

    @Test
    void shouldRejectCreateItemWhenCategoryDeleted() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
                BizItemCategory.builder().id(3L).isDeleted(true).build()));

        assertThatThrownBy(() -> itemService.createItem(createRequest(3L, 5L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNotFound().getMessage());
        verify(itemRepository, never()).save(any(BizFridgeItem.class));
    }

    @Test
    void shouldRejectCreateItemWhenUnitMissing() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
                BizItemCategory.builder().id(3L).isDeleted(false).build()));
        when(unitRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.createItem(createRequest(3L, 5L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitNotFound().getMessage());
        verify(itemRepository, never()).save(any(BizFridgeItem.class));
    }

    @Test
    void shouldRejectCreateItemWhenUnitDeleted() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
                BizItemCategory.builder().id(3L).isDeleted(false).build()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(
                BizItemUnit.builder().id(5L).unitName("盒").isDeleted(true).build()));

        assertThatThrownBy(() -> itemService.createItem(createRequest(3L, 5L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitNotFound().getMessage());
        verify(itemRepository, never()).save(any(BizFridgeItem.class));
    }

    // ======================== 更新物品 ========================

    @Test
    void shouldUpdateItemAndRecordOnlyChangedFields() {
        BizFridgeItem item = fullItem();
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
                BizItemCategory.builder().id(3L).isDeleted(false).build()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(1L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(1L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(settlement(5));

        ItemUpdateResultVO result = itemService.updateItem(new ItemUpdateRequest(
                100L, "酸奶", 5L, today(), today(), 10, 3L, new BigDecimal("3"), "新备注", "冷藏室"));

        assertThat(result.getExpGained()).isEqualTo(5);
        assertThat(item.getItemName()).isEqualTo("酸奶");
        assertThat(item.getItemNum()).isEqualByComparingTo("3");
        assertThat(item.getRemark()).isEqualTo("新备注");
        assertThat(item.getUpdateTime()).isNotNull();
        verify(itemRepository).save(item);

        ArgumentCaptor<BizItemChangeRecord> recordCaptor = ArgumentCaptor.forClass(BizItemChangeRecord.class);
        verify(changeRecordRepository, times(3)).save(recordCaptor.capture());
        assertThat(recordCaptor.getAllValues()).extracting(BizItemChangeRecord::getFieldName)
                .containsExactlyInAnyOrder("item_name", "item_num", "remark");
        assertThat(recordCaptor.getAllValues()).extracting(BizItemChangeRecord::getChangeType)
                .containsExactlyInAnyOrder("UPDATE_NAME", "UPDATE_NUM", "UPDATE_REMARK");
        assertThat(recordCaptor.getAllValues()).extracting(BizItemChangeRecord::getOperatorId)
                .containsOnly(USER_ID);

        ArgumentCaptor<List<ExpActionRequest>> actionsCaptor = ArgumentCaptor.captor();
        ArgumentCaptor<List<BadgeTriggerRequest>> triggersCaptor = ArgumentCaptor.captor();
        verify(achievementSettlementService).settle(eq(USER_ID), actionsCaptor.capture(), triggersCaptor.capture());
        assertThat(actionsCaptor.getValue()).isEmpty();
        assertThat(triggersCaptor.getValue()).extracting(BadgeTriggerRequest::triggerType)
                .containsExactly(BadgeTriggerType.UPDATE_ITEM);
    }

    @Test
    void shouldSkipChangeRecordsWhenNothingChanged() {
        BizFridgeItem item = fullItem();
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
                BizItemCategory.builder().id(3L).isDeleted(false).build()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(0L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(0L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(settlement(0));

        itemService.updateItem(new ItemUpdateRequest(
                100L, "牛奶", 5L, today(), today(), 10, 3L, new BigDecimal("2"), "旧备注", "冷藏室"));

        verify(changeRecordRepository, never()).save(any(BizItemChangeRecord.class));
        verify(itemRepository).save(item);
    }

    @Test
    void shouldAddOrganizeActionAndTriggerWhenDailyTotalReachesTen() {
        BizFridgeItem item = fullItem();
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
                BizItemCategory.builder().id(3L).isDeleted(false).build()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(6L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(5L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(settlement(8));

        itemService.updateItem(new ItemUpdateRequest(
                100L, "牛奶", 5L, today(), today(), 10, 3L, new BigDecimal("2"), "旧备注", "冷藏室"));

        ArgumentCaptor<List<ExpActionRequest>> actionsCaptor = ArgumentCaptor.captor();
        ArgumentCaptor<List<BadgeTriggerRequest>> triggersCaptor = ArgumentCaptor.captor();
        verify(achievementSettlementService).settle(eq(USER_ID), actionsCaptor.capture(), triggersCaptor.capture());
        assertThat(actionsCaptor.getValue()).extracting(ExpActionRequest::actionType)
                .containsExactly(ExpActionType.ORGANIZE);
        assertThat(triggersCaptor.getValue()).extracting(BadgeTriggerRequest::triggerType)
                .containsExactly(BadgeTriggerType.UPDATE_ITEM, BadgeTriggerType.ORGANIZE);
    }

    @Test
    void shouldAddOnlyOrganizeActionWhenDailyTotalBetweenFiveAndNine() {
        BizFridgeItem item = fullItem();
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
                BizItemCategory.builder().id(3L).isDeleted(false).build()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(3L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(2L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(settlement(3));

        itemService.updateItem(new ItemUpdateRequest(
                100L, "牛奶", 5L, today(), today(), 10, 3L, new BigDecimal("2"), "旧备注", "冷藏室"));

        ArgumentCaptor<List<ExpActionRequest>> actionsCaptor = ArgumentCaptor.captor();
        ArgumentCaptor<List<BadgeTriggerRequest>> triggersCaptor = ArgumentCaptor.captor();
        verify(achievementSettlementService).settle(eq(USER_ID), actionsCaptor.capture(), triggersCaptor.capture());
        assertThat(actionsCaptor.getValue()).extracting(ExpActionRequest::actionType)
                .containsExactly(ExpActionType.ORGANIZE);
        assertThat(triggersCaptor.getValue()).extracting(BadgeTriggerRequest::triggerType)
                .containsExactly(BadgeTriggerType.UPDATE_ITEM);
    }

    @Test
    void shouldNotAddOrganizeRewardsWhenDailyTotalBelowFive() {
        BizFridgeItem item = fullItem();
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
                BizItemCategory.builder().id(3L).isDeleted(false).build()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(2L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(1L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(settlement(0));

        itemService.updateItem(new ItemUpdateRequest(
                100L, "牛奶", 5L, today(), today(), 10, 3L, new BigDecimal("2"), "旧备注", "冷藏室"));

        ArgumentCaptor<List<ExpActionRequest>> actionsCaptor = ArgumentCaptor.captor();
        verify(achievementSettlementService).settle(eq(USER_ID), actionsCaptor.capture(), anyList());
        assertThat(actionsCaptor.getValue()).isEmpty();
    }

    @Test
    void shouldRejectUpdateWhenItemMissing() {
        when(itemRepository.findById(100L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.updateItem(updateRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.itemNotFound().getMessage());
        verify(itemRepository, never()).save(any(BizFridgeItem.class));
    }

    @Test
    void shouldRejectUpdateWhenItemDeleted() {
        BizFridgeItem item = fullItem();
        item.setIsDeleted(true);
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> itemService.updateItem(updateRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.itemNotFound().getMessage());
        verify(itemRepository, never()).save(any(BizFridgeItem.class));
    }

    @Test
    void shouldRejectUpdateWhenFridgeNotOwned() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(fullItem()));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.updateItem(updateRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.fridgeNotFound().getMessage());
        verify(itemRepository, never()).save(any(BizFridgeItem.class));
    }

    @Test
    void shouldRejectUpdateWhenCategoryMissing() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(fullItem()));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.updateItem(updateRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNotFound().getMessage());
        verify(changeRecordRepository, never()).save(any(BizItemChangeRecord.class));
    }

    @Test
    void shouldRejectUpdateWhenCategoryDeleted() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(fullItem()));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
                BizItemCategory.builder().id(3L).isDeleted(true).build()));

        assertThatThrownBy(() -> itemService.updateItem(updateRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNotFound().getMessage());
        verify(changeRecordRepository, never()).save(any(BizItemChangeRecord.class));
    }

    @Test
    void shouldRejectUpdateWhenUnitMissing() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(fullItem()));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
                BizItemCategory.builder().id(3L).isDeleted(false).build()));
        when(unitRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.updateItem(updateRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitNotFound().getMessage());
        verify(changeRecordRepository, never()).save(any(BizItemChangeRecord.class));
    }

    @Test
    void shouldRejectUpdateWhenUnitDeleted() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(fullItem()));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(
                BizItemCategory.builder().id(3L).isDeleted(false).build()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(
                BizItemUnit.builder().id(5L).unitName("盒").isDeleted(true).build()));

        assertThatThrownBy(() -> itemService.updateItem(updateRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitNotFound().getMessage());
        verify(changeRecordRepository, never()).save(any(BizItemChangeRecord.class));
    }

    // ======================== 删除物品 ========================

    @Test
    void shouldSoftDeleteItem() {
        BizFridgeItem item = fullItem();
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));

        itemService.deleteItem(100L);

        assertThat(item.getIsDeleted()).isTrue();
        assertThat(item.getUpdateTime()).isNotNull();
        verify(itemRepository).save(item);
    }

    @Test
    void shouldRejectDeleteWhenItemMissing() {
        when(itemRepository.findById(100L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.deleteItem(100L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.itemNotFound().getMessage());
        verify(itemRepository, never()).save(any(BizFridgeItem.class));
    }

    @Test
    void shouldRejectDeleteWhenItemAlreadyDeleted() {
        BizFridgeItem item = fullItem();
        item.setIsDeleted(true);
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> itemService.deleteItem(100L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.itemNotFound().getMessage());
        verify(itemRepository, never()).save(any(BizFridgeItem.class));
    }

    @Test
    void shouldRejectDeleteWhenFridgeNotOwned() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(fullItem()));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.deleteItem(100L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.fridgeNotFound().getMessage());
        verify(itemRepository, never()).save(any(BizFridgeItem.class));
    }

    // ======================== 取出物品 ========================

    @Test
    void shouldSoftDeleteItemWhenTakingOutAllStock() {
        BizFridgeItem item = item(100L, "牛奶", "2", null, null);
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(0L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(0L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(settlement(2));

        ItemTakeOutResultVO result = itemService.takeOutItem(
                new ItemTakeOutRequest(100L, new BigDecimal("2")));

        assertThat(result.getExpGained()).isEqualTo(2);
        assertThat(item.getIsDeleted()).isTrue();
        ArgumentCaptor<BizItemTakeOutRecord> captor = ArgumentCaptor.forClass(BizItemTakeOutRecord.class);
        verify(takeOutRecordRepository).save(captor.capture());
        assertThat(captor.getValue().getTakeOutNum()).isEqualByComparingTo("2");
        assertThat(captor.getValue().getRemainingNum()).isEqualByComparingTo("0");
        assertThat(captor.getValue().getUnitName()).isEqualTo("盒");
    }

    @Test
    void shouldRewardExpiringItemWhenTakingOutExpiringStock() {
        BizFridgeItem item = item(100L, "临期酸奶", "2", today().minusDays(8), 10);
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(0L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(0L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(settlement(6));

        itemService.takeOutItem(new ItemTakeOutRequest(100L, BigDecimal.ONE));

        ArgumentCaptor<List<ExpActionRequest>> actionsCaptor = ArgumentCaptor.captor();
        ArgumentCaptor<List<BadgeTriggerRequest>> triggersCaptor = ArgumentCaptor.captor();
        verify(achievementSettlementService).settle(eq(USER_ID), actionsCaptor.capture(), triggersCaptor.capture());
        assertThat(actionsCaptor.getValue()).extracting(ExpActionRequest::actionType)
                .containsExactly(ExpActionType.CONSUME_EXPIRING);
        assertThat(triggersCaptor.getValue()).extracting(BadgeTriggerRequest::triggerType)
                .containsExactly(BadgeTriggerType.TAKE_OUT_EXPIRING);
    }

    @Test
    void shouldAddOrganizeRewardsWhenTakeOutDailyTotalReachesTen() {
        BizFridgeItem item = item(100L, "牛奶", "5", null, null);
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(6L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(4L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(settlement(9));

        itemService.takeOutItem(new ItemTakeOutRequest(100L, BigDecimal.ONE));

        ArgumentCaptor<List<ExpActionRequest>> actionsCaptor = ArgumentCaptor.captor();
        ArgumentCaptor<List<BadgeTriggerRequest>> triggersCaptor = ArgumentCaptor.captor();
        verify(achievementSettlementService).settle(eq(USER_ID), actionsCaptor.capture(), triggersCaptor.capture());
        assertThat(actionsCaptor.getValue()).extracting(ExpActionRequest::actionType)
                .containsExactly(ExpActionType.ORGANIZE);
        assertThat(triggersCaptor.getValue()).extracting(BadgeTriggerRequest::triggerType)
                .containsExactly(BadgeTriggerType.TAKE_OUT_ITEM, BadgeTriggerType.ORGANIZE);
    }

    @Test
    void shouldRecordNullUnitNameWhenUnitDeleted() {
        BizFridgeItem item = item(100L, "牛奶", "5", null, null);
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(
                BizItemUnit.builder().id(5L).unitName("盒").isDeleted(true).build()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(0L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(0L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(settlement(2));

        itemService.takeOutItem(new ItemTakeOutRequest(100L, BigDecimal.ONE));

        ArgumentCaptor<BizItemTakeOutRecord> captor = ArgumentCaptor.forClass(BizItemTakeOutRecord.class);
        verify(takeOutRecordRepository).save(captor.capture());
        assertThat(captor.getValue().getUnitName()).isNull();
    }

    @Test
    void shouldRejectTakeOutWhenItemMissing() {
        when(itemRepository.findById(100L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.takeOutItem(new ItemTakeOutRequest(100L, BigDecimal.ONE)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.itemNotFound().getMessage());
        verifyNoInteractions(takeOutRecordRepository);
    }

    @Test
    void shouldRejectTakeOutWhenItemDeleted() {
        BizFridgeItem item = item(100L, "牛奶", "5", null, null);
        item.setIsDeleted(true);
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> itemService.takeOutItem(new ItemTakeOutRequest(100L, BigDecimal.ONE)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.itemNotFound().getMessage());
        verifyNoInteractions(takeOutRecordRepository);
    }

    @Test
    void shouldRejectTakeOutWhenFridgeNotOwned() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item(100L, "牛奶", "5", null, null)));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.takeOutItem(new ItemTakeOutRequest(100L, BigDecimal.ONE)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.fridgeNotFound().getMessage());
        verifyNoInteractions(takeOutRecordRepository);
    }

    @Test
    void shouldRejectTakeOutWhenNumExceedsStock() {
        when(itemRepository.findById(100L)).thenReturn(Optional.of(item(100L, "牛奶", "2", null, null)));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));

        assertThatThrownBy(() -> itemService.takeOutItem(new ItemTakeOutRequest(100L, new BigDecimal("3"))))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.takeOutNumExceed().getMessage());
        verify(itemRepository, never()).save(any(BizFridgeItem.class));
        verifyNoInteractions(takeOutRecordRepository);
    }

    // ======================== 批量取出 ========================

    @Test
    void shouldRejectBatchWhenSomeItemsMissing() {
        when(itemRepository.findAllById(List.of(1L, 2L)))
                .thenReturn(List.of(item(1L, "牛奶", "5", null, null)));

        assertThatThrownBy(() -> itemService.batchTakeOutItem(batchRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.itemNotFound().getMessage());
        verify(itemRepository, never()).saveAll(any());
        verifyNoInteractions(takeOutRecordRepository);
    }

    @Test
    void shouldRejectBatchWhenAnyItemDeleted() {
        BizFridgeItem deleted = item(2L, "临期酸奶", "2", null, null);
        deleted.setIsDeleted(true);
        when(itemRepository.findAllById(List.of(1L, 2L)))
                .thenReturn(List.of(item(1L, "牛奶", "5", null, null), deleted));

        assertThatThrownBy(() -> itemService.batchTakeOutItem(batchRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.itemNotFound().getMessage());
        verify(itemRepository, never()).saveAll(any());
    }

    @Test
    void shouldRejectBatchWhenFridgeNotOwned() {
        when(itemRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(
                item(1L, "牛奶", "5", null, null),
                item(2L, "临期酸奶", "2", null, null)));
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), eq(Sort.unsorted())))
                .thenReturn(List.of(BizFridge.builder().id(999L).build()));

        assertThatThrownBy(() -> itemService.batchTakeOutItem(batchRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.fridgeNotFound().getMessage());
        verify(itemRepository, never()).saveAll(any());
    }

    @Test
    void shouldRejectBatchWhenTakeOutNumExceedsStock() {
        when(itemRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(
                item(1L, "牛奶", "5", null, null),
                item(2L, "临期酸奶", "2", null, null)));
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), eq(Sort.unsorted())))
                .thenReturn(List.of(fridge()));
        ItemBatchTakeOutRequest request = new ItemBatchTakeOutRequest();
        request.setItems(List.of(
                new ItemTakeOutRequest(1L, BigDecimal.ONE),
                new ItemTakeOutRequest(2L, new BigDecimal("3"))));

        assertThatThrownBy(() -> itemService.batchTakeOutItem(request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.takeOutNumExceed().getMessage());
        verify(itemRepository, never()).saveAll(any());
        verifyNoInteractions(takeOutRecordRepository);
    }

    @Test
    void shouldNotAddExpiringActionsWhenBatchHasNoExpiringItems() {
        when(itemRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(
                item(1L, "牛奶", "5", null, null),
                item(2L, "酸奶", "2", null, null)));
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), eq(Sort.unsorted())))
                .thenReturn(List.of(fridge()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(0L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(0L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(settlement(4));

        itemService.batchTakeOutItem(batchRequest());

        ArgumentCaptor<List<ExpActionRequest>> actionsCaptor = ArgumentCaptor.captor();
        ArgumentCaptor<List<BadgeTriggerRequest>> triggersCaptor = ArgumentCaptor.captor();
        verify(achievementSettlementService).settle(eq(USER_ID), actionsCaptor.capture(), triggersCaptor.capture());
        assertThat(actionsCaptor.getValue()).isEmpty();
        assertThat(triggersCaptor.getValue()).extracting(BadgeTriggerRequest::triggerType)
                .containsExactly(BadgeTriggerType.TAKE_OUT_ITEM, BadgeTriggerType.TAKE_OUT_EXPIRING);
        assertThat(triggersCaptor.getValue().getLast().context()).isEqualTo(Map.of("count", 0));
    }

    @Test
    void shouldAddOrganizeRewardsWhenBatchDailyTotalReachesTen() {
        when(itemRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(
                item(1L, "牛奶", "5", null, null),
                item(2L, "酸奶", "2", null, null)));
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), eq(Sort.unsorted())))
                .thenReturn(List.of(fridge()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(7L);
        when(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(eq(USER_ID), any(), any()))
                .thenReturn(3L);
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(settlement(12));

        itemService.batchTakeOutItem(batchRequest());

        ArgumentCaptor<List<ExpActionRequest>> actionsCaptor = ArgumentCaptor.captor();
        ArgumentCaptor<List<BadgeTriggerRequest>> triggersCaptor = ArgumentCaptor.captor();
        verify(achievementSettlementService).settle(eq(USER_ID), actionsCaptor.capture(), triggersCaptor.capture());
        assertThat(actionsCaptor.getValue()).extracting(ExpActionRequest::actionType)
                .containsExactly(ExpActionType.ORGANIZE);
        assertThat(triggersCaptor.getValue()).extracting(BadgeTriggerRequest::triggerType)
                .containsExactly(BadgeTriggerType.TAKE_OUT_ITEM, BadgeTriggerType.TAKE_OUT_EXPIRING,
                        BadgeTriggerType.ORGANIZE);
    }

    // ======================== 测试夹具 ========================

    private static LocalDate today() {
        return LocalDate.now(SHANGHAI);
    }

    private BizFridge fridge() {
        return BizFridge.builder().id(FRIDGE_ID).build();
    }

    private BizItemUnit unit() {
        return BizItemUnit.builder().id(5L).unitName("盒").isDeleted(false).build();
    }

    private BizFridgeItem item(Long id, String name, String itemNum,
                               LocalDate productionDate, Integer shelfLifeDays) {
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

    private BizFridgeItem fullItem() {
        BizFridgeItem item = BizFridgeItem.builder()
                .id(100L)
                .itemName("牛奶")
                .storedDate(today())
                .productionDate(today())
                .shelfLifeDays(10)
                .itemNum(new BigDecimal("2"))
                .remark("旧备注")
                .storageLocation("冷藏室")
                .isDeleted(false)
                .build();
        item.setFridgeId(FRIDGE_ID);
        item.setItemUnitId(5L);
        item.setCategoryId(3L);
        item.setOperatorId(USER_ID);
        return item;
    }

    private ItemCreateRequest createRequest(Long categoryId, Long itemUnitId) {
        return new ItemCreateRequest(FRIDGE_ID, "牛奶", itemUnitId, today(), today(), 10,
                categoryId, new BigDecimal("2"), "备注", "冷藏室");
    }

    private ItemUpdateRequest updateRequest() {
        return new ItemUpdateRequest(100L, "酸奶", 5L, today(), today(), 10, 3L,
                new BigDecimal("3"), "新备注", "冷藏室");
    }

    private ItemBatchTakeOutRequest batchRequest() {
        ItemBatchTakeOutRequest request = new ItemBatchTakeOutRequest();
        request.setItems(List.of(
                new ItemTakeOutRequest(1L, BigDecimal.ONE),
                new ItemTakeOutRequest(2L, new BigDecimal("2"))));
        return request;
    }

    private AchievementSettlementResult settlement(int expGained) {
        return AchievementSettlementResult.builder()
                .expGained(expGained)
                .dailyExpToday(expGained)
                .dailyExpLimit(150)
                .currentLevel(2)
                .badgesUnlocked(List.of())
                .build();
    }
}
