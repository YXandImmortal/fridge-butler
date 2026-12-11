package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.dto.deepseek.DeepSeekChatRequest;
import com.yx.fridgebutler.dto.item.ItemRecommendationResult;
import com.yx.fridgebutler.entity.BizItemCategory;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.BizUnitType;
import com.yx.fridgebutler.repository.BizItemCategoryRepository;
import com.yx.fridgebutler.repository.BizItemUnitRepository;
import com.yx.fridgebutler.repository.BizUnitTypeRepository;
import com.yx.fridgebutler.service.DeepSeekService;
import com.yx.fridgebutler.util.UserContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ItemIntelligenceServiceImplTest {

    private static final Long USER_ID = 7L;

    @Mock
    private DeepSeekService deepSeekService;

    @Mock
    private PromptTemplateLoader promptLoader;

    @Mock
    private BizItemCategoryRepository categoryRepository;

    @Mock
    private BizItemUnitRepository unitRepository;

    @Mock
    private BizUnitTypeRepository unitTypeRepository;

    @InjectMocks
    private ItemIntelligenceServiceImpl itemIntelligenceService;

    private MockedStatic<UserContextUtil> userContext;

    @BeforeEach
    void setUp() {
        userContext = mockStatic(UserContextUtil.class);
        userContext.when(UserContextUtil::getCurrentUserId).thenReturn(USER_ID);
        when(promptLoader.getPrompt(eq("item-recommendation"), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(categoryRepository.findAllByOwner_IdOrSystemDefault(USER_ID))
                .thenReturn(List.of(BizItemCategory.builder()
                        .id(3L).categoryName("乳制品").isDeleted(false).build()));
        when(unitRepository.findAllByOwner_IdOrSystemDefault(USER_ID))
                .thenReturn(List.of(unit()));
        when(unitTypeRepository.findAllById(List.of(6L)))
                .thenReturn(List.of(BizUnitType.builder()
                        .id(6L).unitTypeName("数量").isDeleted(false).build()));
    }

    @AfterEach
    void tearDown() {
        userContext.close();
    }

    @Test
    void shouldReturnValidRecommendationWithResolvedNamesAndPromptData() {
        when(deepSeekService.chat(any(DeepSeekChatRequest.class))).thenReturn("""
                {"valid":true,"itemName":"牛奶","categoryId":3,"unitId":5,
                "storageLocation":"冷藏室","storedDate":"2026-01-02","message":null}
                """);

        ItemRecommendationResult result = itemIntelligenceService.recommend("牛奶", 20L);

        assertThat(result.isValid()).isTrue();
        assertThat(result.getCategoryName()).isEqualTo("乳制品");
        assertThat(result.getUnitName()).isEqualTo("盒");
        assertThat(result.getUnitTypeName()).isEqualTo("数量");
        assertThat(result.getStorageLocation()).isEqualTo("冷藏室");
        assertThat(result.getStoredDate().toString()).isEqualTo("2026-01-02");
        ArgumentCaptor<DeepSeekChatRequest> captor = ArgumentCaptor.forClass(DeepSeekChatRequest.class);
        verify(deepSeekService).chat(captor.capture());
        assertThat(captor.getValue().getMessages().getFirst().getContent())
                .contains("3: 乳制品").contains("5: 盒 (数量)");
    }

    @Test
    void shouldRejectUnknownIdsWithoutFallingBackToInvalidRecommendation() {
        when(deepSeekService.chat(any(DeepSeekChatRequest.class))).thenReturn("""
                {"valid":true,"itemName":"牛奶","categoryId":999,"unitId":999,
                "storageLocation":null,"storedDate":"bad-date"}
                """);

        ItemRecommendationResult result = itemIntelligenceService.recommend("牛奶", null);

        assertThat(result.isValid()).isTrue();
        assertThat(result.getCategoryId()).isNull();
        assertThat(result.getUnitId()).isNull();
        assertThat(result.getCategoryName()).isNull();
        assertThat(result.getUnitName()).isNull();
        assertThat(result.getStoredDate()).isNotNull();
    }

    @Test
    void shouldReturnInvalidMessageAndFallbackWhenAiFails() {
        when(deepSeekService.chat(any(DeepSeekChatRequest.class)))
                .thenReturn("{\"valid\":false,\"message\":\"该物品不适合放入冰箱保存\"}");
        ItemRecommendationResult invalid = itemIntelligenceService.recommend("石头", null);
        assertThat(invalid.isValid()).isFalse();
        assertThat(invalid.getMessage()).isEqualTo("该物品不适合放入冰箱保存");

        when(deepSeekService.chat(any(DeepSeekChatRequest.class)))
                .thenThrow(new RuntimeException("AI unavailable"));
        ItemRecommendationResult fallback = itemIntelligenceService.recommend("牛奶", null);
        assertThat(fallback.isValid()).isFalse();
        assertThat(fallback.getMessage()).isEqualTo("AI 推荐服务暂不可用，请手动填写");
    }

    private BizItemUnit unit() {
        BizItemUnit unit = BizItemUnit.builder().id(5L).unitName("盒").isDeleted(false).build();
        unit.setUnitTypeId(6L);
        return unit;
    }
}
