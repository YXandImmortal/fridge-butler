package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.dto.aimodel.AiModelChatRequest;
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
import com.yx.fridgebutler.service.AiModelService;
import com.yx.fridgebutler.util.UserContextUtil;
import com.yx.fridgebutler.vo.fridge.CapacityStatsVO;
import com.yx.fridgebutler.vo.fridge.FridgeCapacityRateVO;
import com.yx.fridgebutler.vo.purchase.PurchaseRecommendItemVO;
import com.yx.fridgebutler.vo.purchase.PurchaseRecommendVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * PurchaseIntelligenceServiceImpl 分支与异常路径补充测试。
 */
@ExtendWith(MockitoExtension.class)
class PurchaseIntelligenceServiceImplBranchTest {

    private static final Long USER_ID = 9L;
    private static final Long FRIDGE_ID = 31L;
    private static final String DAILY_PROMPT_KEY = "purchase-daily-recommend";
    private static final String SPECIAL_PROMPT_KEY = "purchase-special-generate";
    private static final String STORAGE_LOCATION_PROMPT_KEY = "purchase-settle-storage-location";

    @Mock
    private AiModelService aiModelService;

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
    }

    @AfterEach
    void tearDown() {
        if (userContext != null) {
            userContext.close();
        }
    }

    private void stubCurrentUser() {
        userContext.when(UserContextUtil::getCurrentUserId).thenReturn(USER_ID);
    }

    // ======================== recommend 入口 ========================

    @Test
    void shouldThrowFridgeNotFoundWhenFridgeMissing() {
        stubCurrentUser();
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> purchaseIntelligenceService.recommend(dailyRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.fridgeNotFound().getMessage());
        verifyNoInteractions(itemRepository, addRecordRepository, takeOutRecordRepository,
                categoryRepository, unitRepository, unitTypeRepository, capacityStatsService,
                promptLoader, aiModelService);
    }

    @Test
    void shouldRejectUnsupportedRecommendMode() {
        stubCurrentUser();
        stubFridge(fridge(100));

        assertThatThrownBy(() -> purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "weekly", null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("不支持的推荐模式：weekly");
        verifyNoInteractions(itemRepository, addRecordRepository, takeOutRecordRepository,
                categoryRepository, unitRepository, unitTypeRepository, capacityStatsService,
                promptLoader, aiModelService);
    }

    // ======================== 存放位置推荐 ========================

    @Test
    void shouldReturnEmptyListWhenStorageLocationItemsNullOrEmpty() {
        assertThat(purchaseIntelligenceService.suggestStorageLocations(null)).isEmpty();
        assertThat(purchaseIntelligenceService.suggestStorageLocations(List.of())).isEmpty();
        verifyNoInteractions(promptLoader, aiModelService);
    }

    @Test
    void shouldFormatStorageItemsAndParseMarkdownLocations() {
        List<StorageLocationSuggestRequest> items = List.of(
                StorageLocationSuggestRequest.builder().itemName("牛奶").categoryName("乳制品").shelfLifeDays(7).build(),
                StorageLocationSuggestRequest.builder().itemName("盐").categoryName("调味").build(),
                StorageLocationSuggestRequest.builder().itemName("速冻水饺").shelfLifeDays(180).build(),
                StorageLocationSuggestRequest.builder().itemName("苹果").categoryName("   ").build());
        when(promptLoader.getRequiredPrompt(eq(STORAGE_LOCATION_PROMPT_KEY))).thenReturn("物品：\n{{items}}");
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn("""
                ```json
                {"locations":[
                {"index":0,"storageLocation":"冷藏室门架"},
                {"index":1,"storageLocation":"冷藏室"},
                {"index":2,"storageLocation":"冷冻室"},
                {"index":3,"storageLocation":"冷藏室抽屉"}
                ]}
                ```
                """);

        List<String> result = purchaseIntelligenceService.suggestStorageLocations(items);

        assertThat(result).containsExactly("冷藏室门架", "冷藏室", "冷冻室", "冷藏室抽屉");
        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService).chat(captor.capture());
        String prompt = captor.getValue().getMessages().getFirst().getContent();
        assertThat(prompt).contains("0. 牛奶（分类：乳制品，保质期：7天）\n"
                + "1. 盐（分类：调味）\n"
                + "2. 速冻水饺（保质期：180天）\n"
                + "3. 苹果\n");
    }

    @Test
    void shouldFallbackToNullLocationsForBlankMalformedOrPartiallyInvalidResponses() {
        List<StorageLocationSuggestRequest> items = List.of(
                StorageLocationSuggestRequest.builder().itemName("牛奶").build(),
                StorageLocationSuggestRequest.builder().itemName("鸡蛋").build(),
                StorageLocationSuggestRequest.builder().itemName("苹果").build());
        when(promptLoader.getRequiredPrompt(eq(STORAGE_LOCATION_PROMPT_KEY))).thenReturn("{{items}}");
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                (String) null,
                "   ",
                "{\"foo\":[]}",
                "{\"locations\":[",
                "{\"locations\":[null,"
                        + "{\"index\":-1,\"storageLocation\":\"冷冻室\"},"
                        + "{\"index\":3,\"storageLocation\":\"冷藏室\"},"
                        + "{\"index\":1,\"storageLocation\":\"  \"},"
                        + "{\"index\":0},"
                        + "{\"index\":2,\"storageLocation\":\"冷藏室抽屉\"}]}");

        // null 响应
        assertThat(purchaseIntelligenceService.suggestStorageLocations(items)).containsExactly(null, null, null);
        // 空白响应
        assertThat(purchaseIntelligenceService.suggestStorageLocations(items)).containsExactly(null, null, null);
        // 缺少 locations 字段
        assertThat(purchaseIntelligenceService.suggestStorageLocations(items)).containsExactly(null, null, null);
        // 非法 JSON
        assertThat(purchaseIntelligenceService.suggestStorageLocations(items)).containsExactly(null, null, null);
        // 混杂 null 项、越界索引、空白位置与缺失字段
        assertThat(purchaseIntelligenceService.suggestStorageLocations(items))
                .containsExactly(null, null, "冷藏室抽屉");
    }

    // ======================== 日常推荐数据预检与降级 ========================

    @Test
    void shouldReturnInsufficientDailyWhenCapacityStatsNullAndAddRecordsNull() {
        stubCurrentUser();
        stubDailyData(fridge(100),
                List.of(fridgeItem("牛奶", null, null), fridgeItem("鸡蛋", null, null), fridgeItem("大米", null, null)),
                null,
                List.of());
        stubBasicData(null, List.of(), List.of(), List.of());

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(dailyRequest());

        assertThat(result.getSufficientData()).isFalse();
        assertThat(result.getInsufficientReason()).contains("当前冰箱数据较少");
        assertThat(result.getTips()).isEmpty();
        assertThat(result.getItems()).isEmpty();
        verifyNoInteractions(promptLoader, aiModelService);
    }

    @Test
    void shouldReturnInsufficientDailyWhenFridgeRatesEmptyAndItemsBelowThreshold() {
        stubCurrentUser();
        stubDailyData(fridge(100),
                List.of(fridgeItem("牛奶", null, null), fridgeItem("鸡蛋", null, null)),
                List.of(addRecord("牛奶", null, null), addRecord("鸡蛋", null, null), addRecord("大米", null, null)),
                List.of(takeOutRecord("牛奶", null, null), takeOutRecord("鸡蛋", null, null),
                        takeOutRecord("大米", null, null)));
        stubBasicData(CapacityStatsVO.builder().avgRate(0).fridgeRates(List.of()).build(),
                List.of(), List.of(), List.of());

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(dailyRequest());

        assertThat(result.getSufficientData()).isFalse();
        assertThat(result.getInsufficientReason()).contains("当前冰箱数据较少");
        assertThat(result.getTips()).isEmpty();
        assertThat(result.getItems()).isEmpty();
        verifyNoInteractions(promptLoader, aiModelService);
    }

    @Test
    void shouldDegradeDailyWhenAiThrowsWithNullFridgeRatesAndEmptyCategoriesUnits() {
        stubCurrentUser();
        stubFridge(fridge(100));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of(
                fridgeItem("牛奶", null, null), fridgeItem("鸡蛋", null, null), fridgeItem("大米", null, null)));
        when(addRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class))).thenReturn(List.of(
                addRecord("牛奶", null, null), addRecord("鸡蛋", null, null), addRecord("大米", null, null)));
        when(takeOutRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class))).thenReturn(List.of(
                takeOutRecord("牛奶", null, null), takeOutRecord("牛奶", null, null),
                takeOutRecord("鸡蛋", null, null)));
        stubBasicData(CapacityStatsVO.builder().avgRate(0).fridgeRates(null).build(),
                List.of(), List.of(), List.of());
        when(promptLoader.getRequiredPrompt(eq(DAILY_PROMPT_KEY)))
                .thenReturn("分类:{{categories}}|单位:{{units}}|高频:{{frequentItems}}");
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenThrow(new RuntimeException("AI down"));

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(dailyRequest());

        assertThat(result.getSufficientData()).isFalse();
        assertThat(result.getInsufficientReason()).isEqualTo("AI 推荐服务暂不可用，请稍后再试或手动创建计划。");
        assertThat(result.getTips()).isEmpty();
        assertThat(result.getItems()).isEmpty();
        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService).chat(captor.capture());
        assertThat(captor.getValue().getMessages().getFirst().getContent())
                .contains("分类:（暂无可用分类）")
                .contains("单位:（暂无可用单位）")
                .contains("高频:牛奶、鸡蛋");
    }

    @Test
    void shouldFormatRichDailyPromptAndParseMarkdownRecommendItems() {
        stubCurrentUser();
        stubFridge(fridge(100));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of(
                fridgeItem("牛奶", "2.50", 5L),
                fridgeItem("盐", null, null),
                fridgeItem("神秘", "3", 999L),
                fridgeItem("空白单位", "1.00", 6L),
                fridgeItem("苹果", "0.50", 7L)));
        when(addRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class))).thenReturn(List.of(
                addRecord("牛奶", "2.0", "盒"),
                addRecord("盐", null, "袋"),
                addRecord("苹果", "1.50", "  "),
                addRecord("神秘", "1", null)));
        when(takeOutRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class))).thenReturn(List.of(
                takeOutRecord("牛奶", "1.0", "盒"),
                takeOutRecord("牛奶", "0.5", "盒"),
                takeOutRecord("牛奶", "1", null),
                takeOutRecord("鸡蛋", null, "  ")));
        stubBasicData(capacityStats(50),
                List.of(category(3L, "乳制品", false), category(4L, "零食", true), category(5L, "调味", null)),
                List.of(unit(5L, "盒", 6L, false), unit(6L, "  ", 6L, false),
                        unit(7L, "个", 6L, true), unit(10L, "包", 8L, false)),
                List.of(unitType(6L, "数量", false), unitType(8L, "包装", true)));
        when(promptLoader.getRequiredPrompt(eq(DAILY_PROMPT_KEY)))
                .thenReturn("库存:{{inventoryList}}入库:{{addRecords}}取出:{{takeOutRecords}}分类:{{categories}}单位:{{units}}");
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn("""
                ```json
                {
                  "sufficientData": true,
                  "tips": ["牛奶库存偏低", null, "   ", " 按需采购 "],
                  "items": [
                    {"itemName":" 牛肉卷 ", "plannedNum":2, "unitId":5, "categoryId":3, "isEssential":true, "storeInFridge":false, "reason":"补货"},
                    {"itemName":"   ", "plannedNum":1, "unitId":5},
                    {"itemName":"鸡蛋", "plannedNum":0, "unitId":999, "categoryId":999},
                    {"itemName":"大米", "plannedNum":-2, "unitId":10, "categoryId":4},
                    {"itemName":"包装单位", "plannedNum":1.50, "unitId":10, "categoryId":5, "storeInFridge":true},
                    {"itemName":"无数量"}
                  ]
                }
                ```
                """);

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(dailyRequest());

        assertThat(result.getSufficientData()).isTrue();
        assertThat(result.getTips()).containsExactly("牛奶库存偏低", "按需采购");
        assertThat(result.getItems()).hasSize(5);

        PurchaseRecommendItemVO first = result.getItems().get(0);
        assertThat(first.getItemName()).isEqualTo("牛肉卷");
        assertThat(first.getPlannedNum()).isEqualByComparingTo("2");
        assertThat(first.getUnitId()).isEqualTo(5L);
        assertThat(first.getUnitName()).isEqualTo("盒");
        assertThat(first.getUnitTypeId()).isEqualTo(6L);
        assertThat(first.getUnitTypeName()).isEqualTo("数量");
        assertThat(first.getCategoryId()).isEqualTo(3L);
        assertThat(first.getCategoryName()).isEqualTo("乳制品");
        assertThat(first.getEssential()).isTrue();
        assertThat(first.getStoreInFridge()).isFalse();
        assertThat(first.getReason()).isEqualTo("补货");

        PurchaseRecommendItemVO second = result.getItems().get(1);
        assertThat(second.getItemName()).isEqualTo("鸡蛋");
        assertThat(second.getPlannedNum()).isEqualByComparingTo("1");
        assertThat(second.getUnitId()).isNull();
        assertThat(second.getUnitName()).isNull();
        assertThat(second.getUnitTypeId()).isNull();
        assertThat(second.getUnitTypeName()).isNull();
        assertThat(second.getCategoryId()).isNull();
        assertThat(second.getCategoryName()).isNull();
        assertThat(second.getEssential()).isNull();
        assertThat(second.getStoreInFridge()).isTrue();

        PurchaseRecommendItemVO third = result.getItems().get(2);
        assertThat(third.getItemName()).isEqualTo("大米");
        assertThat(third.getPlannedNum()).isEqualByComparingTo("1");
        assertThat(third.getUnitId()).isEqualTo(10L);
        assertThat(third.getUnitName()).isEqualTo("包");
        assertThat(third.getUnitTypeId()).isEqualTo(8L);
        assertThat(third.getUnitTypeName()).isNull();
        assertThat(third.getCategoryId()).isNull();
        assertThat(third.getCategoryName()).isNull();
        assertThat(third.getStoreInFridge()).isTrue();

        PurchaseRecommendItemVO fourth = result.getItems().get(3);
        assertThat(fourth.getItemName()).isEqualTo("包装单位");
        assertThat(fourth.getPlannedNum()).isEqualByComparingTo("1.5");
        assertThat(fourth.getUnitId()).isEqualTo(10L);
        assertThat(fourth.getUnitTypeName()).isNull();
        assertThat(fourth.getCategoryId()).isEqualTo(5L);
        assertThat(fourth.getCategoryName()).isEqualTo("调味");

        PurchaseRecommendItemVO fifth = result.getItems().get(4);
        assertThat(fifth.getItemName()).isEqualTo("无数量");
        assertThat(fifth.getPlannedNum()).isEqualByComparingTo("1");
        assertThat(fifth.getUnitId()).isNull();
        assertThat(fifth.getCategoryId()).isNull();

        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService).chat(captor.capture());
        String prompt = captor.getValue().getMessages().getFirst().getContent();
        assertThat(prompt)
                .contains("库存:1. 牛奶 2.5盒\n2. 盐\n3. 神秘 3\n4. 空白单位 1\n5. 苹果 0.5\n")
                .contains("入库:- 牛奶 2盒\n- 盐 0袋\n- 苹果 1.5\n- 神秘 1\n")
                .contains("取出:- 牛奶 1盒\n- 牛奶 0.5盒\n- 牛奶 1\n- 鸡蛋 0\n")
                .contains("3: 乳制品")
                .contains("5: 调味")
                .doesNotContain("4: 零食")
                .contains("5: 盒")
                .contains("10: 包")
                .doesNotContain("7: 个");
    }

    @Test
    void shouldFallbackToEmptyResultForInvalidDailyResponses() {
        stubCurrentUser();
        stubDailyEnoughData();
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                (String) null,
                "   ",
                "{\"items\":[",
                "```json\n```");

        List<PurchaseRecommendVO> results = List.of(
                purchaseIntelligenceService.recommend(dailyRequest()),
                purchaseIntelligenceService.recommend(dailyRequest()),
                purchaseIntelligenceService.recommend(dailyRequest()),
                purchaseIntelligenceService.recommend(dailyRequest()));

        assertThat(results).allSatisfy(result -> {
            assertThat(result.getSufficientData()).isFalse();
            assertThat(result.getInsufficientReason()).isEqualTo("AI 推荐解析失败，请稍后再试。");
            assertThat(result.getTips()).isEmpty();
            assertThat(result.getItems()).isEmpty();
        });
    }

    @Test
    void shouldParseDailySufficientFalseWithReasonAndStringTipsIgnoringItems() {
        stubCurrentUser();
        stubDailyWithResponse("""
                {"sufficientData":false,"insufficientReason":"冰箱太空了","tips":"先买点基础食材",
                 "items":[{"itemName":"不应出现"}]}
                """);

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "DAILY", null, null, null));

        assertThat(result.getSufficientData()).isFalse();
        assertThat(result.getInsufficientReason()).isEqualTo("冰箱太空了");
        assertThat(result.getTips()).containsExactly("先买点基础食材");
        assertThat(result.getItems()).isEmpty();
    }

    @Test
    void shouldParseDailySufficientFalseWithDefaultReasonAndFilteredArrayTips() {
        stubCurrentUser();
        stubDailyWithResponse("""
                {"sufficientData":false,
                 "tips":["多买蔬菜",null,"   ","  水果  "],
                 "items":[{"itemName":"不应出现"}]}
                """);

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(dailyRequest());

        assertThat(result.getSufficientData()).isFalse();
        assertThat(result.getInsufficientReason()).isEqualTo("AI 认为当前数据不足");
        assertThat(result.getTips()).containsExactly("多买蔬菜", "水果");
        assertThat(result.getItems()).isEmpty();
    }

    @Test
    void shouldDefaultSufficientTrueAndEmptyTipsForNullNumericAndBlankTips() {
        stubCurrentUser();
        stubDailyEnoughData();
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{}",
                "{\"tips\":123}",
                "{\"tips\":\"   \"}");

        List<PurchaseRecommendVO> results = List.of(
                purchaseIntelligenceService.recommend(dailyRequest()),
                purchaseIntelligenceService.recommend(dailyRequest()),
                purchaseIntelligenceService.recommend(dailyRequest()));

        assertThat(results).allSatisfy(result -> {
            assertThat(result.getSufficientData()).isTrue();
            assertThat(result.getTips()).isEmpty();
            assertThat(result.getItems()).isEmpty();
        });
    }

    @Test
    void shouldParseDailyEmptyItemsArray() {
        stubCurrentUser();
        stubDailyWithResponse("{\"sufficientData\":true,\"tips\":[],\"items\":[]}");

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(dailyRequest());

        assertThat(result.getSufficientData()).isTrue();
        assertThat(result.getTips()).isEmpty();
        assertThat(result.getItems()).isEmpty();
    }

    // ======================== 特殊场景生成 ========================

    @Test
    void shouldRejectSpecialSceneWithNullZeroOrNegativePeople() {
        stubCurrentUser();
        stubFridge(fridge(100));

        assertThatThrownBy(() -> purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", "火锅", null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("特殊场景模式下 estimatedPeople 必须大于 0");
        assertThatThrownBy(() -> purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", "火锅", null, 0)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("特殊场景模式下 estimatedPeople 必须大于 0");
        assertThatThrownBy(() -> purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "SPECIAL", "火锅", null, -2)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("特殊场景模式下 estimatedPeople 必须大于 0");
        verifyNoInteractions(promptLoader, aiModelService, itemRepository, capacityStatsService);
    }

    @Test
    void shouldRejectSpecialSceneWhenSceneDescBlankAndTemplateMissingOrUnknown() {
        stubCurrentUser();
        stubFridge(fridge(100));

        assertThatThrownBy(() -> purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", null, null, 2)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("场景描述不能为空");
        assertThatThrownBy(() -> purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", "   ", "   ", 2)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("场景描述不能为空");
        assertThatThrownBy(() -> purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", null, "unknown", 2)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("场景描述不能为空");
        verifyNoInteractions(promptLoader, aiModelService, itemRepository, capacityStatsService);
    }

    @Test
    void shouldRejectSpecialSceneWhenTemplatePromptContentMissing() {
        stubCurrentUser();
        stubFridge(fridge(100));
        when(promptLoader.getPrompt(eq("scene-hotpot"))).thenReturn(null);

        assertThatThrownBy(() -> purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", null, "hotpot", 2)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("场景描述不能为空");
        verify(promptLoader).getPrompt(eq("scene-hotpot"));
        verifyNoInteractions(aiModelService, itemRepository, capacityStatsService);
    }

    @Test
    void shouldCombineTemplateAndUserSceneAndUseBothCapacityInfo() {
        stubCurrentUser();
        stubFridge(fridge(100));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID))
                .thenReturn(List.of(fridgeItem("牛奶", "2.00", 5L)));
        stubBasicData(capacityStats(50),
                List.of(category(3L, "乳制品", false)),
                List.of(unit(5L, "盒", 6L, false)),
                List.of(unitType(6L, "数量", false)));
        when(promptLoader.getPrompt(eq("scene-hotpot"))).thenReturn("  周末火锅，{{estimatedPeople}}人  ");
        when(promptLoader.getRequiredPrompt(eq(SPECIAL_PROMPT_KEY))).thenReturn(
                "场景:{{sceneDesc}}|人数:{{estimatedPeople}}|库存:{{inventoryList}}|分类:{{categories}}|单位:{{units}}"
                        + "|容量:{{totalCapacity}}|利用率:{{capacityRate}}|提示:{{capacityHint}}|名称:{{fridgeName}}|日期:{{today}}");
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn("""
                {"sufficientData":true,"tips":"当天购买","items":[
                {"itemName":"牛肉卷","plannedNum":2,"unitId":5,"categoryId":3,"isEssential":true,"storeInFridge":false,"reason":"主材"}
                ]}
                """);

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", "还要买蘸料", "hotpot", 4));

        assertThat(result.getSufficientData()).isTrue();
        assertThat(result.getTips()).containsExactly("当天购买");
        assertThat(result.getItems()).hasSize(1);
        PurchaseRecommendItemVO item = result.getItems().getFirst();
        assertThat(item.getItemName()).isEqualTo("牛肉卷");
        assertThat(item.getUnitName()).isEqualTo("盒");
        assertThat(item.getUnitTypeName()).isEqualTo("数量");
        assertThat(item.getCategoryName()).isEqualTo("乳制品");
        assertThat(item.getEssential()).isTrue();
        assertThat(item.getStoreInFridge()).isFalse();
        assertThat(item.getReason()).isEqualTo("主材");

        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService).chat(captor.capture());
        String prompt = captor.getValue().getMessages().getFirst().getContent();
        assertThat(prompt)
                .contains("场景:周末火锅，4人；用户补充：还要买蘸料")
                .contains("人数:4")
                .contains("库存:1. 牛奶 2盒\n")
                .contains("分类:3: 乳制品")
                .contains("单位:5: 盒")
                .contains("容量:100 升")
                .contains("利用率:50%")
                .contains("提示:冰箱总容量为 100 升，当前容量利用率为 50%。若利用率超过 85%，建议减少新增或优先消耗库存；"
                        + "若超过 95%，请在 tips 中增加\"冰箱容量紧张，建议优先消耗库存\"。")
                .contains("名称:厨房冰箱")
                .contains("日期:" + LocalDate.now());
    }

    @Test
    void shouldUseNoCapacityHintAndEmptyInventoryFallbacksWhenAllMissing() {
        stubCurrentUser();
        stubFridge(fridge(null));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        stubBasicData(null, List.of(), List.of(), List.of());
        when(promptLoader.getRequiredPrompt(eq(SPECIAL_PROMPT_KEY))).thenReturn(
                "总容量:{{totalCapacity}}|利用率:{{capacityRate}}|提示:{{capacityHint}}"
                        + "|库存:{{inventoryList}}|分类:{{categories}}|单位:{{units}}");
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"sufficientData\":true,\"tips\":[],\"items\":[]}");

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", "家庭聚餐", null, 3));

        assertThat(result.getSufficientData()).isTrue();
        assertThat(result.getItems()).isEmpty();
        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService).chat(captor.capture());
        String prompt = captor.getValue().getMessages().getFirst().getContent();
        assertThat(prompt)
                .contains("总容量:未设置")
                .contains("利用率:未统计")
                .contains("提示:冰箱容量信息未维护（总容量未设置、容量利用率未统计），本场景推荐无需考虑容量限制。")
                .contains("库存:（暂无库存）")
                .contains("分类:（暂无可用分类）")
                .contains("单位:（暂无可用单位）");
    }

    @Test
    void shouldUseNoCapacityHintWhenTotalCapacityMissingEvenIfRatePresent() {
        stubCurrentUser();
        stubFridge(fridge(null));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        stubBasicData(capacityStats(70), List.of(), List.of(), List.of());
        when(promptLoader.getRequiredPrompt(eq(SPECIAL_PROMPT_KEY))).thenReturn(
                "总容量:{{totalCapacity}}|利用率:{{capacityRate}}|提示:{{capacityHint}}");
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"sufficientData\":true,\"tips\":[],\"items\":[]}");

        purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", "家庭聚餐", null, 3));

        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService).chat(captor.capture());
        assertThat(captor.getValue().getMessages().getFirst().getContent())
                .contains("总容量:未设置")
                .contains("利用率:未统计")
                .contains("提示:冰箱容量信息未维护（总容量未设置、容量利用率未统计），本场景推荐无需考虑容量限制。");
    }

    @Test
    void shouldRenderUnsetCapacityInDailyPromptWhenTotalCapacityMissing() {
        stubCurrentUser();
        stubDailyData(fridge(null),
                List.of(fridgeItem("牛奶", null, null), fridgeItem("鸡蛋", null, null), fridgeItem("大米", null, null)),
                List.of(addRecord("牛奶", null, null), addRecord("鸡蛋", null, null), addRecord("大米", null, null)),
                List.of(takeOutRecord("牛奶", null, null), takeOutRecord("鸡蛋", null, null), takeOutRecord("大米", null, null)));
        stubBasicData(capacityStats(50), List.of(), List.of(), List.of());
        when(promptLoader.getRequiredPrompt(eq(DAILY_PROMPT_KEY)))
                .thenReturn("总容量:{{totalCapacity}}|利用率:{{capacityRate}}");
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"sufficientData\":true,\"tips\":[],\"items\":[]}");

        purchaseIntelligenceService.recommend(dailyRequest());

        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService).chat(captor.capture());
        assertThat(captor.getValue().getMessages().getFirst().getContent())
                .contains("总容量:未设置")
                .contains("利用率:未统计")
                .doesNotContain("null");
    }

    @Test
    void shouldRenderCapacityValuesInDailyPromptWhenAvailable() {
        stubCurrentUser();
        stubDailyData(fridge(100),
                List.of(fridgeItem("牛奶", null, null), fridgeItem("鸡蛋", null, null), fridgeItem("大米", null, null)),
                List.of(addRecord("牛奶", null, null), addRecord("鸡蛋", null, null), addRecord("大米", null, null)),
                List.of(takeOutRecord("牛奶", null, null), takeOutRecord("鸡蛋", null, null), takeOutRecord("大米", null, null)));
        stubBasicData(capacityStats(50), List.of(), List.of(), List.of());
        when(promptLoader.getRequiredPrompt(eq(DAILY_PROMPT_KEY)))
                .thenReturn("总容量:{{totalCapacity}}|利用率:{{capacityRate}}");
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"sufficientData\":true,\"tips\":[],\"items\":[]}");

        purchaseIntelligenceService.recommend(dailyRequest());

        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService).chat(captor.capture());
        assertThat(captor.getValue().getMessages().getFirst().getContent())
                .contains("总容量:100 升")
                .contains("利用率:50%");
    }

    @Test
    void shouldUseTotalCapacityOnlyHintWhenRateUnavailable() {
        stubCurrentUser();
        stubFridge(fridge(200));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        stubBasicData(null, List.of(), List.of(), List.of());
        when(promptLoader.getRequiredPrompt(eq(SPECIAL_PROMPT_KEY))).thenReturn(
                "总容量:{{totalCapacity}}|利用率:{{capacityRate}}|提示:{{capacityHint}}");
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"sufficientData\":true,\"tips\":[],\"items\":[]}");

        purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", "家庭聚餐", null, 3));

        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService).chat(captor.capture());
        assertThat(captor.getValue().getMessages().getFirst().getContent())
                .contains("总容量:200 升")
                .contains("利用率:未统计")
                .contains("提示:冰箱总容量为 200 升，容量利用率未统计。推荐时可按场景需求采购，"
                        + "但总容量为 200 升，请避免明显超出。");
    }

    @Test
    void shouldDegradeSpecialWhenAiThrows() {
        stubCurrentUser();
        stubFridge(fridge(100));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        stubBasicData(capacityStats(50), List.of(), List.of(), List.of());
        when(promptLoader.getRequiredPrompt(eq(SPECIAL_PROMPT_KEY))).thenReturn("场景:{{sceneDesc}}");
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenThrow(new RuntimeException("AI down"));

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", "家庭聚餐", null, 3));

        assertThat(result.getSufficientData()).isFalse();
        assertThat(result.getInsufficientReason()).isEqualTo("AI 生成服务暂不可用，请稍后再试或手动创建计划。");
        assertThat(result.getTips()).isEmpty();
        assertThat(result.getItems()).isEmpty();
    }

    // ======================== 特殊场景失败如实对外 ========================

    /**
     * 特殊场景下 AI 明确声明数据不足时，应如实返回 false，而不是被后置覆盖成 true。
     */
    @Test
    void shouldReportInsufficientWhenSpecialAiDeclaresInsufficientData() {
        stubCurrentUser();
        stubFridge(fridge(null));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        stubBasicData(null, List.of(), List.of(), List.of());
        when(promptLoader.getRequiredPrompt(eq(SPECIAL_PROMPT_KEY))).thenReturn("场景:{{sceneDesc}}");
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"sufficientData\":false,\"insufficientReason\":\"冰箱太空了\",\"tips\":\"先买点基础食材\","
                        + "\"items\":[{\"itemName\":\"不应出现\"}]}");

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", "家庭聚餐", null, 3));

        assertThat(result.getSufficientData()).isFalse();
        assertThat(result.getInsufficientReason()).isEqualTo("冰箱太空了");
        assertThat(result.getTips()).containsExactly("先买点基础食材");
        assertThat(result.getItems()).isEmpty();
    }

    /**
     * 特殊场景下响应为空或非法 JSON 时，应返回解析失败，而不是伪装成数据充足。
     */
    @Test
    void shouldReportParseFailureForSpecialInsteadOfForcingSufficient() {
        stubCurrentUser();
        stubFridge(fridge(null));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        stubBasicData(null, List.of(), List.of(), List.of());
        when(promptLoader.getRequiredPrompt(eq(SPECIAL_PROMPT_KEY))).thenReturn("场景:{{sceneDesc}}");
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn("   ", "不是 JSON");

        List<PurchaseRecommendVO> results = List.of(
                purchaseIntelligenceService.recommend(
                        new PurchaseRecommendRequest(FRIDGE_ID, "special", "家庭聚餐", null, 3)),
                purchaseIntelligenceService.recommend(
                        new PurchaseRecommendRequest(FRIDGE_ID, "special", "家庭聚餐", null, 3)));

        assertThat(results).allSatisfy(result -> {
            assertThat(result.getSufficientData()).isFalse();
            assertThat(result.getInsufficientReason()).isEqualTo("AI 推荐解析失败，请稍后再试。");
            assertThat(result.getItems()).isEmpty();
        });
    }

    // ======================== 仓储返回 null 的健壮性 ========================

    /**
     * 仓储返回 null 时应归一化为空列表，日常推荐返回"数据不足"而不是抛 NPE。
     */
    @Test
    void shouldTreatNullRepositoryResultsAsEmptyForDailyRecommend() {
        stubCurrentUser();
        stubFridge(fridge(100));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(null);
        when(addRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(null);
        when(takeOutRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(null);
        stubBasicData(null, null, null, null);

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(dailyRequest());

        assertThat(result.getSufficientData()).isFalse();
        assertThat(result.getInsufficientReason()).contains("数据较少");
        verifyNoInteractions(aiModelService);
    }

    /**
     * 特殊场景下仓储返回 null 时同样不应抛 NPE，应正常构建 Prompt 并调用 AI。
     */
    @Test
    void shouldTreatNullRepositoryResultsAsEmptyForSpecialRecommend() {
        stubCurrentUser();
        stubFridge(fridge(null));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(null);
        stubBasicData(null, null, null, null);
        when(promptLoader.getRequiredPrompt(eq(SPECIAL_PROMPT_KEY)))
                .thenReturn("库存:{{inventoryList}}|分类:{{categories}}|单位:{{units}}");
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"sufficientData\":true,\"tips\":[],\"items\":[]}");

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", "家庭聚餐", null, 3));

        assertThat(result.getSufficientData()).isTrue();
        assertThat(result.getItems()).isEmpty();
    }

    // ======================== 私有格式化兜底（当前流程不可达的防御分支） ========================

    @Test
    void shouldReturnEmptyFallbackTextsForDirectlyInvokedFormattingHelpers() throws Exception {
        Method addMethod = PurchaseIntelligenceServiceImpl.class.getDeclaredMethod("formatAddRecords", List.class);
        addMethod.setAccessible(true);
        assertThat(addMethod.invoke(purchaseIntelligenceService, (Object) null)).isEqualTo("（近30天无入库记录）");
        assertThat(addMethod.invoke(purchaseIntelligenceService, List.of())).isEqualTo("（近30天无入库记录）");

        Method takeOutMethod = PurchaseIntelligenceServiceImpl.class
                .getDeclaredMethod("formatTakeOutRecords", List.class);
        takeOutMethod.setAccessible(true);
        assertThat(takeOutMethod.invoke(purchaseIntelligenceService, (Object) null)).isEqualTo("（近30天无取出记录）");
        assertThat(takeOutMethod.invoke(purchaseIntelligenceService, List.of())).isEqualTo("（近30天无取出记录）");

        Method cleanMethod = PurchaseIntelligenceServiceImpl.class.getDeclaredMethod("cleanJsonResponse", String.class);
        cleanMethod.setAccessible(true);
        assertThat(cleanMethod.invoke(purchaseIntelligenceService, (Object) null)).isEqualTo("");
    }

    /**
     * 库存格式化方法的 null 兜底：聚合边界归一化后该分支在主流程中不再出现，仅作防御覆盖。
     */
    @Test
    void shouldReturnEmptyInventoryFallbackForDirectlyInvokedInventoryFormatter() throws Exception {
        Method inventoryMethod = PurchaseIntelligenceServiceImpl.class
                .getDeclaredMethod("formatInventoryList", List.class, java.util.Map.class);
        inventoryMethod.setAccessible(true);

        assertThat(inventoryMethod.invoke(purchaseIntelligenceService, (Object) null, java.util.Map.of()))
                .isEqualTo("（暂无库存）");
    }

    /**
     * 日常推荐提示词模板缺失：与 AI 调用失败一样降级，不调用 AI。
     */
    @Test
    void shouldDegradeDailyWhenPromptTemplateMissing() {
        stubCurrentUser();
        stubDailyData(fridge(100),
                List.of(fridgeItem("牛奶", null, null), fridgeItem("鸡蛋", null, null), fridgeItem("大米", null, null)),
                List.of(addRecord("牛奶", null, null), addRecord("鸡蛋", null, null), addRecord("大米", null, null)),
                List.of(takeOutRecord("牛奶", null, null), takeOutRecord("鸡蛋", null, null), takeOutRecord("大米", null, null)));
        stubBasicData(capacityStats(50), List.of(), List.of(), List.of());
        when(promptLoader.getRequiredPrompt(eq(DAILY_PROMPT_KEY)))
                .thenThrow(BusinessException.aiPromptTemplateMissing(DAILY_PROMPT_KEY));

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(dailyRequest());

        assertThat(result.getSufficientData()).isFalse();
        assertThat(result.getInsufficientReason()).contains("AI 推荐服务暂不可用");
        assertThat(result.getItems()).isEmpty();
        verifyNoInteractions(aiModelService);
    }

    /**
     * 特殊场景提示词模板缺失：与 AI 调用失败一样降级，不调用 AI。
     */
    @Test
    void shouldDegradeSpecialWhenPromptTemplateMissing() {
        stubCurrentUser();
        stubFridge(fridge(100));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of());
        stubBasicData(capacityStats(50), List.of(), List.of(), List.of());
        when(promptLoader.getRequiredPrompt(eq(SPECIAL_PROMPT_KEY)))
                .thenThrow(BusinessException.aiPromptTemplateMissing(SPECIAL_PROMPT_KEY));

        PurchaseRecommendVO result = purchaseIntelligenceService.recommend(
                new PurchaseRecommendRequest(FRIDGE_ID, "special", "家庭聚餐", null, 3));

        assertThat(result.getSufficientData()).isFalse();
        assertThat(result.getInsufficientReason()).contains("AI 生成服务暂不可用");
        verifyNoInteractions(aiModelService);
    }

    // ======================== 辅助方法 ========================

    private PurchaseRecommendRequest dailyRequest() {
        return new PurchaseRecommendRequest(FRIDGE_ID, "daily", null, null, null);
    }

    private void stubFridge(BizFridge fridge) {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge));
    }

    private void stubDailyData(BizFridge fridge,
                               List<BizFridgeItem> items,
                               List<BizItemAddRecord> addRecords,
                               List<BizItemTakeOutRecord> takeOutRecords) {
        stubFridge(fridge);
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(items);
        when(addRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(addRecords);
        when(takeOutRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class)))
                .thenReturn(takeOutRecords);
    }

    private void stubDailyEnoughData() {
        stubFridge(fridge(100));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(FRIDGE_ID)).thenReturn(List.of(
                fridgeItem("鸡蛋", null, null), fridgeItem("牛奶", null, null), fridgeItem("大米", null, null)));
        when(addRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class))).thenReturn(List.of(
                addRecord("鸡蛋", null, null), addRecord("牛奶", null, null), addRecord("大米", null, null)));
        when(takeOutRecordRepository.findByFridge_IdAndCreateTimeAfter(eq(FRIDGE_ID), any(Instant.class))).thenReturn(List.of(
                takeOutRecord("鸡蛋", null, null), takeOutRecord("牛奶", null, null), takeOutRecord("大米", null, null)));
        stubBasicData(capacityStats(50), List.of(), List.of(), List.of());
        when(promptLoader.getRequiredPrompt(eq(DAILY_PROMPT_KEY)))
                .thenReturn("库存:{{inventoryList}}入库:{{addRecords}}取出:{{takeOutRecords}}分类:{{categories}}单位:{{units}}");
    }

    private void stubDailyWithResponse(String response) {
        stubDailyEnoughData();
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(response);
    }

    private void stubBasicData(CapacityStatsVO capacityStats,
                               List<BizItemCategory> categories,
                               List<BizItemUnit> units,
                               List<BizUnitType> unitTypes) {
        when(capacityStatsService.getCapacityStats(FRIDGE_ID)).thenReturn(capacityStats);
        when(categoryRepository.findByIsSystemDefaultTrueAndIsDeletedFalse()).thenReturn(categories);
        when(unitRepository.findByIsSystemDefaultTrueAndIsDeletedFalse()).thenReturn(units);
        when(unitTypeRepository.findAllById(anySet())).thenReturn(unitTypes);
    }

    private CapacityStatsVO capacityStats(int rate) {
        return CapacityStatsVO.builder()
                .avgRate(rate)
                .fridgeRates(List.of(FridgeCapacityRateVO.builder()
                        .fridgeId(FRIDGE_ID).rate(rate).itemCount(3).build()))
                .build();
    }

    private BizFridge fridge(Integer totalCapacity) {
        return BizFridge.builder().id(FRIDGE_ID).fridgeName("厨房冰箱").totalCapacity(totalCapacity).build();
    }

    private BizFridgeItem fridgeItem(String itemName, String itemNum, Long unitId) {
        BizFridgeItem item = BizFridgeItem.builder()
                .itemName(itemName)
                .itemNum(itemNum != null ? new BigDecimal(itemNum) : null)
                .build();
        if (unitId != null) {
            item.setItemUnitId(unitId);
        }
        return item;
    }

    private BizItemAddRecord addRecord(String itemName, String addNum, String unitName) {
        return BizItemAddRecord.builder()
                .itemName(itemName)
                .addNum(addNum != null ? new BigDecimal(addNum) : null)
                .unitName(unitName)
                .build();
    }

    private BizItemTakeOutRecord takeOutRecord(String itemName, String takeOutNum, String unitName) {
        return BizItemTakeOutRecord.builder()
                .itemName(itemName)
                .takeOutNum(takeOutNum != null ? new BigDecimal(takeOutNum) : null)
                .unitName(unitName)
                .build();
    }

    private BizItemCategory category(Long id, String categoryName, Boolean isDeleted) {
        return BizItemCategory.builder().id(id).categoryName(categoryName).isDeleted(isDeleted).build();
    }

    private BizItemUnit unit(Long id, String unitName, Long unitTypeId, Boolean isDeleted) {
        BizItemUnit unit = BizItemUnit.builder().id(id).unitName(unitName).isDeleted(isDeleted).build();
        unit.setUnitTypeId(unitTypeId);
        return unit;
    }

    private BizUnitType unitType(Long id, String unitTypeName, Boolean isDeleted) {
        return BizUnitType.builder().id(id).unitTypeName(unitTypeName).isDeleted(isDeleted).build();
    }
}
