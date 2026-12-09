package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.purchase.PurchasePlanCreateRequest;
import com.yx.fridgebutler.dto.purchase.PurchasePlanItemCreateRequest;
import com.yx.fridgebutler.dto.purchase.PurchasePlanTemplateCreateRequest;
import com.yx.fridgebutler.dto.purchase.PurchasePlanTemplateUpdateRequest;
import com.yx.fridgebutler.dto.purchase.SavePlanAsTemplateRequest;
import com.yx.fridgebutler.dto.purchase.UseTemplateRequest;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.BizPurchasePlan;
import com.yx.fridgebutler.entity.BizPurchasePlanItem;
import com.yx.fridgebutler.entity.BizPurchasePlanTemplate;
import com.yx.fridgebutler.entity.BizPurchasePlanTemplateItem;
import com.yx.fridgebutler.entity.BizUnitType;
import com.yx.fridgebutler.enums.PurchasePlanSource;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.BizItemUnitRepository;
import com.yx.fridgebutler.repository.BizPurchasePlanItemRepository;
import com.yx.fridgebutler.repository.BizPurchasePlanRepository;
import com.yx.fridgebutler.repository.BizPurchasePlanTemplateItemRepository;
import com.yx.fridgebutler.repository.BizPurchasePlanTemplateRepository;
import com.yx.fridgebutler.repository.BizUnitTypeRepository;
import com.yx.fridgebutler.service.PurchasePlanService;
import com.yx.fridgebutler.util.UserContextUtil;
import com.yx.fridgebutler.vo.purchase.PurchasePlanTemplateVO;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchasePlanTemplateServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Mock
    private BizPurchasePlanTemplateRepository templateRepository;

    @Mock
    private BizPurchasePlanTemplateItemRepository templateItemRepository;

    @Mock
    private BizPurchasePlanRepository planRepository;

    @Mock
    private BizPurchasePlanItemRepository planItemRepository;

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private PurchasePlanService purchasePlanService;

    @Mock
    private BizItemUnitRepository unitRepository;

    @Mock
    private BizUnitTypeRepository unitTypeRepository;

    @InjectMocks
    private PurchasePlanTemplateServiceImpl templateService;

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
    void shouldCreateTemplateWithOrderedItemsAndUnitDetails() {
        PurchasePlanTemplateCreateRequest request = new PurchasePlanTemplateCreateRequest(
                "每周采购", "家庭补货", List.of(itemRequest("牛奶", null), itemRequest("鸡蛋", false)));
        when(templateRepository.countByUser_Id(USER_ID)).thenReturn(0L);
        when(templateRepository.existsByUser_IdAndTemplateName(USER_ID, "每周采购")).thenReturn(false);
        when(templateRepository.save(any(BizPurchasePlanTemplate.class))).thenAnswer(invocation -> {
            BizPurchasePlanTemplate saved = invocation.getArgument(0);
            saved.setId(100L);
            return saved;
        });
        BizItemUnit unit = BizItemUnit.builder().id(5L).unitName("盒").isDeleted(false).build();
        unit.setUnitTypeId(6L);
        when(unitRepository.findById(5L)).thenReturn(Optional.of(unit));
        when(unitTypeRepository.findById(6L)).thenReturn(Optional.of(
                BizUnitType.builder().id(6L).unitTypeName("数量").isDeleted(false).build()));

        PurchasePlanTemplateVO result = templateService.createTemplate(request);

        assertThat(result.getId()).isEqualTo(100L);
        assertThat(result.getItemCount()).isEqualTo(2);
        assertThat(result.getItems()).hasSize(2);
        assertThat(result.getItems().get(0).getStoreInFridge()).isTrue();
        assertThat(result.getItems().get(0).getSortOrder()).isZero();
        assertThat(result.getItems().get(0).getItemUnitName()).isEqualTo("盒");
        assertThat(result.getItems().get(0).getUnitTypeName()).isEqualTo("数量");
        assertThat(result.getItems().get(1).getStoreInFridge()).isFalse();
        assertThat(result.getItems().get(1).getSortOrder()).isEqualTo(1);
        ArgumentCaptor<BizPurchasePlanTemplate> templateCaptor =
                ArgumentCaptor.forClass(BizPurchasePlanTemplate.class);
        verify(templateRepository).save(templateCaptor.capture());
        assertThat(templateCaptor.getValue().getUserId()).isEqualTo(USER_ID);
        List<BizPurchasePlanTemplateItem> savedItems = captureSavedItems();
        assertThat(savedItems).allMatch(item -> item.getTemplateId().equals(100L));
    }

    @Test
    void shouldRejectEmptyTemplateBeforeRepositoryValidation() {
        PurchasePlanTemplateCreateRequest request =
                new PurchasePlanTemplateCreateRequest("空模板", null, List.of());

        assertThatThrownBy(() -> templateService.createTemplate(request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.purchasePlanEmptyItems().getMessage());
        verify(templateRepository, never()).countByUser_Id(USER_ID);
        verify(templateRepository, never()).save(any(BizPurchasePlanTemplate.class));
    }

    @Test
    void shouldRejectTemplateWhenUserReachesLimit() {
        PurchasePlanTemplateCreateRequest request = new PurchasePlanTemplateCreateRequest(
                "每周采购", null, List.of(itemRequest("牛奶", true)));
        when(templateRepository.countByUser_Id(USER_ID)).thenReturn(10L);

        assertThatThrownBy(() -> templateService.createTemplate(request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.purchasePlanTemplateLimitReached().getMessage());
        verify(templateRepository, never()).save(any(BizPurchasePlanTemplate.class));
    }

    @Test
    void shouldRejectDuplicateTemplateNameOnCreate() {
        PurchasePlanTemplateCreateRequest request = new PurchasePlanTemplateCreateRequest(
                "每周采购", null, List.of(itemRequest("牛奶", true)));
        when(templateRepository.countByUser_Id(USER_ID)).thenReturn(1L);
        when(templateRepository.existsByUser_IdAndTemplateName(USER_ID, "每周采购")).thenReturn(true);

        assertThatThrownBy(() -> templateService.createTemplate(request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.purchasePlanTemplateNameExists().getMessage());
        verify(templateRepository, never()).save(any(BizPurchasePlanTemplate.class));
    }

    @Test
    void shouldCopyOwnedPlanIntoTemplate() {
        BizPurchasePlan plan = BizPurchasePlan.builder().id(9L).sceneDesc("周末聚餐").build();
        when(planRepository.findByIdAndUser_Id(9L, USER_ID)).thenReturn(Optional.of(plan));
        when(planItemRepository.findByPlan_Id(9L)).thenReturn(List.of(planItem("牛排")));
        when(templateRepository.countByUser_Id(USER_ID)).thenReturn(0L);
        when(templateRepository.existsByUser_IdAndTemplateName(USER_ID, "聚餐模板")).thenReturn(false);
        when(templateRepository.save(any(BizPurchasePlanTemplate.class))).thenAnswer(invocation -> {
            BizPurchasePlanTemplate saved = invocation.getArgument(0);
            saved.setId(101L);
            return saved;
        });

        PurchasePlanTemplateVO result = templateService.savePlanAsTemplate(
                new SavePlanAsTemplateRequest(9L, "聚餐模板"));

        assertThat(result.getSceneDesc()).isEqualTo("周末聚餐");
        assertThat(result.getItemCount()).isEqualTo(1);
        List<BizPurchasePlanTemplateItem> savedItems = captureSavedItems();
        assertThat(savedItems).hasSize(1);
        BizPurchasePlanTemplateItem copied = savedItems.getFirst();
        assertThat(copied.getTemplateId()).isEqualTo(101L);
        assertThat(copied.getItemName()).isEqualTo("牛排");
        assertThat(copied.getCategoryId()).isEqualTo(3L);
        assertThat(copied.getItemUnitId()).isEqualTo(5L);
        assertThat(copied.getStoreInFridge()).isTrue();
    }

    @Test
    void shouldRejectSavingPlanWithoutItemsAsTemplate() {
        when(planRepository.findByIdAndUser_Id(9L, USER_ID))
                .thenReturn(Optional.of(BizPurchasePlan.builder().id(9L).build()));
        when(planItemRepository.findByPlan_Id(9L)).thenReturn(List.of());

        assertThatThrownBy(() -> templateService.savePlanAsTemplate(
                new SavePlanAsTemplateRequest(9L, "空模板")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.purchasePlanEmptyItems().getMessage());
        verify(templateRepository, never()).save(any(BizPurchasePlanTemplate.class));
    }

    @Test
    void shouldUpdateTemplateByReplacingItems() {
        BizPurchasePlanTemplate template = template(100L, "旧模板");
        when(templateRepository.findByIdAndUser_Id(100L, USER_ID)).thenReturn(Optional.of(template));
        when(templateRepository.existsByUser_IdAndTemplateName(USER_ID, "新模板")).thenReturn(false);
        List<BizPurchasePlanTemplateItem> oldItems = List.of(templateItem("旧物品", true));
        when(templateItemRepository.findByTemplate_Id(100L)).thenReturn(oldItems);
        PurchasePlanTemplateUpdateRequest request = new PurchasePlanTemplateUpdateRequest(
                "新模板", "更新场景", List.of(itemRequest("新物品", null)));

        PurchasePlanTemplateVO result = templateService.updateTemplate(100L, request);

        assertThat(template.getTemplateName()).isEqualTo("新模板");
        assertThat(template.getSceneDesc()).isEqualTo("更新场景");
        assertThat(template.getItemCount()).isEqualTo(1);
        assertThat(result.getItems().getFirst().getStoreInFridge()).isTrue();
        verify(templateItemRepository).deleteAll(oldItems);
        List<BizPurchasePlanTemplateItem> newItems = captureSavedItems();
        assertThat(newItems).extracting(BizPurchasePlanTemplateItem::getItemName)
                .containsExactly("新物品");
        verify(templateRepository).save(template);
    }

    @Test
    void shouldRejectDuplicateNameOnUpdateBeforeDeletingItems() {
        BizPurchasePlanTemplate template = template(100L, "旧模板");
        when(templateRepository.findByIdAndUser_Id(100L, USER_ID)).thenReturn(Optional.of(template));
        when(templateRepository.existsByUser_IdAndTemplateName(USER_ID, "重复模板")).thenReturn(true);
        PurchasePlanTemplateUpdateRequest request = new PurchasePlanTemplateUpdateRequest(
                "重复模板", null, List.of(itemRequest("牛奶", true)));

        assertThatThrownBy(() -> templateService.updateTemplate(100L, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.purchasePlanTemplateNameExists().getMessage());
        verify(templateItemRepository, never()).findByTemplate_Id(100L);
        verify(templateItemRepository, never()).deleteAll(any());
    }

    @Test
    void shouldDeleteOwnedTemplateAndItsItems() {
        BizPurchasePlanTemplate template = template(100L, "每周采购");
        List<BizPurchasePlanTemplateItem> items = List.of(templateItem("牛奶", true));
        when(templateRepository.findByIdAndUser_Id(100L, USER_ID)).thenReturn(Optional.of(template));
        when(templateItemRepository.findByTemplate_Id(100L)).thenReturn(items);

        templateService.deleteTemplate(100L);

        verify(templateItemRepository).deleteAll(items);
        verify(templateRepository).delete(template);
    }

    @Test
    void shouldGetAndListTemplatesWithLatestFirstSort() {
        BizPurchasePlanTemplate template = template(100L, "每周采购");
        when(templateRepository.findByIdAndUser_Id(100L, USER_ID)).thenReturn(Optional.of(template));
        when(templateRepository.findByUser_Id(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(template));
        when(templateItemRepository.findByTemplate_Id(100L))
                .thenReturn(List.of(templateItem("牛奶", true)));

        PurchasePlanTemplateVO detail = templateService.getTemplate(100L);
        List<PurchasePlanTemplateVO> list = templateService.listTemplates();

        assertThat(detail.getItems()).extracting(item -> item.getItemName()).containsExactly("牛奶");
        assertThat(list).extracting(PurchasePlanTemplateVO::getId).containsExactly(100L);
        ArgumentCaptor<Sort> sortCaptor = ArgumentCaptor.forClass(Sort.class);
        verify(templateRepository).findByUser_Id(eq(USER_ID), sortCaptor.capture());
        assertThat(sortCaptor.getValue().getOrderFor("createTime").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void shouldUseValidatedFridgeAndTemplateDataToCreatePlan() {
        BizPurchasePlanTemplate template = template(100L, "每周采购");
        template.setSceneDesc("家庭补货");
        when(templateRepository.findByIdAndUser_Id(100L, USER_ID)).thenReturn(Optional.of(template));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(20L, USER_ID))
                .thenReturn(Optional.of(BizFridge.builder().id(20L).build()));
        when(templateItemRepository.findByTemplate_Id(100L))
                .thenReturn(List.of(templateItem("牛奶", false)));
        when(purchasePlanService.createPlan(any(PurchasePlanCreateRequest.class), eq(PurchasePlanSource.TEMPLATE)))
                .thenReturn(PurchasePlanVO.builder().id(500L).build());

        PurchasePlanVO result = templateService.useTemplate(
                100L, new UseTemplateRequest(20L, " "));

        assertThat(result.getId()).isEqualTo(500L);
        ArgumentCaptor<PurchasePlanCreateRequest> requestCaptor =
                ArgumentCaptor.forClass(PurchasePlanCreateRequest.class);
        verify(purchasePlanService).createPlan(requestCaptor.capture(), eq(PurchasePlanSource.TEMPLATE));
        PurchasePlanCreateRequest planRequest = requestCaptor.getValue();
        assertThat(planRequest.getFridgeId()).isEqualTo(20L);
        assertThat(planRequest.getPlanName()).isEqualTo("每周采购");
        assertThat(planRequest.getSceneDesc()).isEqualTo("家庭补货");
        assertThat(planRequest.getItems()).hasSize(1);
        assertThat(planRequest.getItems().getFirst().getItemName()).isEqualTo("牛奶");
        assertThat(planRequest.getItems().getFirst().getStoreInFridge()).isFalse();
    }

    @Test
    void shouldRejectTemplateUseWithFridgeOutsideCurrentOwner() {
        when(templateRepository.findByIdAndUser_Id(100L, USER_ID))
                .thenReturn(Optional.of(template(100L, "每周采购")));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(20L, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> templateService.useTemplate(
                100L, new UseTemplateRequest(20L, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.fridgeNotFound().getMessage());
        verify(templateItemRepository, never()).findByTemplate_Id(anyLong());
        verifyNoInteractions(purchasePlanService);
    }

    private PurchasePlanItemCreateRequest itemRequest(String name, Boolean storeInFridge) {
        return new PurchasePlanItemCreateRequest(name, 3L, BigDecimal.ONE, 5L, storeInFridge);
    }

    private BizPurchasePlanTemplate template(Long id, String name) {
        return BizPurchasePlanTemplate.builder()
                .id(id)
                .templateName(name)
                .sceneDesc("测试场景")
                .itemCount(1)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .build();
    }

    private BizPurchasePlanTemplateItem templateItem(String name, boolean storeInFridge) {
        BizPurchasePlanTemplateItem item = BizPurchasePlanTemplateItem.builder()
                .itemName(name)
                .plannedNum(BigDecimal.ONE)
                .sortOrder(0)
                .storeInFridge(storeInFridge)
                .build();
        item.setTemplateId(100L);
        item.setCategoryId(3L);
        item.setItemUnitId(5L);
        return item;
    }

    private BizPurchasePlanItem planItem(String name) {
        BizPurchasePlanItem item = BizPurchasePlanItem.builder()
                .itemName(name)
                .plannedNum(BigDecimal.ONE)
                .storeInFridge(true)
                .build();
        item.setCategoryId(3L);
        item.setItemUnitId(5L);
        return item;
    }

    private List<BizPurchasePlanTemplateItem> captureSavedItems() {
        ArgumentCaptor<Iterable<BizPurchasePlanTemplateItem>> captor = ArgumentCaptor.captor();
        verify(templateItemRepository).saveAll(captor.capture());
        return StreamSupport.stream(captor.getValue().spliterator(), false).toList();
    }
}
