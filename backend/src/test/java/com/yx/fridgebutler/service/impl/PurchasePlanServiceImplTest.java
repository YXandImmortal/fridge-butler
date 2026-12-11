package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.purchase.PurchasePlanCreateRequest;
import com.yx.fridgebutler.dto.purchase.PurchasePlanItemCreateRequest;
import com.yx.fridgebutler.dto.purchase.PurchasePlanSettleItemRequest;
import com.yx.fridgebutler.dto.purchase.PurchasePlanSettleRequest;
import com.yx.fridgebutler.dto.purchase.PurchasePlanUpdateRequest;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizItemAddRecord;
import com.yx.fridgebutler.entity.BizItemCategory;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.BizPurchasePlan;
import com.yx.fridgebutler.entity.BizPurchasePlanItem;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.dto.purchase.StorageLocationSuggestRequest;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.enums.PurchasePlanItemStatus;
import com.yx.fridgebutler.enums.PurchasePlanSource;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.BizItemAddRecordRepository;
import com.yx.fridgebutler.repository.BizItemCategoryRepository;
import com.yx.fridgebutler.repository.BizItemUnitRepository;
import com.yx.fridgebutler.repository.BizPurchasePlanItemRepository;
import com.yx.fridgebutler.repository.BizPurchasePlanRepository;
import com.yx.fridgebutler.repository.BizUnitTypeRepository;
import com.yx.fridgebutler.service.AchievementSettlementService;
import com.yx.fridgebutler.service.CapacityStatsService;
import com.yx.fridgebutler.service.EmailService;
import com.yx.fridgebutler.service.PurchaseIntelligenceService;
import com.yx.fridgebutler.util.UserContextUtil;
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.gamification.BadgeTriggerRequest;
import com.yx.fridgebutler.vo.gamification.ExpActionRequest;
import com.yx.fridgebutler.vo.purchase.PurchasePlanSettleResultVO;
import com.yx.fridgebutler.vo.purchase.PurchasePlanVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchasePlanServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final Long FRIDGE_ID = 20L;
    private static final Long PLAN_ID = 100L;
    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Mock
    private BizPurchasePlanRepository planRepository;

    @Mock
    private BizPurchasePlanItemRepository planItemRepository;

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private BizFridgeItemRepository itemRepository;

    @Mock
    private BizItemAddRecordRepository addRecordRepository;

    @Mock
    private BizItemCategoryRepository categoryRepository;

    @Mock
    private BizItemUnitRepository unitRepository;

    @Mock
    private BizUnitTypeRepository unitTypeRepository;

    @Mock
    private CapacityStatsService capacityStatsService;

    @Mock
    private PurchaseIntelligenceService purchaseIntelligenceService;

    @Mock
    private AchievementSettlementService achievementSettlementService;

    @Mock
    private EmailService emailService;

    @Mock
    private SpringTemplateEngine templateEngine;

    @InjectMocks
    private PurchasePlanServiceImpl planService;

    private MockedStatic<UserContextUtil> userContext;

    @BeforeEach
    void setUp() {
        userContext = mockStatic(UserContextUtil.class);
        userContext.when(UserContextUtil::getCurrentUserId).thenReturn(USER_ID);
    }

    @AfterEach
    void tearDown() {
        userContext.close();
    }

    @Test
    void shouldCreatePlanWithValidatedItemsAndRewards() {
        PurchasePlanCreateRequest request = createRequest();
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(BizFridge.builder().id(FRIDGE_ID).fridgeName("厨房冰箱").build()));
        stubValidLookups();
        when(planRepository.save(any(BizPurchasePlan.class))).thenAnswer(invocation -> {
            BizPurchasePlan saved = invocation.getArgument(0);
            saved.setId(PLAN_ID);
            return saved;
        });
        when(achievementSettlementService.settle(
                eq(USER_ID), eq(ExpActionType.CREATE_PURCHASE_PLAN),
                eq(BadgeTriggerType.CREATE_PURCHASE_PLAN),
                eq(Map.of("source", PurchasePlanSource.MANUAL_CREATE.getCode()))))
                .thenReturn(AchievementSettlementResult.builder()
                        .expGained(15).currentLevel(2).badgesUnlocked(List.of()).build());

        PurchasePlanVO result = planService.createPlan(request, PurchasePlanSource.MANUAL_CREATE);

        assertThat(result.getId()).isEqualTo(PLAN_ID);
        assertThat(result.getFridgeName()).isEqualTo("厨房冰箱");
        assertThat(result.getTotalItems()).isEqualTo(1);
        assertThat(result.getExpGained()).isEqualTo(15);
        assertThat(result.getItems().getFirst().getStoreInFridge()).isTrue();
        assertThat(result.getItems().getFirst().getCategoryName()).isEqualTo("乳制品");
        assertThat(result.getItems().getFirst().getItemUnitName()).isEqualTo("盒");
        ArgumentCaptor<BizPurchasePlan> planCaptor = ArgumentCaptor.forClass(BizPurchasePlan.class);
        verify(planRepository).save(planCaptor.capture());
        assertThat(planCaptor.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(planCaptor.getValue().getFridgeId()).isEqualTo(FRIDGE_ID);
        assertThat(planCaptor.getValue().getPlanStatus()).isEqualTo((byte) 1);
        List<BizPurchasePlanItem> items = captureSavedPlanItems();
        assertThat(items).hasSize(1);
        assertThat(items.getFirst().getPlanId()).isEqualTo(PLAN_ID);
        assertThat(items.getFirst().getStoreInFridge()).isTrue();
    }

    @Test
    void shouldRejectInvalidCategoryBeforeSavingPlan() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(BizFridge.builder().id(FRIDGE_ID).build()));
        when(categoryRepository.findAllByOwner_IdOrSystemDefault(USER_ID)).thenReturn(List.of());
        when(unitRepository.findAllByOwner_IdOrSystemDefault(USER_ID)).thenReturn(List.of(unit()));

        assertThatThrownBy(() -> planService.createPlan(createRequest(), PurchasePlanSource.MANUAL_CREATE))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNotFound().getMessage());
        verify(planRepository, never()).save(any(BizPurchasePlan.class));
        verifyNoInteractions(achievementSettlementService);
    }

    @Test
    void shouldUpdatePendingPlanByReplacingItems() {
        BizPurchasePlan plan = pendingPlan();
        when(planRepository.findByIdAndUser_Id(PLAN_ID, USER_ID)).thenReturn(Optional.of(plan));
        stubValidLookups();
        List<BizPurchasePlanItem> oldItems = List.of(planItem(1L, "1", true));
        when(planItemRepository.findByPlan_Id(PLAN_ID)).thenReturn(oldItems);
        when(fridgeRepository.findById(FRIDGE_ID))
                .thenReturn(Optional.of(BizFridge.builder().id(FRIDGE_ID).fridgeName("厨房冰箱").build()));
        PurchasePlanUpdateRequest request = new PurchasePlanUpdateRequest(
                "更新方案", "更新场景", List.of(itemRequest()));

        PurchasePlanVO result = planService.updatePlan(PLAN_ID, request);

        assertThat(plan.getPlanName()).isEqualTo("更新方案");
        assertThat(plan.getSceneDesc()).isEqualTo("更新场景");
        assertThat(plan.getTotalItems()).isEqualTo(1);
        assertThat(plan.getCompletedItems()).isZero();
        assertThat(result.getFridgeName()).isEqualTo("厨房冰箱");
        verify(planItemRepository).deleteAll(oldItems);
        assertThat(captureSavedPlanItems()).extracting(BizPurchasePlanItem::getItemName)
                .containsExactly("牛奶");
        verify(planRepository).save(plan);
    }

    @Test
    void shouldDeletePendingPlanAndItsItems() {
        BizPurchasePlan plan = pendingPlan();
        List<BizPurchasePlanItem> items = List.of(planItem(1L, "1", true));
        when(planRepository.findByIdAndUser_Id(PLAN_ID, USER_ID)).thenReturn(Optional.of(plan));
        when(planItemRepository.findByPlan_Id(PLAN_ID)).thenReturn(items);

        planService.deletePlan(PLAN_ID);

        verify(planItemRepository).deleteAll(items);
        verify(planRepository).delete(plan);
    }

    @Test
    void shouldRejectDeletingCompletedPlan() {
        BizPurchasePlan plan = pendingPlan();
        plan.setPlanStatus((byte) 2);
        when(planRepository.findByIdAndUser_Id(PLAN_ID, USER_ID)).thenReturn(Optional.of(plan));

        assertThatThrownBy(() -> planService.deletePlan(PLAN_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.purchasePlanCannotDelete().getMessage());
        verify(planRepository, never()).delete(any(BizPurchasePlan.class));
    }

    @Test
    void shouldCancelPendingPlan() {
        BizPurchasePlan plan = pendingPlan();
        when(planRepository.findByIdAndUser_Id(PLAN_ID, USER_ID)).thenReturn(Optional.of(plan));

        planService.cancelPlan(PLAN_ID);

        assertThat(plan.getPlanStatus()).isEqualTo((byte) 3);
        assertThat(plan.getUpdateTime()).isNotNull();
        verify(planRepository).save(plan);
    }

    @Test
    void shouldRejectCancellingCompletedPlan() {
        BizPurchasePlan plan = pendingPlan();
        plan.setPlanStatus((byte) 2);
        when(planRepository.findByIdAndUser_Id(PLAN_ID, USER_ID)).thenReturn(Optional.of(plan));

        assertThatThrownBy(() -> planService.cancelPlan(PLAN_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.purchasePlanCannotCancel().getMessage());
        verify(planRepository, never()).save(any(BizPurchasePlan.class));
    }

    @Test
    void shouldSettleStoredNotStoredAndSkippedItems() {
        BizPurchasePlan plan = pendingPlan();
        when(planRepository.findByIdAndUser_Id(PLAN_ID, USER_ID)).thenReturn(Optional.of(plan));
        BizPurchasePlanItem stored = planItem(1L, "2", true);
        BizPurchasePlanItem notStored = planItem(2L, "1", true);
        BizPurchasePlanItem skipped = planItem(3L, "1", true);
        when(planItemRepository.findByPlan_Id(PLAN_ID))
                .thenReturn(List.of(stored, notStored, skipped));
        when(categoryRepository.findAllByOwner_IdOrSystemDefault(USER_ID)).thenReturn(List.of(category()));
        when(unitRepository.findAllByOwner_IdOrSystemDefault(USER_ID)).thenReturn(List.of(unit()));
        when(itemRepository.save(any(BizFridgeItem.class))).thenAnswer(invocation -> {
            BizFridgeItem saved = invocation.getArgument(0);
            saved.setId(900L);
            return saved;
        });
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(AchievementSettlementResult.builder()
                        .expGained(30).badgeExpTotal(10).badgesUnlocked(List.of()).build());
        PurchasePlanSettleRequest request = new PurchasePlanSettleRequest(List.of(
                settleItem(1L, "3", false, null, "冷藏室"),
                settleItem(2L, "1", false, false, null),
                settleItem(3L, null, true, null, null)
        ));

        PurchasePlanSettleResultVO result = planService.settle(PLAN_ID, request);

        assertThat(result.getSettledCount()).isEqualTo(1);
        assertThat(result.getNotStoredCount()).isEqualTo(1);
        assertThat(result.getSkippedCount()).isEqualTo(1);
        assertThat(result.getExpGained()).isEqualTo(30);
        assertThat(stored.getStatus()).isEqualTo(PurchasePlanItemStatus.STORED.getCode());
        assertThat(notStored.getStatus()).isEqualTo(PurchasePlanItemStatus.PURCHASED_NOT_STORED.getCode());
        assertThat(skipped.getStatus()).isEqualTo(PurchasePlanItemStatus.SKIPPED.getCode());
        assertThat(plan.getPlanStatus()).isEqualTo((byte) 2);
        assertThat(plan.getTotalItems()).isEqualTo(3);
        assertThat(plan.getCompletedItems()).isEqualTo(3);
        ArgumentCaptor<BizItemAddRecord> recordCaptor = ArgumentCaptor.forClass(BizItemAddRecord.class);
        verify(addRecordRepository).save(recordCaptor.capture());
        assertThat(recordCaptor.getValue().getItemId()).isEqualTo(900L);
        assertThat(recordCaptor.getValue().getOperatorId()).isEqualTo(USER_ID);
        assertThat(recordCaptor.getValue().getAddNum()).isEqualByComparingTo("3");
        assertThat(recordCaptor.getValue().getUnitName()).isEqualTo("盒");
        assertThat(captureSavedPlanItems()).hasSize(3);
        verify(achievementSettlementService).settle(eq(USER_ID),
                org.mockito.ArgumentMatchers.<List<ExpActionRequest>>argThat(actions -> actions.size() == 2),
                org.mockito.ArgumentMatchers.<List<BadgeTriggerRequest>>argThat(triggers -> triggers.size() == 2));
        verifyNoInteractions(purchaseIntelligenceService);
    }

    @Test
    void shouldRejectSettlementWhenExistingItemsAreNotFullyCovered() {
        when(planRepository.findByIdAndUser_Id(PLAN_ID, USER_ID)).thenReturn(Optional.of(pendingPlan()));
        when(planItemRepository.findByPlan_Id(PLAN_ID))
                .thenReturn(List.of(planItem(1L, "1", true), planItem(2L, "1", true)));
        PurchasePlanSettleRequest request = new PurchasePlanSettleRequest(List.of(
                settleItem(1L, "1", false, true, "冷藏室")));

        assertThatThrownBy(() -> planService.settle(PLAN_ID, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.purchasePlanItemNotCovered().getMessage());
        verify(planItemRepository, never()).saveAll(any());
        verifyNoInteractions(achievementSettlementService);
    }

    @Test
    void shouldRejectSettlementForCompletedPlan() {
        BizPurchasePlan plan = pendingPlan();
        plan.setPlanStatus((byte) 2);
        when(planRepository.findByIdAndUser_Id(PLAN_ID, USER_ID)).thenReturn(Optional.of(plan));

        assertThatThrownBy(() -> planService.settle(PLAN_ID, new PurchasePlanSettleRequest(List.of())))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.purchasePlanCannotSettle().getMessage());
        verify(planItemRepository, never()).findByPlan_Id(PLAN_ID);
    }

    @Test
    void shouldGetPlanDetailsWithFridgeName() {
        BizPurchasePlan plan = pendingPlan();
        when(planRepository.findByIdAndUser_Id(PLAN_ID, USER_ID)).thenReturn(Optional.of(plan));
        when(planItemRepository.findByPlan_Id(PLAN_ID)).thenReturn(List.of());
        when(fridgeRepository.findById(FRIDGE_ID)).thenReturn(Optional.of(
                BizFridge.builder().id(FRIDGE_ID).fridgeName("厨房冰箱").build()));

        PurchasePlanVO result = planService.getPlan(PLAN_ID);

        assertThat(result.getId()).isEqualTo(PLAN_ID);
        assertThat(result.getFridgeName()).isEqualTo("厨房冰箱");
        assertThat(result.getItems()).isEmpty();
    }

    @Test
    void shouldListPlansUsingExpectedFilterAndSort() {
        BizPurchasePlan plan = pendingPlan();
        when(planRepository.findByUser_Id(eq(USER_ID), any(Sort.class))).thenReturn(List.of(plan));
        when(planRepository.findByUser_IdAndPlanStatus(
                eq(USER_ID), eq((byte) 1), any(Sort.class))).thenReturn(List.of(plan));
        when(planItemRepository.findByPlan_Id(PLAN_ID)).thenReturn(List.of());

        List<PurchasePlanVO> all = planService.listPlans(null);
        List<PurchasePlanVO> pending = planService.listPlans((byte) 1);

        assertThat(all).extracting(PurchasePlanVO::getId).containsExactly(PLAN_ID);
        assertThat(pending).extracting(PurchasePlanVO::getId).containsExactly(PLAN_ID);
        ArgumentCaptor<Sort> allSort = ArgumentCaptor.forClass(Sort.class);
        ArgumentCaptor<Sort> statusSort = ArgumentCaptor.forClass(Sort.class);
        verify(planRepository).findByUser_Id(eq(USER_ID), allSort.capture());
        verify(planRepository).findByUser_IdAndPlanStatus(
                eq(USER_ID), eq((byte) 1), statusSort.capture());
        assertThat(allSort.getValue().getOrderFor("createTime").getDirection())
                .isEqualTo(Sort.Direction.DESC);
        assertThat(statusSort.getValue().getOrderFor("createTime").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void shouldRenderAndSendPendingPlanEmail() {
        SysUser user = SysUser.builder().email(" Test@Example.COM ").build();
        userContext.when(UserContextUtil::getCurrentUser).thenReturn(user);
        BizPurchasePlan plan = pendingPlan();
        plan.setSceneDesc("家庭补货");
        when(planRepository.findByIdAndUser_Id(PLAN_ID, USER_ID)).thenReturn(Optional.of(plan));
        when(planItemRepository.findByPlan_Id(PLAN_ID)).thenReturn(List.of(planItem(1L, "1", true)));
        when(fridgeRepository.findById(FRIDGE_ID)).thenReturn(Optional.of(
                BizFridge.builder().id(FRIDGE_ID).fridgeName("厨房冰箱").build()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(category()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
        when(emailService.isEmailEnabled()).thenReturn(true);
        when(templateEngine.process(eq("mail/purchase-plan"), any(Context.class)))
                .thenReturn("<html>采购方案</html>");

        planService.sendPlanEmail(PLAN_ID);

        ArgumentCaptor<Context> contextCaptor = ArgumentCaptor.forClass(Context.class);
        verify(templateEngine).process(eq("mail/purchase-plan"), contextCaptor.capture());
        Context context = contextCaptor.getValue();
        assertThat(context.getVariable("planName")).isEqualTo("周末采购");
        assertThat(context.getVariable("createTime")).isEqualTo("2026年12月9日");
        assertThat(context.getVariable("fridgeName")).isEqualTo("厨房冰箱");
        assertThat(context.getVariable("sceneDesc")).isEqualTo("家庭补货");
        List<?> items = (List<?>) context.getVariable("items");
        assertThat(items).hasSize(1);
        assertThat(items.getFirst()).hasFieldOrPropertyWithValue("plannedNum", "1")
                .hasFieldOrPropertyWithValue("itemUnitName", "盒")
                .hasFieldOrPropertyWithValue("categoryName", "乳制品");
        verify(emailService).sendHtmlMail("test@example.com",
                "【智鲜·引擎】采购方案：周末采购", "<html>采购方案</html>");
    }

    @Test
    void shouldRejectEmailWhenAddressMissingOrServiceDisabled() {
        SysUser withoutEmail = SysUser.builder().email(" ").build();
        SysUser withEmail = SysUser.builder().email("valid@example.com").build();
        userContext.when(UserContextUtil::getCurrentUser).thenReturn(withoutEmail, withEmail);

        assertThatThrownBy(() -> planService.sendPlanEmail(PLAN_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailNotBound().getMessage());
        when(emailService.isEmailEnabled()).thenReturn(false);
        assertThatThrownBy(() -> planService.sendPlanEmail(PLAN_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailServiceUnavailable().getMessage());

        verify(planRepository, never()).findByIdAndUser_Id(PLAN_ID, USER_ID);
        verifyNoInteractions(templateEngine);
    }

    @Test
    void shouldSettleNewItemWithAiSuggestedStorageLocation() {
        PurchasePlanSettleItemRequest newItem = newSettleItem();
        when(planRepository.findByIdAndUser_Id(PLAN_ID, USER_ID))
                .thenReturn(Optional.of(pendingPlan()));
        when(planItemRepository.findByPlan_Id(PLAN_ID)).thenReturn(List.of());
        stubValidLookups();
        when(itemRepository.save(any(BizFridgeItem.class))).thenAnswer(invocation -> {
            BizFridgeItem saved = invocation.getArgument(0);
            saved.setId(901L);
            return saved;
        });
        when(purchaseIntelligenceService.suggestStorageLocations(anyList()))
                .thenReturn(List.of("冷冻室"));
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(AchievementSettlementResult.builder().badgesUnlocked(List.of()).build());

        PurchasePlanSettleResultVO result = planService.settle(
                PLAN_ID, new PurchasePlanSettleRequest(List.of(newItem)));

        assertThat(result.getSettledCount()).isEqualTo(1);
        assertThat(newItem.getStorageLocation()).isEqualTo("冷冻室");
        verify(purchaseIntelligenceService).suggestStorageLocations(argThat(requests ->
                requests.size() == 1
                        && requests.getFirst().getItemName().equals("牛肉")
                        && requests.getFirst().getCategoryName().equals("乳制品")
                        && requests.getFirst().getShelfLifeDays().equals(5)));
        List<BizPurchasePlanItem> savedItems = captureSavedPlanItems();
        assertThat(savedItems).hasSize(1);
        assertThat(savedItems.getFirst().getPlannedNum()).isEqualByComparingTo("2");
        assertThat(savedItems.getFirst().getStoreInFridge()).isTrue();
        assertThat(savedItems.getFirst().getStatus())
                .isEqualTo(PurchasePlanItemStatus.STORED.getCode());
    }

    @Test
    void shouldUseCategoryDefaultLocationWhenAiSuggestionFails() {
        PurchasePlanSettleItemRequest newItem = newSettleItem();
        when(planRepository.findByIdAndUser_Id(PLAN_ID, USER_ID))
                .thenReturn(Optional.of(pendingPlan()));
        when(planItemRepository.findByPlan_Id(PLAN_ID)).thenReturn(List.of());
        stubValidLookups();
        when(itemRepository.save(any(BizFridgeItem.class))).thenAnswer(invocation -> {
            BizFridgeItem saved = invocation.getArgument(0);
            saved.setId(902L);
            return saved;
        });
        when(purchaseIntelligenceService.suggestStorageLocations(anyList()))
                .thenThrow(new RuntimeException("AI unavailable"));
        when(achievementSettlementService.settle(eq(USER_ID), anyList(), anyList()))
                .thenReturn(AchievementSettlementResult.builder().badgesUnlocked(List.of()).build());

        PurchasePlanSettleResultVO result = planService.settle(
                PLAN_ID, new PurchasePlanSettleRequest(List.of(newItem)));

        assertThat(result.getSettledCount()).isEqualTo(1);
        assertThat(newItem.getStorageLocation()).isEqualTo("冷藏室");
        assertThat(captureSavedPlanItems().getFirst().getStatus())
                .isEqualTo(PurchasePlanItemStatus.STORED.getCode());
    }

    private PurchasePlanSettleItemRequest newSettleItem() {
        PurchasePlanSettleItemRequest item = new PurchasePlanSettleItemRequest();
        item.setItemName("牛肉");
        item.setCategoryId(3L);
        item.setItemUnitId(5L);
        item.setSkip(false);
        item.setActualNum(new BigDecimal("2"));
        item.setShelfLifeDays(5);
        return item;
    }

    private PurchasePlanCreateRequest createRequest() {
        return new PurchasePlanCreateRequest(
                FRIDGE_ID, "周末采购", "家庭补货", List.of(itemRequest()));
    }

    private PurchasePlanItemCreateRequest itemRequest() {
        return new PurchasePlanItemCreateRequest("牛奶", 3L, BigDecimal.ONE, 5L, null);
    }

    private BizPurchasePlan pendingPlan() {
        BizPurchasePlan plan = BizPurchasePlan.builder()
                .id(PLAN_ID)
                .planName("周末采购")
                .source(PurchasePlanSource.MANUAL_CREATE.getCode())
                .planStatus((byte) 1)
                .totalItems(1)
                .completedItems(0)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .build();
        plan.setUserId(USER_ID);
        plan.setFridgeId(FRIDGE_ID);
        return plan;
    }

    private BizPurchasePlanItem planItem(Long id, String plannedNum, boolean storeInFridge) {
        BizPurchasePlanItem item = BizPurchasePlanItem.builder()
                .id(id)
                .itemName("牛奶")
                .plannedNum(new BigDecimal(plannedNum))
                .status((byte) 1)
                .storeInFridge(storeInFridge)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .build();
        item.setPlanId(PLAN_ID);
        item.setCategoryId(3L);
        item.setItemUnitId(5L);
        return item;
    }

    private PurchasePlanSettleItemRequest settleItem(Long planItemId, String actualNum, boolean skip,
                                                     Boolean forceStore, String storageLocation) {
        PurchasePlanSettleItemRequest item = new PurchasePlanSettleItemRequest();
        item.setPlanItemId(planItemId);
        item.setSkip(skip);
        item.setActualNum(actualNum == null ? null : new BigDecimal(actualNum));
        item.setForceStoreInFridge(forceStore);
        item.setStorageLocation(storageLocation);
        if (!skip) {
            item.setCategoryId(3L);
            item.setItemUnitId(5L);
        }
        return item;
    }

    private BizItemCategory category() {
        return BizItemCategory.builder()
                .id(3L).categoryName("乳制品").isDeleted(false).build();
    }

    private BizItemUnit unit() {
        return BizItemUnit.builder()
                .id(5L).unitName("盒").isDeleted(false).build();
    }

    private void stubValidLookups() {
        when(categoryRepository.findAllByOwner_IdOrSystemDefault(USER_ID)).thenReturn(List.of(category()));
        when(unitRepository.findAllByOwner_IdOrSystemDefault(USER_ID)).thenReturn(List.of(unit()));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(category()));
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit()));
    }

    private List<BizPurchasePlanItem> captureSavedPlanItems() {
        ArgumentCaptor<Iterable<BizPurchasePlanItem>> captor = ArgumentCaptor.captor();
        verify(planItemRepository).saveAll(captor.capture());
        return StreamSupport.stream(captor.getValue().spliterator(), false).toList();
    }
}
