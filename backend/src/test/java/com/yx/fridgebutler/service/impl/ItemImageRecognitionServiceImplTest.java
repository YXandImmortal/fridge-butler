package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.enums.AiScene;
import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.dto.aimodel.AiModelChatMessage;
import com.yx.fridgebutler.dto.aimodel.AiModelChatRequest;
import com.yx.fridgebutler.vo.item.ItemImageRecognitionItemVO;
import com.yx.fridgebutler.vo.item.ItemImageRecognitionVO;
import com.yx.fridgebutler.entity.BizItemCategory;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.BizUnitType;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.BizItemCategoryRepository;
import com.yx.fridgebutler.repository.BizItemUnitRepository;
import com.yx.fridgebutler.repository.BizUnitTypeRepository;
import com.yx.fridgebutler.service.AiModelService;
import com.yx.fridgebutler.util.UserContextUtil;
import com.yx.fridgebutler.util.UserDailyQuotaLimiter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 物品图片识别服务测试：多模态消息构造、字段校验与收敛、配额与降级。
 */
@ExtendWith(MockitoExtension.class)
class ItemImageRecognitionServiceImplTest {

    private static final Long USER_ID = 7L;

    /** 1x1 透明 PNG 的 base64 */
    private static final String PNG_BASE64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8DwHwAFAAH/q842iQAAAABJRU5ErkJggg==";

    @Mock
    private AiModelService aiModelService;

    @Mock
    private PromptTemplateLoader promptLoader;

    @Mock
    private BizItemCategoryRepository categoryRepository;

    @Mock
    private BizItemUnitRepository unitRepository;

    @Mock
    private BizUnitTypeRepository unitTypeRepository;

    @Mock
    private UserDailyQuotaLimiter imageQuotaLimiter;

