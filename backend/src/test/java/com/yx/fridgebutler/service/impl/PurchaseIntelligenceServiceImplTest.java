package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.dto.deepseek.DeepSeekChatRequest;
import com.yx.fridgebutler.dto.purchase.PurchaseRecommendRequest;
import com.yx.fridgebutler.dto.purchase.StorageLocationSuggestRequest;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizItemAddRecord;
import com.yx.fridgebutler.entity.BizItemCategory;
import com.yx.fridgebutler.entity.BizItemTakeOutRecord;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.BizUnitType;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.BizItemAddRecordRepository;
import com.yx.fridgebutler.repository.BizItemCategoryRepository;
import com.yx.fridgebutler.repository.BizItemTakeOutRecordRepository;
import com.yx.fridgebutler.repository.BizItemUnitRepository;
import com.yx.fridgebutler.repository.BizUnitTypeRepository;
import com.yx.fridgebutler.service.CapacityStatsService;
import com.yx.fridgebutler.service.DeepSeekService;
import com.yx.fridgebutler.util.UserContextUtil;
import com.yx.fridgebutler.vo.fridge.CapacityStatsVO;
import com.yx.fridgebutler.vo.fridge.FridgeCapacityRateVO;
import com.yx.fridgebutler.vo.purchase.PurchaseRecommendVO;
import com.yx.fridgebutler.vo.purchase.SceneTemplateVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseIntelligenceServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final Long FRIDGE_ID = 20L;

    @Mock
    private DeepSeekService deepSeekService;

    @Mock
    private PromptTemplateLoader promptLoader;

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private BizFridgeItemRepository itemRepository;

    @Mock
    private BizItemAddRecordRepository addRecordRepository;

    @Mock
    private BizItemTakeOutRecordRepository takeOutRecordRepository;

    @Mock
    private BizItemCategoryRepository categoryRepository;

    @Mock
    private BizItemUnitRepository unitRepository;

    @Mock
    private CapacityStatsService capacityStatsService;

    @Mock
    private BizUnitTypeRepository unitTypeRepository;

    @InjectMocks
    private PurchaseIntelligenceServiceImpl purchaseIntelligenceService;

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
    void shouldSkipDailyAiWhenDataIsInsufficient() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        when(addRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(List.of());
        when(takeOutRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(List.of());
        stubBasicData();

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "daily", null, null, null));

        assertThat(result.getSufficientData()).isFalse();
        assertThat(result.getItems()).isEmpty();
        verify(deepSeekService, never()).chat(any(DeepSeekChatRequest.class));
    }

    @Test
    void shouldParseDailyRecommendationAndValidateIds() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of(
                BizFridgeItem.builder().build(), BizFridgeItem.builder().build(), BizFridgeItem.builder().build()));
        when(addRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(List.of(addRecord(), addRecord(), addRecord()));
        when(takeOutRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(List.of(takeOutRecord(), takeOutRecord(), takeOutRecord()));
        stubBasicData();
        when(promptLoader.getPrompt(eq("purchase-daily-recommend"), anyString()))
                .thenReturn("冰箱{{fridgeName}}利用率{{capacityRate}}");
        when(deepSeekService.chat(any(DeepSeekChatRequest.class))).thenReturn("""
                {"sufficientData":true,"tips":["按需采购"],"items":[
                {"itemName":"牛奶","plannedNum":2,"unitId":5,"categoryId":3,"isEssential":true,"storeInFridge":true,"reason":"补货"},
                {"itemName":"未知","plannedNum":0,"unitId":999,"categoryId":999}
                ]}
                """);

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "daily", null, null, null));

        assertThat(result.getSufficientData()).isTrue();
        assertThat(result.getItems()).hasSize(2);
        assertThat(result.getItems().getFirst().getUnitName()).isEqualTo("盒");
        assertThat(result.getItems().getFirst().getCategoryName()).isEqualTo("乳制品");
        assertThat(result.getItems().getFirst().getUnitTypeName()).isEqualTo("数量");
        assertThat(result.getItems().get(1).getUnitId()).isNull();
        assertThat(result.getItems().get(1).getCategoryId()).isNull();
        assertThat(result.getItems().get(1).getPlannedNum()).isEqualByComparingTo("1");
        ArgumentCaptor<DeepSeekChatRequest> captor = ArgumentCaptor.forClass(DeepSeekChatRequest.class);
        verify(deepSeekService).chat(captor.capture());
        assertThat(captor.getValue().getMessages().getFirst().getContent())
                .contains("厨房冰箱").contains("50");
    }

    @Test
    void shouldGenerateSpecialSceneWithTemplateAndEstimatedPeople() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));
        stubBasicData();
        when(promptLoader.getPrompt(eq("scene-hotpot"), isNull())).thenReturn("周末火锅，{{estimatedPeople}}人");
        when(promptLoader.getPrompt(eq("purchase-special-generate"), anyString()))
                .thenReturn("场景：{{sceneDesc}}，人数：{{estimatedPeople}}");
        when(deepSeekService.chat(any(DeepSeekChatRequest.class))).thenReturn("""
                {"sufficientData":true,"tips":[],"items":[
                {"itemName":"牛肉卷","plannedNum":2,"unitId":5,"categoryId":3,"isEssential":true,"storeInFridge":true}
                ]}
                """);

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", null, "hotpot", 4));

        assertThat(result.getSufficientData()).isTrue();
        assertThat(result.getItems().getFirst().getItemName()).isEqualTo("牛肉卷");
        ArgumentCaptor<DeepSeekChatRequest> captor = ArgumentCaptor.forClass(DeepSeekChatRequest.class);
        verify(deepSeekService).chat(captor.capture());
        assertThat(captor.getValue().getMessages().getFirst().getContent())
                .contains("周末火锅，4人").contains("人数：4");
    }

    @Test
    void shouldRejectSpecialSceneWithInvalidPeopleCount() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge()));

        assertThatThrownBy(() -> purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", "火锅", null, 0)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("estimatedPeople 必须大于 0");
        verify(deepSeekService, never()).chat(any(DeepSeekChatRequest.class));
    }

    @Test
    void shouldParseStorageLocationsByIndexAndFallbackOnError() {
        List<StorageLocationSuggestRequest> items = List.of(
                StorageLocationSuggestRequest.builder().itemName("牛奶").categoryName("乳制品").shelfLifeDays(7).build(),
                StorageLocationSuggestRequest.builder().itemName("大米").build());
        when(promptLoader.getPrompt(eq("purchase-settle-storage-location"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(deepSeekService.chat(any(DeepSeekChatRequest.class))).thenReturn("""
                {"locations":[
                {"index":0,"storageLocation":"冷藏室"},
                {"index":1,"storageLocation":null},
                {"index":9,"storageLocation":"冷冻室"}
                ]}
                """);

        List<String> result = purchaseIntelligenceService.suggestStorageLocations(items);

        assertThat(result).containsExactly("冷藏室", null);
        when(deepSeekService.chat(any(DeepSeekChatRequest.class)))
                .thenThrow(new RuntimeException("AI unavailable"));
        assertThat(purchaseIntelligenceService.suggestStorageLocations(items))
                .containsExactly(null, null);
    }

    @Test
    void shouldListAllSceneTemplates() {
        List<SceneTemplateVO> result = purchaseIntelligenceService.listSceneTemplates();

        assertThat(result).extracting(SceneTemplateVO::getCode)
                .containsExactly("hotpot", "bbq", "family", "baby");
        assertThat(result).extracting(SceneTemplateVO::getName)
                .containsExactly("火锅", "烧烤", "家庭聚餐", "宝宝辅食");
    }

    private BizFridge fridge() {
        return BizFridge.builder().id(FRIDGE_ID).fridgeName("厨房冰箱").totalCapacity(100).build();
    }

    private BizItemCategory category() {
        return BizItemCategory.builder().id(3L).categoryName("乳制品").isDeleted(false).build();
    }

    private BizItemUnit unit() {
        BizItemUnit unit = BizItemUnit.builder().id(5L).unitName("盒").isDeleted(false).build();
        unit.setUnitTypeId(6L);
        return unit;
    }

    private BizUnitType unitType() {
        return BizUnitType.builder().id(6L).unitTypeName("数量").isDeleted(false).build();
    }

    private BizItemAddRecord addRecord() {
        return BizItemAddRecord.builder().itemName("牛奶").build();
    }

    private BizItemTakeOutRecord takeOutRecord() {
        return BizItemTakeOutRecord.builder().itemName("牛奶").build();
    }

    private void stubBasicData() {
        when(categoryRepository.findByIsSystemDefaultTrueAndIsDeletedFalse()).thenReturn(List.of(category()));
        when(unitRepository.findByIsSystemDefaultTrueAndIsDeletedFalse()).thenReturn(List.of(unit()));
        when(unitTypeRepository.findAllById(org.mockito.ArgumentMatchers.anySet()))
                .thenReturn(List.of(unitType()));
        when(capacityStatsService.getCapacityStats(FRIDGE_ID)).thenReturn(CapacityStatsVO.builder()
                .avgRate(50)
                .fridgeRates(List.of(FridgeCapacityRateVO.builder()
                        .fridgeId(FRIDGE_ID).rate(50).itemCount(3).build()))
                .build());
    }
}
