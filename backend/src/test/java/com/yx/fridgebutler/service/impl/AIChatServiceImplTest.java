package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.dto.aichat.AIChatAttachment;
import com.yx.fridgebutler.dto.aichat.AIChatRequest;
import com.yx.fridgebutler.dto.aichat.AIChatWizardContext;
import com.yx.fridgebutler.dto.deepseek.DeepSeekChatRequest;
import com.yx.fridgebutler.dto.item.ItemSearchRequest;
import com.yx.fridgebutler.entity.AiChatMessage;
import com.yx.fridgebutler.entity.AiChatSession;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.enums.ExpActionType;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.AiChatMessageRepository;
import com.yx.fridgebutler.repository.AiChatSessionRepository;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.BizItemUnitRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AchievementSettlementService;
import com.yx.fridgebutler.service.DeepSeekService;
import com.yx.fridgebutler.service.FridgeService;
import com.yx.fridgebutler.service.ItemService;
import com.yx.fridgebutler.vo.aichat.AIChatDataVO;
import com.yx.fridgebutler.vo.aichat.AIChatMessageVO;
import com.yx.fridgebutler.vo.aichat.AIChatSessionVO;
import com.yx.fridgebutler.vo.aichat.CalorieCalculationData;
import com.yx.fridgebutler.vo.fridge.FridgeVO;
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.gamification.BadgeTriggerRequest;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import com.yx.fridgebutler.vo.item.ItemVO;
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
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AIChatServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final String SESSION_ID = "sess_test";
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Mock
    private DeepSeekService deepSeekService;

    @Mock
    private FridgeService fridgeService;

    @Mock
    private ItemService itemService;

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private BizFridgeItemRepository itemRepository;

    @Mock
    private BizItemUnitRepository unitRepository;

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private AiChatSessionRepository sessionRepository;

    @Mock
    private AiChatMessageRepository messageRepository;

    @Mock
    private PromptTemplateLoader promptLoader;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private AchievementSettlementService achievementSettlementService;

    @InjectMocks
    private AIChatServiceImpl aiChatService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("tester", null, List.of()));
        SysUser user = new SysUser();
        user.setId(USER_ID);
        when(userRepository.findByUsername("tester")).thenReturn(Optional.of(user));
        ReflectionTestUtils.setField(aiChatService, "maxHistoryRounds", 2);
        lenient().when(promptLoader.getPrompt(anyString(), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldHandleFridgeListPersistMessagesAndReturnSettlement() {
        prepareChat(List.of());
        when(deepSeekService.chat(any(DeepSeekChatRequest.class)))
                .thenReturn("{\"intent\":\"fridge_list\",\"params\":{},\"confidence\":0.99}");
        when(fridgeService.listMyFridges()).thenReturn(List.of(fridge(1L, "厨房冰箱", 3)));

        AIChatDataVO result = aiChatService.chat(request("我的冰箱有哪些"));

        assertThat(result.getSessionId()).isEqualTo(SESSION_ID);
        assertThat(result.getReply().getMessageType()).isEqualTo("fridge_list");
        assertThat(result.getReply().getText()).contains("1 个冰箱");
        Map<String, Object> data = mapData(result);
        assertThat(data.get("total")).isEqualTo(1);
        assertThat(result.getSuggestions()).containsExactly("查看物品", "临期提醒", "推荐菜谱");
        assertThat(result.getExpGained()).isEqualTo(2);
        assertThat(result.getDailyExpToday()).isEqualTo(20);
        assertThat(result.getCurrentLevel()).isEqualTo(2);
        assertThat(result.getLeveledUp()).isTrue();
        ArgumentCaptor<AiChatMessage> messageCaptor = ArgumentCaptor.forClass(AiChatMessage.class);
        verify(messageRepository, times(2)).save(messageCaptor.capture());
        assertThat(messageCaptor.getAllValues()).extracting(AiChatMessage::getRole)
                .containsExactly("user", "assistant");
        assertThat(messageCaptor.getAllValues().get(0).getContent()).isEqualTo("我的冰箱有哪些");
        assertThat(messageCaptor.getAllValues().get(1).getMessageType()).isEqualTo("fridge_list");
        assertThat(messageCaptor.getAllValues().get(1).getStructuredData()).containsEntry("total", 1);
        assertThat(capturedBadgeTriggers()).extracting(BadgeTriggerRequest::triggerType)
                .containsExactly(BadgeTriggerType.AI_CHAT);
    }

    @Test
    void shouldResolveFridgeNameAndSearchItemsWithFreshness() {
        prepareChat(List.of());
        when(deepSeekService.chat(any(DeepSeekChatRequest.class))).thenReturn(
                "{\"intent\":\"item_list\",\"params\":{\"keyword\":\"鸡蛋\",\"fridgeName\":\"厨房\"},\"confidence\":0.98}");
        when(fridgeService.listMyFridges()).thenReturn(List.of(fridge(1L, "厨房冰箱", 1)));
        ItemVO item = ItemVO.builder()
                .id(10L)
                .fridgeId(1L)
                .itemName("鸡蛋")
                .itemNum(BigDecimal.ONE)
                .unitName("盒")
                .categoryName("蛋奶")
                .storedDate(LocalDate.now(ZONE))
                .productionDate(LocalDate.now(ZONE))
                .shelfLifeDays(10)
                .build();
        when(itemService.searchItems(any(ItemSearchRequest.class))).thenReturn(List.of(item));
        when(fridgeRepository.findAllById(anySet())).thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));

        AIChatDataVO result = aiChatService.chat(request("厨房里还有鸡蛋吗"));

        ArgumentCaptor<ItemSearchRequest> searchCaptor = ArgumentCaptor.forClass(ItemSearchRequest.class);
        verify(itemService).searchItems(searchCaptor.capture());
        assertThat(searchCaptor.getValue().getFridgeId()).isEqualTo(1L);
        assertThat(searchCaptor.getValue().getKeyword()).isEqualTo("鸡蛋");
        assertThat(searchCaptor.getValue().getSortField()).isEqualTo("storedDate");
        assertThat(searchCaptor.getValue().getSortOrder()).isEqualTo("desc");
        Map<String, Object> data = mapData(result);
        assertThat(data.get("keyword")).isEqualTo("鸡蛋");
        List<Map<String, Object>> items = mapList(data.get("items"));
        assertThat(items).hasSize(1);
        assertThat(items.getFirst()).containsEntry("name", "鸡蛋")
                .containsEntry("fridgeName", "厨房冰箱")
                .containsEntry("freshnessLabel", "新鲜")
                .containsEntry("freshnessType", "success");
    }

    @Test
    void shouldReturnEmptyExpiringAlertWithoutQueryingItemsWhenNoFridgeExists() {
        prepareChat(List.of());
        when(deepSeekService.chat(any(DeepSeekChatRequest.class)))
                .thenReturn("{\"intent\":\"expiring_alert\",\"params\":{}}");
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of());

        AIChatDataVO result = aiChatService.chat(request("有什么快过期的"));

        assertThat(result.getReply().getMessageType()).isEqualTo("expiring_alert");
        assertThat(mapData(result)).containsEntry("total", 0)
                .containsEntry("expiredCount", 0)
                .containsEntry("expiringCount", 0);
        verify(itemRepository, never()).findExpiringCandidates(anyList());
    }

    @Test
    void shouldParseRecipeResponseAndCollectRecipeBadgeTrigger() {
        prepareChat(List.of());
        when(deepSeekService.chat(any(DeepSeekChatRequest.class))).thenReturn(
                "{\"intent\":\"recipe_recommend\",\"params\":{}}",
                "{\"recipes\":[{\"name\":\"番茄炒蛋\",\"difficulty\":\"简单\",\"cookTime\":\"10分钟\",\"matchedItems\":[\"番茄\",\"鸡蛋\"],\"missingItems\":[],\"description\":\"家常快手菜\"}],\"text\":\"推荐一道菜：\"}");
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of());

        AIChatDataVO result = aiChatService.chat(request("今天吃什么"));

        assertThat(result.getReply().getMessageType()).isEqualTo("recipe_recommend");
        List<Map<String, Object>> recipes = mapList(mapData(result).get("recipes"));
        assertThat(recipes).hasSize(1);
        assertThat(recipes.getFirst()).containsEntry("name", "番茄炒蛋")
                .containsEntry("matchedItems", List.of("番茄", "鸡蛋"));
        assertThat(capturedBadgeTriggers()).extracting(BadgeTriggerRequest::triggerType)
                .containsExactly(BadgeTriggerType.AI_RECIPE, BadgeTriggerType.AI_CHAT);
    }

    @Test
    void shouldCalculateCaloriesWithoutInventoryContext() {
        prepareChat(List.of());
        when(deepSeekService.chat(any(DeepSeekChatRequest.class))).thenReturn(
                "{\"intent\":\"calorie_calculation\",\"params\":{}}",
                "{\"totalCalories\":520,\"unit\":\"千卡\",\"serving\":\"1人份\",\"items\":[{\"name\":\"鸡蛋\",\"amount\":\"2个\",\"calories\":140,\"icon\":\"🥚\"}],\"nutrition\":{\"protein\":\"15g\",\"carbs\":\"25g\",\"fat\":\"12g\"},\"summary\":\"约520千卡。\"}");
        when(unitRepository.findAllById(anySet())).thenReturn(List.of());
        when(fridgeService.getDefaultFridge()).thenReturn(null);

        AIChatDataVO result = aiChatService.chat(request("番茄炒蛋有多少热量"));

        assertThat(result.getReply().getMessageType()).isEqualTo("calorie_calculation");
        CalorieCalculationData data = (CalorieCalculationData) result.getReply().getData();
        assertThat(data.getTotalCalories()).isEqualTo(520);
        assertThat(data.getItems()).hasSize(1);
        assertThat(data.getItems().getFirst().getName()).isEqualTo("鸡蛋");
        assertThat(data.getNutrition()).containsEntry("protein", "15g");
    }

    @Test
    void shouldBuildSevenDayTrendFromLatestStatistics() {
        prepareChat(List.of());
        when(deepSeekService.chat(any(DeepSeekChatRequest.class))).thenReturn(
                "{\"intent\":\"trend_chart\",\"params\":{\"type\":\"both\",\"days\":7}}");
        List<TakeOutDailyStatisticsVO> takeOutStats = statistics(8, 1);
        List<TakeOutDailyStatisticsVO> addStats = statistics(8, 2);
        when(itemService.getRecent30DaysTakeOutStatistics(isNull())).thenReturn(takeOutStats);
        when(itemService.getRecent30DaysAddStatistics(isNull())).thenReturn(addStats);

        AIChatDataVO result = aiChatService.chat(request("近7天趋势"));

        Map<String, Object> data = mapData(result);
        assertThat(data.get("title")).isEqualTo("近7天趋势");
        assertThat((List<String>) data.get("dates")).containsExactly(
                "12/02", "12/03", "12/04", "12/05", "12/06", "12/07", "12/08");
        List<Map<String, Object>> series = mapList(data.get("series"));
        assertThat(series).extracting(item -> item.get("name")).containsExactly("取出", "入库");
        assertThat((List<Long>) series.get(0).get("counts")).containsExactly(2L, 3L, 4L, 5L, 6L, 7L, 8L);
    }

    @Test
    void shouldBuildHighRiskDeleteFridgeConfirmation() {
        prepareChat(List.of());
        when(deepSeekService.chat(any(DeepSeekChatRequest.class))).thenReturn(
                "{\"intent\":\"action_confirm\",\"params\":{\"action\":\"delete_fridge\",\"targetName\":\"厨房\"}}");
        when(fridgeService.listMyFridges()).thenReturn(List.of(fridge(1L, "厨房冰箱", 3)));

        AIChatDataVO result = aiChatService.chat(request("删除厨房冰箱"));

        assertThat(result.getReply().getMessageType()).isEqualTo("action_confirm");
        assertThat(mapData(result)).containsEntry("targetId", 1L)
                .containsEntry("riskLevel", "high")
                .containsEntry("affectedCount", 3);
        assertThat(result.getSuggestions()).isEmpty();
    }

    @Test
    void shouldFallbackToTextWhenIntentJsonIsInvalid() {
        prepareChat(List.of());
        when(deepSeekService.chat(any(DeepSeekChatRequest.class)))
                .thenReturn("无法解析的响应", "这是普通文本回答");

        AIChatDataVO result = aiChatService.chat(request("你好"));

        assertThat(result.getReply().getMessageType()).isEqualTo("text");
        assertThat(result.getReply().getText()).isEqualTo("这是普通文本回答");
        verify(deepSeekService, times(2)).chat(any(DeepSeekChatRequest.class));
    }

    @Test
    void shouldUseSlidingHistoryWindowNormalizeRolesAndRestoreAttachments() {
        List<AiChatMessage> history = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            history.add(message("user", "旧消息" + i, null));
        }
        history.add(message("user", "最近用户", List.of(Map.of(
                "type", "item", "id", 10L, "name", "鸡蛋", "fridgeName", "厨房冰箱"))));
        history.add(message("ai", "最近助手", null));
        prepareChat(history);
        ReflectionTestUtils.setField(aiChatService, "maxHistoryRounds", 1);
        when(deepSeekService.chat(any(DeepSeekChatRequest.class)))
                .thenReturn("{\"intent\":\"text\",\"params\":{}}", "回答");

        aiChatService.chat(request("继续"));

        ArgumentCaptor<DeepSeekChatRequest> requestCaptor = ArgumentCaptor.forClass(DeepSeekChatRequest.class);
        verify(deepSeekService, times(2)).chat(requestCaptor.capture());
        var messages = requestCaptor.getAllValues().get(0).getMessages();
        assertThat(messages).extracting(message -> message.getRole())
                .containsExactly("system", "user", "assistant", "user");
        assertThat(messages.get(1).getContent()).contains("最近用户", "鸡蛋", "厨房冰箱");
        assertThat(messages.get(2).getContent()).isEqualTo("最近助手");
        assertThat(messages.get(3).getContent()).isEqualTo("继续");
    }

    @Test
    void shouldListSessionsWithShanghaiTime() {
        AiChatSession session = session();
        session.setTitle("库存咨询");
        session.setLastActiveTime(Instant.parse("2026-12-10T08:00:00Z"));
        when(sessionRepository.findByUser_IdAndIsDeletedOrderByLastActiveTimeDesc(USER_ID, (byte) 0))
                .thenReturn(List.of(session));

        List<AIChatSessionVO> result = aiChatService.listSessions();

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getSessionId()).isEqualTo(SESSION_ID);
        assertThat(result.getFirst().getTitle()).isEqualTo("库存咨询");
        assertThat(result.getFirst().getLastActiveTime()).isEqualTo("2026-12-10 16:00:00");
    }

    @Test
    void shouldGetSessionMessagesAfterOwnershipCheck() {
        AiChatSession session = existingSession();
        AiChatMessage message = message("assistant", "回答", null);
        message.setMessageType("text");
        message.setStructuredData(Map.of("key", "value"));
        message.setCreateTime(Instant.parse("2026-12-10T08:00:00Z"));
        when(messageRepository.findBySessionSessionIdOrderByCreateTimeAsc(SESSION_ID))
                .thenReturn(List.of(message));

        List<AIChatMessageVO> result = aiChatService.getSessionMessages(SESSION_ID);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getContent()).isEqualTo("回答");
        assertThat(result.getFirst().getData()).isEqualTo(Map.of("key", "value"));
        assertThat(result.getFirst().getCreateTime()).isEqualTo("2026-12-10 16:00:00");
        assertThat(message.getSessionId()).isEqualTo(session.getSessionId());
    }

    @Test
    void shouldRejectMessagesFromMissingSession() {
        when(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(SESSION_ID, USER_ID, (byte) 0))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> aiChatService.getSessionMessages(SESSION_ID))
                .isInstanceOf(BusinessException.class);
        verify(messageRepository, never()).findBySessionSessionIdOrderByCreateTimeAsc(anyString());
    }

    @Test
    void shouldSoftDeleteOwnedSession() {
        AiChatSession session = existingSession();

        aiChatService.deleteSession(SESSION_ID);

        assertThat(session.getIsDeleted()).isEqualTo((byte) 1);
        verify(sessionRepository).save(session);
    }

    @Test
    void shouldRejectUnauthorizedItemAttachmentBeforeCallingAi() {
        existingSession();
        when(messageRepository.findBySessionSessionIdOrderByCreateTimeAsc(SESSION_ID)).thenReturn(List.of());
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridgeEntity(1L, "我的冰箱")));
        BizFridgeItem otherUsersItem = new BizFridgeItem();
        otherUsersItem.setId(99L);
        otherUsersItem.setFridgeId(2L);
        otherUsersItem.setIsDeleted(false);
        when(itemRepository.findById(99L)).thenReturn(Optional.of(otherUsersItem));
        AIChatRequest request = request("分析这个物品");
        request.setAttachments(List.of(AIChatAttachment.builder().type("item").id(99L).name("鸡蛋").build()));

        assertThatThrownBy(() -> aiChatService.chat(request)).isInstanceOf(BusinessException.class);
        verify(deepSeekService, never()).chat(any(DeepSeekChatRequest.class));
        verify(messageRepository, never()).save(any(AiChatMessage.class));
        verify(achievementSettlementService, never()).settle(
                eq(USER_ID), eq(ExpActionType.AI_CHAT), anyList());
    }

    @Test
    void shouldAdvanceFridgeWizardWithoutCallingAiOrSettlement() {
        prepareWizard();
        AIChatRequest request = request("厨房冰箱");
        request.setWizardContext(AIChatWizardContext.builder()
                .type("fridge_creation")
                .currentStep(0)
                .formData(new LinkedHashMap<>(Map.of("name", "")))
                .build());

        AIChatDataVO result = aiChatService.chat(request);

        assertThat(result.getReply().getMessageType()).isEqualTo("fridge_creation_wizard");
        Map<String, Object> data = mapData(result);
        assertThat(data.get("currentStep")).isEqualTo(1);
        assertThat(data.get("totalSteps")).isEqualTo(6);
        assertThat(data.get("formData")).isEqualTo(Map.of("name", "厨房冰箱"));
        verify(deepSeekService, never()).chat(any(DeepSeekChatRequest.class));
        verify(achievementSettlementService, never()).settle(
                eq(USER_ID), eq(ExpActionType.AI_CHAT), anyList());
    }

    @Test
    void shouldCancelItemWizardWithoutCallingAiOrSettlement() {
        prepareWizard();
        AIChatRequest request = request("取消");
        request.setWizardContext(AIChatWizardContext.builder()
                .type("item_creation")
                .currentStep(2)
                .formData(Map.of("itemName", "鸡蛋"))
                .build());

        AIChatDataVO result = aiChatService.chat(request);

        assertThat(result.getReply().getMessageType()).isEqualTo("text");
        assertThat(result.getReply().getText()).contains("已取消添加物品");
        verify(deepSeekService, never()).chat(any(DeepSeekChatRequest.class));
        verify(achievementSettlementService, never()).settle(
                eq(USER_ID), eq(ExpActionType.AI_CHAT), anyList());
    }

    private AiChatSession prepareChat(List<AiChatMessage> history) {
        AiChatSession session = existingSession();
        when(sessionRepository.findBySessionSessionId(SESSION_ID)).thenReturn(Optional.of(session));
        when(messageRepository.findBySessionSessionIdOrderByCreateTimeAsc(SESSION_ID)).thenReturn(history);
        when(achievementSettlementService.settle(eq(USER_ID), eq(ExpActionType.AI_CHAT), anyList()))
                .thenReturn(settlement());
        return session;
    }

    private AiChatSession prepareWizard() {
        AiChatSession session = existingSession();
        when(sessionRepository.findBySessionSessionId(SESSION_ID)).thenReturn(Optional.of(session));
        when(messageRepository.findBySessionSessionIdOrderByCreateTimeAsc(SESSION_ID)).thenReturn(List.of());
        return session;
    }

    private AiChatSession existingSession() {
        AiChatSession session = session();
        when(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(SESSION_ID, USER_ID, (byte) 0))
                .thenReturn(Optional.of(session));
        return session;
    }

    private static AiChatSession session() {
        AiChatSession session = AiChatSession.builder()
                .sessionId(SESSION_ID)
                .title("测试会话")
                .lastActiveTime(Instant.parse("2026-12-10T08:00:00Z"))
                .isDeleted((byte) 0)
                .build();
        session.setUserId(USER_ID);
        return session;
    }

    private static AiChatMessage message(String role, String content, List<Map<String, Object>> attachments) {
        return AiChatMessage.builder()
                .chatSession(session())
                .role(role)
                .content(content)
                .attachments(attachments)
                .createTime(Instant.parse("2026-12-10T08:00:00Z"))
                .build();
    }

    private static AIChatRequest request(String message) {
        return AIChatRequest.builder().sessionId(SESSION_ID).message(message).build();
    }

    private static FridgeVO fridge(Long id, String name, int itemCount) {
        return FridgeVO.builder()
                .id(id)
                .fridgeName(name)
                .itemCount(itemCount)
                .totalCapacity(300)
                .status(true)
                .isDefault(false)
                .build();
    }

    private static BizFridge fridgeEntity(Long id, String name) {
        BizFridge fridge = new BizFridge();
        fridge.setId(id);
        fridge.setFridgeName(name);
        fridge.setIsDeleted(false);
        return fridge;
    }

    private static AchievementSettlementResult settlement() {
        return AchievementSettlementResult.builder()
                .expGained(2)
                .dailyExpToday(20)
                .dailyExpLimit(150)
                .leveledUp(true)
                .currentLevel(2)
                .level(LevelInfoVO.builder().currentLevel(2).build())
                .badgesUnlocked(List.of())
                .build();
    }

    private static List<TakeOutDailyStatisticsVO> statistics(int days, long initialCount) {
        List<TakeOutDailyStatisticsVO> result = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            result.add(TakeOutDailyStatisticsVO.builder()
                    .date(LocalDate.of(2026, 12, 1).plusDays(i).toString())
                    .count(initialCount + i)
                    .build());
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<BadgeTriggerRequest> capturedBadgeTriggers() {
        ArgumentCaptor<List<BadgeTriggerRequest>> captor = ArgumentCaptor.forClass(List.class);
        verify(achievementSettlementService).settle(eq(USER_ID), eq(ExpActionType.AI_CHAT), captor.capture());
        return captor.getValue();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapData(AIChatDataVO result) {
        return (Map<String, Object>) result.getReply().getData();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> mapList(Object value) {
        return (List<Map<String, Object>>) value;
    }
}