    @InjectMocks
    private ItemIntelligenceServiceImpl itemIntelligenceService;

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
    void shouldRecognizeItemsAndSendMultimodalMessage() {
        stubTaxonomy();
        when(imageQuotaLimiter.tryAcquire(USER_ID)).thenReturn(true);
        LocalDate productionDate = LocalDate.now().minusDays(10);
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn("""
                {"valid":true,"message":null,"items":[
                  {"itemName":"牛奶","categoryId":3,"unitId":5,"quantity":2,
                   "productionDate":"%s","shelfLifeDays":180,
                   "storageLocation":"冷藏室","remark":"开封后尽快饮用"}
                ]}
                """.formatted(productionDate));

        ItemImageRecognitionVO result = itemIntelligenceService.recognizeImage(PNG_BASE64, "image/png", 20L);

        assertThat(result.isValid()).isTrue();
        assertThat(result.getItems()).hasSize(1);
        ItemImageRecognitionItemVO item = result.getItems().getFirst();
        assertThat(item.getItemName()).isEqualTo("牛奶");
        assertThat(item.getCategoryName()).isEqualTo("乳制品");
        assertThat(item.getUnitName()).isEqualTo("盒");
        assertThat(item.getUnitTypeName()).isEqualTo("数量");
        assertThat(item.getItemNum()).isEqualByComparingTo("2.00");
        assertThat(item.getProductionDate()).isEqualTo(productionDate);
        assertThat(item.getShelfLifeDays()).isEqualTo(180);
        assertThat(item.getStorageLocation()).isEqualTo("冷藏室");
        assertThat(item.getRemark()).isEqualTo("开封后尽快饮用");
        assertThat(item.getStoredDate()).isEqualTo(LocalDate.now());

        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService).chat(captor.capture());
        assertThat(captor.getValue().getScene()).isEqualTo(AiScene.VISION);
        List<AiModelChatMessage> messages = captor.getValue().getMessages();
        assertThat(messages.getFirst().getContent()).contains("3: 乳制品").contains("5: 盒 (数量)");
        assertThat(messages.get(1).getParts()).hasSize(2);
        assertThat(messages.get(1).getParts().get(0).getType()).isEqualTo("text");
        assertThat(messages.get(1).getParts().get(1).getType()).isEqualTo("image_url");
        assertThat(messages.get(1).getParts().get(1).getImageUrl().getUrl())
                .startsWith("data:image/png;base64,");
    }

    @Test
    void shouldDropItemsWithoutNameAndRejectUnknownIdsOrInvalidFields() {
        stubTaxonomy();
        when(imageQuotaLimiter.tryAcquire(USER_ID)).thenReturn(true);
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn("""
                {"valid":true,"items":[
                  {"itemName":"牛奶","categoryId":999,"unitId":999,"quantity":0,
                   "productionDate":"2099-01-01","shelfLifeDays":-3,
                   "storageLocation":"  ","remark":"  "},
                  {"itemName":"   ","categoryId":3,"unitId":5,"quantity":1}
                ]}
                """);

        ItemImageRecognitionVO result = itemIntelligenceService.recognizeImage(PNG_BASE64, "image/png", null);

        assertThat(result.isValid()).isTrue();
        assertThat(result.getItems()).hasSize(1);
        ItemImageRecognitionItemVO item = result.getItems().getFirst();
        assertThat(item.getItemName()).isEqualTo("牛奶");
        assertThat(item.getCategoryId()).isNull();
        assertThat(item.getCategoryName()).isNull();
        assertThat(item.getUnitId()).isNull();
        assertThat(item.getItemNum()).isEqualByComparingTo("1");
        assertThat(item.getProductionDate()).isNull();
        assertThat(item.getShelfLifeDays()).isNull();
        assertThat(item.getStorageLocation()).isNull();
        assertThat(item.getRemark()).isNull();
    }

    @Test
    void shouldReturnModelMessageWhenNothingRecognized() {
        stubTaxonomy();
        when(imageQuotaLimiter.tryAcquire(USER_ID)).thenReturn(true);
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"valid\":false,\"message\":\"图片中没有识别到可放入冰箱的物品\",\"items\":[]}");

        ItemImageRecognitionVO result = itemIntelligenceService.recognizeImage(PNG_BASE64, "image/png", null);

        assertThat(result.isValid()).isFalse();
        assertThat(result.getItems()).isEmpty();
        assertThat(result.getMessage()).isEqualTo("图片中没有识别到可放入冰箱的物品");
        verify(imageQuotaLimiter, never()).refund(USER_ID);
    }

    @Test
    void shouldRefundQuotaAndDegradeWhenAiCallFails() {
        stubTaxonomy();
        when(imageQuotaLimiter.tryAcquire(USER_ID)).thenReturn(true);
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenThrow(new RuntimeException("AI unavailable"));

        ItemImageRecognitionVO result = itemIntelligenceService.recognizeImage(PNG_BASE64, "image/png", null);

        assertThat(result.isValid()).isFalse();
        assertThat(result.getMessage()).isEqualTo("图片识别服务暂不可用，请稍后重试");
        verify(imageQuotaLimiter).refund(USER_ID);
    }

    @Test
    void shouldPreferDataUriMimeTypeOverDeclaredOne() {
        stubTaxonomy();
        when(imageQuotaLimiter.tryAcquire(USER_ID)).thenReturn(true);
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"valid\":false,\"message\":\"无\",\"items\":[]}");

        itemIntelligenceService.recognizeImage("data:image/png;base64," + PNG_BASE64, "image/jpeg", null);

        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService).chat(captor.capture());
        assertThat(captor.getValue().getMessages().get(1).getParts().get(1).getImageUrl().getUrl())
                .startsWith("data:image/png;base64,");
    }

    @Test
    void shouldRejectUnsupportedMimeTypeWithoutConsumingQuota() {
        assertThatThrownBy(() -> itemIntelligenceService.recognizeImage(PNG_BASE64, "image/gif", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅支持");
        verify(imageQuotaLimiter, never()).tryAcquire(any());
    }

    @Test
    void shouldRejectPayloadNotMatchingDeclaredFormat() {
        assertThatThrownBy(() -> itemIntelligenceService.recognizeImage(PNG_BASE64, "image/jpeg", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("格式不符");
        verify(imageQuotaLimiter, never()).tryAcquire(any());
    }

    @Test
    void shouldRejectWhenDailyQuotaIsExhausted() {
        when(imageQuotaLimiter.tryAcquire(USER_ID)).thenReturn(false);
        when(imageQuotaLimiter.getDailyLimit()).thenReturn(20);

        assertThatThrownBy(() -> itemIntelligenceService.recognizeImage(PNG_BASE64, "image/png", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("每日 20 次");
        verify(aiModelService, never()).chat(any(AiModelChatRequest.class));
    }

    private void stubTaxonomy() {
        when(promptLoader.getRequiredPrompt(eq("item-image-recognition")))
                .thenReturn("分类：\n{{categories}}\n单位：\n{{units}}\n日期：{{today}}");
        when(categoryRepository.findAllByOwner_IdOrSystemDefault(USER_ID))
                .thenReturn(List.of(BizItemCategory.builder()
                        .id(3L).categoryName("乳制品").isDeleted(false).build()));
        when(unitRepository.findAllByOwner_IdOrSystemDefault(USER_ID))
                .thenReturn(List.of(unit()));
        when(unitTypeRepository.findAllById(List.of(6L)))
                .thenReturn(List.of(BizUnitType.builder()
                        .id(6L).unitTypeName("数量").isDeleted(false).build()));
    }

    private BizItemUnit unit() {
        BizItemUnit unit = BizItemUnit.builder().id(5L).unitName("盒").isDeleted(false).build();
        unit.setUnitTypeId(6L);
        return unit;
    }
}
