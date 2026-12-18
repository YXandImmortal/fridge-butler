package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.dto.aichat.AIChatAttachment;
import com.yx.fridgebutler.dto.aichat.AIChatRequest;
import com.yx.fridgebutler.dto.aichat.AIChatWizardContext;
import com.yx.fridgebutler.dto.aimodel.AiModelChatMessage;
import com.yx.fridgebutler.dto.aimodel.AiModelChatRequest;
import com.yx.fridgebutler.entity.AiChatMessage;
import com.yx.fridgebutler.entity.AiChatSession;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizItemUnit;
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
import com.yx.fridgebutler.service.AiModelService;
import com.yx.fridgebutler.service.FridgeService;
import com.yx.fridgebutler.service.ItemService;
import com.yx.fridgebutler.vo.aichat.AIChatDataVO;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyByte;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * AIChatServiceImpl 分支与异常路径补充测试。
 * <p>覆盖点：</p>
 * <ul>
 *   <li>附件上下文构建（buildAttachmentContext）与附件权限校验</li>
 *   <li>会话查找/创建/唯一键冲突恢复（findOrCreateSession、createNewSession、saveUserMessage）</li>
 *   <li>临期提醒聚合、热量计算 Prompt 组装、菜谱推荐 Prompt 组装与降级</li>
 *   <li>趋势图参数归一化与脏日期容忍</li>
 *   <li>冰箱/物品创建向导的逐步状态机（含跳过、取消、必填缺失）</li>
 *   <li>SSE 流式流程：向导、结构化回复、业务异常、未认证、Handler 抛异常降级</li>
 *   <li>意图初始化、物品列表新鲜度分级、会话列表/删除边界</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class AIChatServiceImplBranchTest {

    private static final Long USER_ID = 7L;
    private static final String SESSION_ID = "sess_branch";
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    /** wizardContext.type 取值 */
    private static final String FRIDGE_WIZARD = "fridge_creation";
    private static final String ITEM_WIZARD = "item_creation";
    /** 向导回复的 messageType 取值 */
    private static final String FRIDGE_WIZARD_REPLY = "fridge_creation_wizard";
    private static final String ITEM_WIZARD_REPLY = "item_creation_wizard";

    @Mock
    private AiModelService aiModelService;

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

    private AiChatSession currentSession;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("tester", null, List.of()));
        SysUser user = new SysUser();
        user.setId(USER_ID);
        lenient().when(userRepository.findByUsername("tester")).thenReturn(Optional.of(user));
        lenient().when(userRepository.getReferenceById(anyLong())).thenAnswer(invocation -> {
            SysUser reference = new SysUser();
            reference.setId(invocation.getArgument(0));
            return reference;
        });
        ReflectionTestUtils.setField(aiChatService, "maxHistoryRounds", 10);
        lenient().when(promptLoader.getRequiredPrompt(anyString())).thenReturn("测试提示词");
        // 会话/消息/单位等公共查询统一给出宽松默认值，避免同一方法以不同参数调用时触发 PotentialStubbingProblem
        currentSession = session(SESSION_ID, USER_ID, (byte) 0);
        lenient().when(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(
                anyString(), anyLong(), anyByte())).thenReturn(Optional.of(currentSession));
        lenient().when(sessionRepository.findBySessionSessionId(anyString()))
                .thenReturn(Optional.of(currentSession));
        lenient().when(sessionRepository.save(any(AiChatSession.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(sessionRepository.saveAndFlush(any(AiChatSession.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(messageRepository.findBySessionSessionIdOrderByCreateTimeAsc(anyString()))
                .thenReturn(List.of());
        lenient().when(unitRepository.findAllById(any())).thenReturn(List.of());
        lenient().when(itemRepository.findByFridge_IdAndIsDeletedFalse(anyLong())).thenReturn(List.of());
        lenient().when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(anyLong(), any(Sort.class)))
                .thenReturn(List.of());
        lenient().when(achievementSettlementService.settle(
                anyLong(), any(ExpActionType.class), anyList())).thenReturn(settlement());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ==================== 附件上下文构建 ====================

    /**
     * 冰箱附件：按新鲜度分组输出统计、临期/过期明细与其他物品清单。
     */
    @Test
    void shouldBuildFridgeAttachmentContextWithFreshnessGroups() {
        LocalDate today = LocalDate.now(ZONE);
        BizFridge fridge = fridgeEntity(1L, "厨房冰箱");
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridge));
        when(fridgeRepository.findById(1L)).thenReturn(Optional.of(fridge));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(1L)).thenReturn(List.of(
                item(1L, "牛奶", "1", 11L, 1L, today.minusDays(15), 10),
                item(2L, "酸奶", "2", 11L, 1L, today.minusDays(9), 10),
                item(3L, "面包", "1", 11L, 1L, today.minusDays(6), 10),
                item(4L, "鸡蛋", "10", 11L, 1L, today.minusDays(1), 10),
                item(5L, "食用油", "1", 11L, 1L, today.minusDays(5), 365),
                item(6L, "神秘物品", "1", 11L, 1L, null, 10)));
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"text\",\"params\":{}}", "回答");
        AIChatRequest request = request("冰箱里怎么样");
        request.setAttachments(List.of(AIChatAttachment.builder()
                .type("fridge").id(1L).name("厨房冰箱").build()));

        aiChatService.chat(request);

        String context = intentRequest().getMessages().getLast().getContent();
        assertThat(context)
                .contains("【用户引用的上下文】")
                .contains("- 冰箱：厨房冰箱 (ID: 1)")
                .contains("物品总数：6 件")
                .contains("已过期：1 件")
                .contains("临期：1 件")
                .contains("一般：1 件")
                .contains("新鲜：2 件")
                .contains("未知：1 件")
                .contains("临期/过期物品：")
                .contains("牛奶（剩余：-5 天，已过期）")
                .contains("酸奶（剩余：1 天，临期）")
                .contains("其他物品：面包、鸡蛋、食用油、神秘物品");
    }

    /**
     * 冰箱附件指向已删除/不存在的冰箱时，降级为仅输出附件名称与 ID。
     */
    @Test
    void shouldFallbackToFridgeAttachmentNameWhenFridgeMissing() {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));
        when(fridgeRepository.findById(1L)).thenReturn(Optional.empty());
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"text\",\"params\":{}}", "回答");
        AIChatRequest request = request("看看这个冰箱");
        request.setAttachments(List.of(AIChatAttachment.builder()
                .type("fridge").id(1L).name("厨房冰箱").build()));

        aiChatService.chat(request);

        assertThat(intentRequest().getMessages().getLast().getContent())
                .contains("- 冰箱：厨房冰箱 (ID: 1)")
                .doesNotContain("物品总数");
    }

    /**
     * 物品被删除后，附件上下文降级为名称 + ID。
     */
    @Test
    void shouldFallbackToItemAttachmentNameWhenItemMissing() {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));
        when(itemRepository.findById(10L)).thenReturn(
                Optional.of(item(10L, "鸡蛋", "1", null, 1L, LocalDate.now(ZONE), 10)),
                Optional.empty());
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"text\",\"params\":{}}", "回答");
        AIChatRequest request = request("这个还有多久过期");
        request.setAttachments(List.of(AIChatAttachment.builder()
                .type("item").id(10L).name("鸡蛋").build()));

        aiChatService.chat(request);

        assertThat(intentRequest().getMessages().getLast().getContent())
                .contains("- 物品：鸡蛋 (ID: 10)");
    }

    /**
     * 物品附件：补充数量、单位、生产日期、剩余天数与所属冰箱；
     * 空消息在存在附件时被替换为默认提问。
     */
    @Test
    void shouldDescribeItemAttachmentWithUnitAndFridge() {
        LocalDate today = LocalDate.now(ZONE);
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));
        when(itemRepository.findById(10L))
                .thenReturn(Optional.of(item(10L, "鸡蛋", "1.5", 11L, 1L, today.minusDays(1), 10)));
        when(unitRepository.findById(11L)).thenReturn(Optional.of(unit(11L, "盒", false)));
        when(fridgeRepository.findById(1L)).thenReturn(Optional.of(fridgeEntity(1L, "厨房冰箱")));
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"text\",\"params\":{}}", "回答");
        AIChatRequest request = request("");
        request.setAttachments(List.of(AIChatAttachment.builder()
                .type("item").id(10L).name("鸡蛋").build()));

        aiChatService.chat(request);

        String context = intentRequest().getMessages().getLast().getContent();
        assertThat(context)
                .contains("- 物品：鸡蛋，数量：1.5 盒")
                .contains("生产日期：" + today.minusDays(1))
                .contains("保质期：10 天")
                .contains("剩余：9 天")
                .contains("（新鲜）")
                .contains("所属冰箱：厨房冰箱")
                .contains("请帮我分析一下这些信息。");
    }

    /**
     * 单位被删除且物品无所属冰箱时，上下文省略单位名与冰箱名。
     */
    @Test
    void shouldOmitDeletedUnitNameForAttachmentWithoutFridge() {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));
        when(itemRepository.findById(10L))
                .thenReturn(Optional.of(item(10L, "牛奶", "1.5", 11L, 1L, null, null)));
        when(unitRepository.findById(11L)).thenReturn(Optional.of(unit(11L, "盒", true)));
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"text\",\"params\":{}}", "回答");
        AIChatRequest request = request("这个呢");
        request.setAttachments(List.of(AIChatAttachment.builder()
                .type("item").id(10L).name("牛奶").build()));

        aiChatService.chat(request);

        assertThat(intentRequest().getMessages().getLast().getContent())
                .contains("- 物品：牛奶，数量：1.5 ，所属冰箱：未知")
                .doesNotContain("保质期");
    }

    // ==================== 会话创建与唯一键冲突 ====================

    /**
     * 前端未传 sessionId 时生成新会话，首条消息超过 20 字时标题被截断。
     */
    @Test
    void shouldCreateSessionWithTruncatedTitleWhenSessionIdMissing() {
        when(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(
                anyString(), anyLong(), anyByte())).thenReturn(Optional.empty());
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"text\",\"params\":{}}", "回答");
        String longMessage = "请帮我看看冰箱里都有什么食材并且告诉我哪些快过期了";
        AIChatRequest request = AIChatRequest.builder().message(longMessage).build();

        AIChatDataVO result = aiChatService.chat(request);

        ArgumentCaptor<AiChatSession> captor = ArgumentCaptor.forClass(AiChatSession.class);
        verify(sessionRepository, times(2)).save(captor.capture());
        AiChatSession created = captor.getAllValues().getFirst();
        assertThat(created.getSessionId()).startsWith("sess_").hasSize(21);
        assertThat(created.getTitle()).isEqualTo(longMessage.substring(0, 20) + "...");
        assertThat(created.getIsDeleted()).isEqualTo((byte) 0);
        assertThat(created.getUserId()).isEqualTo(USER_ID);
        assertThat(result.getSessionId()).isEqualTo(created.getSessionId());
    }

    /**
     * 会话唯一键冲突且该 sessionId 属于其他用户时，为当前用户新建会话。
     */
    @Test
    void shouldCreateNewSessionForOtherOwnerAfterUniqueKeyConflict() {
        when(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(
                anyString(), anyLong(), anyByte())).thenReturn(Optional.empty());
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        when(sessionRepository.save(any(AiChatSession.class))).thenAnswer(invocation -> {
            AiChatSession candidate = invocation.getArgument(0);
            if (SESSION_ID.equals(candidate.getSessionId())) {
                throw new DataIntegrityViolationException("uk_ai_chat_session_session_id");
            }
            return candidate;
        });
        AiChatSession otherOwner = session(SESSION_ID, 99L, (byte) 0);
        when(sessionRepository.findBySessionSessionId(SESSION_ID)).thenReturn(Optional.of(otherOwner));
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"text\",\"params\":{}}", "回答");

        AIChatDataVO result = aiChatService.chat(request("并发写入"));

        ArgumentCaptor<AiChatSession> captor = ArgumentCaptor.forClass(AiChatSession.class);
        verify(sessionRepository, times(3)).save(captor.capture());
        AiChatSession recreated = captor.getAllValues().get(1);
        assertThat(recreated.getSessionId()).startsWith("sess_").isNotEqualTo(SESSION_ID);
        assertThat(recreated.getUserId()).isEqualTo(USER_ID);
        // 响应必须返回新建会话 ID，消息必须写入新会话，不得读写他人会话
        assertThat(result.getSessionId()).isEqualTo(recreated.getSessionId());
        assertThat(result.getReply().getText()).isEqualTo("回答");
        ArgumentCaptor<AiChatMessage> messageCaptor = ArgumentCaptor.forClass(AiChatMessage.class);
        verify(messageRepository, times(2)).save(messageCaptor.capture());
        assertThat(messageCaptor.getAllValues()).allSatisfy(saved ->
                assertThat(saved.getSessionId()).isEqualTo(recreated.getSessionId()));
        verify(messageRepository, never()).findBySessionSessionIdOrderByCreateTimeAsc(SESSION_ID);
    }

    /**
     * 唯一键冲突后命中同用户的软删除会话时，复活该会话。
     */
    @Test
    void shouldReviveSoftDeletedSessionAfterUniqueKeyConflict() {
        when(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(
                anyString(), anyLong(), anyByte())).thenReturn(Optional.empty());
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        failFirstSessionSave();
        AiChatSession deleted = session(SESSION_ID, USER_ID, (byte) 1);
        when(sessionRepository.findBySessionSessionId(SESSION_ID)).thenReturn(Optional.of(deleted));
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"text\",\"params\":{}}", "回答");

        aiChatService.chat(request("复活会话"));

        assertThat(deleted.getIsDeleted()).isEqualTo((byte) 0);
        assertThat(deleted.getUpdateTime()).isNotNull();
        verify(sessionRepository).saveAndFlush(deleted);
    }

    /**
     * 唯一键冲突后命中同用户的正常会话时，直接复用，不复活也不新建。
     */
    @Test
    void shouldReuseActiveSessionAfterUniqueKeyConflict() {
        when(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(
                anyString(), anyLong(), anyByte())).thenReturn(Optional.empty());
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        failFirstSessionSave();
        AiChatSession active = session(SESSION_ID, USER_ID, (byte) 0);
        when(sessionRepository.findBySessionSessionId(SESSION_ID)).thenReturn(Optional.of(active));
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"text\",\"params\":{}}", "回答");

        aiChatService.chat(request("复用会话"));

        verify(sessionRepository, never()).saveAndFlush(any(AiChatSession.class));
        assertThat(active.getIsDeleted()).isEqualTo((byte) 0);
    }

    /**
     * 唯一键冲突后仍查不到会话时抛出数据完整性异常（不可静默吞掉）。
     */
    @Test
    void shouldPropagateConflictWhenSessionStillMissing() {
        when(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(
                anyString(), anyLong(), anyByte())).thenReturn(Optional.empty());
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        failFirstSessionSave();
        when(sessionRepository.findBySessionSessionId(SESSION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> aiChatService.chat(request("冲突")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("Session not found after unique key conflict");
        verify(aiModelService, never()).chat(any(AiModelChatRequest.class));
    }

    /**
     * 用户消息落库时保留附件元数据（type/id/name/fridgeId/fridgeName）。
     */
    @Test
    void shouldPersistUserMessageWithAttachmentMetadata() {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));
        when(itemRepository.findById(10L))
                .thenReturn(Optional.of(item(10L, "鸡蛋", "1", null, 1L, null, null)));
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"text\",\"params\":{}}", "回答");
        AIChatRequest request = request("看看这个鸡蛋");
        request.setAttachments(List.of(AIChatAttachment.builder()
                .type("item").id(10L).name("鸡蛋").fridgeId(1L).fridgeName("厨房冰箱").build()));

        aiChatService.chat(request);

        ArgumentCaptor<AiChatMessage> captor = ArgumentCaptor.forClass(AiChatMessage.class);
        verify(messageRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues().getFirst().getAttachments()).containsExactly(
                Map.of("type", "item", "id", 10L, "name", "鸡蛋",
                        "fridgeId", 1L, "fridgeName", "厨房冰箱"));
    }

    // ==================== 临期提醒 ====================

    /**
     * 临期提醒聚合：已过期/临期计数、未临期物品被丢弃、脏数据降级为空单位与未知冰箱。
     */
    @Test
    void shouldAggregateExpiredAndExpiringItems() {
        LocalDate today = LocalDate.now(ZONE);
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"expiring_alert\",\"params\":{}}");
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));
        when(fridgeRepository.findAllById(any())).thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));
        when(itemRepository.findExpiringCandidates(List.of(1L))).thenReturn(List.of(
                item(1L, "牛奶", "2", 11L, 1L, today.minusDays(15), 10),
                item(2L, "酸奶", "1", 12L, 2L, today.minusDays(9), 10),
                item(3L, "苹果", "5", null, 1L, today.minusDays(1), 10)));
        when(unitRepository.findAllById(any())).thenReturn(List.of(
                unit(11L, "盒", false),
                unit(12L, "杯", true)));

        AIChatDataVO result = aiChatService.chat(request("有什么快过期的"));

        Map<String, Object> data = mapData(result);
        assertThat(data).containsEntry("total", 2)
                .containsEntry("expiredCount", 1)
                .containsEntry("expiringCount", 1);
        List<Map<String, Object>> items = mapList(data.get("items"));
        assertThat(items).hasSize(2);
        assertThat(items.get(0))
                .containsEntry("name", "牛奶")
                .containsEntry("unit", "盒")
                .containsEntry("fridgeName", "厨房冰箱")
                .containsEntry("remainingDays", -5)
                .containsEntry("freshnessLabel", "已过期")
                .containsEntry("freshnessType", "danger");
        assertThat(items.get(1))
                .containsEntry("name", "酸奶")
                .containsEntry("unit", "")
                .containsEntry("fridgeName", "未知")
                .containsEntry("remainingDays", 1)
                .containsEntry("freshnessLabel", "临期")
                .containsEntry("freshnessType", "warning");
        assertThat(result.getReply().getText()).contains("发现 2 件需要关注的物品");
    }

    // ==================== 热量计算 ====================

    /**
     * 物品 + 冰箱附件：Prompt 包含明细清单、单位与换算要求。
     */
    @Test
    void shouldBuildCaloriePromptFromAttachments() {
        BizFridgeItem milk = item(10L, "牛奶", "1.5", 11L, 1L, null, null);
        BizFridgeItem egg = item(20L, "鸡蛋", "2", 11L, 1L, null, null);
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));
        when(itemRepository.findById(10L)).thenReturn(Optional.of(milk));
        when(fridgeRepository.findById(1L)).thenReturn(Optional.of(fridgeEntity(1L, "厨房冰箱")));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(1L)).thenReturn(List.of(egg));
        when(unitRepository.findAllById(any())).thenReturn(List.of(unit(11L, "盒", false)));
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"intent\":\"calorie_calculation\",\"params\":{}}",
                "{\"totalCalories\":300,\"unit\":\"千卡\",\"serving\":\"1人份\","
                        + "\"items\":[{\"name\":\"牛奶\",\"amount\":\"1.5盒\",\"calories\":300}],"
                        + "\"nutrition\":{\"protein\":\"8g\"},\"summary\":\"约300千卡\"}");
        AIChatRequest request = request("这些有多少热量");
        request.setAttachments(List.of(
                AIChatAttachment.builder().type("item").id(10L).name("牛奶").build(),
                AIChatAttachment.builder().type("fridge").id(1L).name("厨房冰箱").build()));

        AIChatDataVO result = aiChatService.chat(request);

        String prompt = userPromptAt(1);
        assertThat(prompt)
                .contains("请计算以下食材的热量")
                .contains("- 牛奶：1.5 盒")
                .contains("- 鸡蛋：2 盒")
                .contains("请根据常见经验做单位换算");
        CalorieCalculationData data = (CalorieCalculationData) result.getReply().getData();
        assertThat(data.getTotalCalories()).isEqualTo(300);
        assertThat(result.getReply().getText()).isEqualTo("约300千卡");
    }

    /**
     * 无附件时回落到默认冰箱库存作为热量计算依据。
     */
    @Test
    void shouldUseDefaultFridgeForCaloriePrompt() {
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"intent\":\"calorie_calculation\",\"params\":{}}",
                "{\"totalCalories\":120,\"unit\":\"千卡\",\"items\":[]}");
        when(fridgeService.getDefaultFridge()).thenReturn(fridgeVO(1L, "厨房", 1));
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(1L)).thenReturn(List.of(
                item(20L, "鸡蛋", "2", 11L, 1L, null, null)));
        when(unitRepository.findAllById(any())).thenReturn(List.of(unit(11L, "盒", false)));

        AIChatDataVO result = aiChatService.chat(request("算一下热量"));

        assertThat(userPromptAt(1))
                .contains("请计算默认冰箱「厨房」中以下食材的热量")
                .contains("- 鸡蛋：2 盒");
        assertThat(result.getReply().getText()).isEqualTo("总热量约 120 千卡");
    }

    /**
     * 引用的物品已被删除时跳过该物品；无可用库存时在 Prompt 中提示用户补充信息。
     */
    @Test
    void shouldSkipDeletedItemAttachmentInCaloriePrompt() {
        BizFridgeItem valid = item(10L, "牛奶", "1", null, 1L, null, null);
        BizFridgeItem deleted = item(10L, "牛奶", "1", null, 1L, null, null);
        deleted.setIsDeleted(true);
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));
        when(itemRepository.findById(10L)).thenReturn(
                Optional.of(valid), Optional.of(deleted), Optional.of(deleted));
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"intent\":\"calorie_calculation\",\"params\":{}}",
                "{\"totalCalories\":0,\"unit\":\"千卡\",\"items\":[]}");
        when(fridgeService.getDefaultFridge()).thenReturn(null);
        AIChatRequest request = request("这个多少热量");
        request.setAttachments(List.of(
                AIChatAttachment.builder().type("item").id(10L).name("牛奶").build()));

        aiChatService.chat(request);

        assertThat(userPromptAt(1))
                .contains("用户没有指定具体食材，也没有可用的默认冰箱数据")
                .doesNotContain("请计算以下食材的热量");
    }

    /**
     * 热量 JSON 解析失败时降级为纯文本。
     */
    @Test
    void shouldFallbackToTextWhenCalorieJsonInvalid() {
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"calorie_calculation\",\"params\":{}}", "无法解析的响应");
        when(fridgeService.getDefaultFridge()).thenReturn(null);

        AIChatDataVO result = aiChatService.chat(request("算热量"));

        assertThat(result.getReply().getMessageType()).isEqualTo("text");
        assertThat(result.getReply().getText()).isEqualTo("抱歉，热量计算失败，请稍后再试。");
        assertThat(result.getReply().getData()).isNull();
    }

    // ==================== 菜谱推荐 ====================

    /**
     * 指定食材优先 + 库存补充：Prompt 组装正确，并收集 AI_RECIPE 徽章触发。
     */
    @Test
    void shouldRecommendRecipesUsingSpecifiedAndInventoryItems() {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));
        when(itemRepository.findById(10L))
                .thenReturn(Optional.of(item(10L, "鸡蛋", "1", null, 1L, null, null)));
        when(fridgeRepository.findById(1L)).thenReturn(Optional.of(fridgeEntity(1L, "厨房冰箱")));
        when(itemRepository.searchItems(any(), anyString(), isNull(), isNull(), isNull(), any(Sort.class)))
                .thenReturn(List.of(
                        item(20L, "番茄", "2", null, 1L, null, null),
                        item(21L, "鸡蛋", "6", null, 1L, null, null),
                        item(22L, null, "1", null, 1L, null, null),
                        item(23L, " ", "1", null, 1L, null, null)));
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"intent\":\"recipe_recommend\",\"params\":{}}",
                "{\"recipes\":[{\"name\":\"番茄炒蛋\",\"difficulty\":\"简单\","
                        + "\"cookTime\":\"10分钟\",\"matchedItems\":[\"番茄\",\"鸡蛋\"],"
                        + "\"missingItems\":[],\"description\":\"家常菜\"}],"
                        + "\"text\":\"为你推荐以下菜谱：\"}");
        AIChatRequest request = request("用鸡蛋做什么");
        request.setAttachments(List.of(
                AIChatAttachment.builder().type("item").id(10L).name("鸡蛋").build()));

        AIChatDataVO result = aiChatService.chat(request);

        String prompt = userPromptAt(1);
        assertThat(prompt)
                .contains("用户特别指定了以下食材，请优先基于这些食材推荐菜谱：鸡蛋")
                .contains("用户冰箱中的其他食材还有：")
                .contains("番茄")
                .doesNotContain("用户冰箱目前没有食材");
        List<Map<String, Object>> recipes = mapList(mapData(result).get("recipes"));
        assertThat(recipes).hasSize(1);
        assertThat(recipes.getFirst()).containsEntry("name", "番茄炒蛋");
        assertThat(capturedBadgeTriggers()).extracting(BadgeTriggerRequest::triggerType)
                .containsExactly(BadgeTriggerType.AI_RECIPE, BadgeTriggerType.AI_CHAT);
    }

    /**
     * 菜谱 JSON 解析失败时降级为纯文本，且不收集 AI_RECIPE 徽章。
     */
    @Test
    void shouldFallbackToTextWhenRecipeJsonInvalid() {
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"recipe_recommend\",\"params\":{}}", "不是JSON");

        AIChatDataVO result = aiChatService.chat(request("今天吃什么"));

        assertThat(result.getReply().getMessageType()).isEqualTo("text");
        assertThat(result.getReply().getText()).isEqualTo("抱歉，菜谱推荐生成失败，请稍后再试。");
        assertThat(userPromptAt(1)).contains("用户冰箱目前没有食材");
        assertThat(capturedBadgeTriggers()).extracting(BadgeTriggerRequest::triggerType)
                .containsExactly(BadgeTriggerType.AI_CHAT);
    }

    /**
     * 菜谱提示词带上新鲜度；引用冰箱时库存只取该冰箱。
     */
    @Test
    void shouldIncludeFreshnessAndRestrictInventoryToAttachedFridgeInRecipePrompt() {
        LocalDate today = LocalDate.now(ZONE);
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridgeEntity(1L, "厨房冰箱"), fridgeEntity(2L, "阳台冰箱")));
        when(fridgeRepository.findById(1L)).thenReturn(Optional.of(fridgeEntity(1L, "厨房冰箱")));
        // 牛奶：保质期 7 天、已生产 6 天 → 临期，剩 1 天
        when(itemRepository.findById(10L))
                .thenReturn(Optional.of(item(10L, "牛奶", "1", null, 1L, today.minusDays(6), 7)));
        when(itemRepository.searchItems(eq(List.of(1L)), anyString(), isNull(), isNull(), isNull(), any(Sort.class)))
                .thenReturn(List.of(
                        item(11L, "鸡蛋", "10", null, 1L, null, null),
                        item(12L, "面包", "1", null, 1L, today.minusDays(10), 5)));
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"intent\":\"recipe_recommend\",\"params\":{}}",
                "{\"recipes\":[],\"text\":\"\"}");

        AIChatRequest request = request("用牛奶做菜");
        request.setAttachments(List.of(
                AIChatAttachment.builder().type("item").id(10L).name("牛奶").build(),
                AIChatAttachment.builder().type("fridge").id(1L).name("厨房冰箱").build()));

        aiChatService.chat(request);

        String prompt = userPromptAt(1);
        assertThat(prompt)
                .contains("牛奶（临期，剩 1 天）")
                .contains("面包（已过期，超期 5 天）")
                .contains("鸡蛋")
                .contains("括号内为新鲜度");
    }
    // ==================== 趋势图 ====================

    /**
     * 取出趋势：30 天不截断，脏日期降级为空字符串。
     */
    @Test
    void shouldBuildTakeOutTrendWithInvalidDateEntry() {
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"trend_chart\",\"params\":{\"type\":\"take_out\",\"days\":30}}");
        when(itemService.getRecent30DaysTakeOutStatistics(isNull()))
                .thenReturn(List.of(stat("2026-12-01", 1), stat("bad-date", 2)));

        AIChatDataVO result = aiChatService.chat(request("近30天取出趋势"));

        Map<String, Object> data = mapData(result);
        assertThat(data.get("title")).isEqualTo("近30天趋势");
        assertThat((List<String>) data.get("dates")).containsExactly("12/01", "");
        List<Map<String, Object>> series = mapList(data.get("series"));
        assertThat(series).extracting(item -> item.get("name")).containsExactly("取出");
        assertThat((List<Long>) series.getFirst().get("counts")).containsExactly(1L, 2L);
        assertThat(result.getReply().getText()).contains("近 30 天的取出趋势");
        verify(itemService, never()).getRecent30DaysAddStatistics(isNull());
    }

    /**
     * 入库趋势：days 为非数字时按 7 天处理，不查询取出统计。
     */
    @Test
    void shouldBuildAddTrendWhenDaysIsNotNumber() {
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"trend_chart\",\"params\":{\"type\":\"add\",\"days\":\"7\"}}");
        when(itemService.getRecent30DaysAddStatistics(isNull()))
                .thenReturn(List.of(stat("2026-12-05", 3)));

        AIChatDataVO result = aiChatService.chat(request("入库趋势"));

        Map<String, Object> data = mapData(result);
        assertThat(data.get("title")).isEqualTo("近7天趋势");
        assertThat((List<String>) data.get("dates")).containsExactly("12/05");
        List<Map<String, Object>> series = mapList(data.get("series"));
        assertThat(series).extracting(item -> item.get("name")).containsExactly("入库");
        verify(itemService, never()).getRecent30DaysTakeOutStatistics(isNull());
    }

    /**
     * days 非法（非 7/30）时归一化为 7 天并只保留最后 7 条统计。
     */
    @Test
    void shouldNormalizeUnsupportedDayRangeToSeven() {
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"trend_chart\",\"params\":{\"type\":\"both\",\"days\":14}}");
        when(itemService.getRecent30DaysTakeOutStatistics(isNull())).thenReturn(statistics(10, 1));
        when(itemService.getRecent30DaysAddStatistics(isNull())).thenReturn(statistics(9, 5));

        AIChatDataVO result = aiChatService.chat(request("近14天趋势"));

        Map<String, Object> data = mapData(result);
        assertThat(data.get("title")).isEqualTo("近7天趋势");
        assertThat((List<String>) data.get("dates")).hasSize(7).first().isEqualTo("12/04");
        List<Map<String, Object>> series = mapList(data.get("series"));
        assertThat((List<Long>) series.get(0).get("counts")).first().isEqualTo(4L);
        assertThat((List<Long>) series.get(1).get("counts")).hasSize(7);
    }

    // ==================== 动作确认 ====================

    /**
     * 目标冰箱名称匹配不到时返回提示文本，而不是确认卡片。
     */
    @Test
    void shouldReturnNotFoundTextForUnknownFridgeTarget() {
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"intent\":\"action_confirm\",\"params\":{\"action\":\"delete_fridge\",\"targetName\":\"阳台\"}}");
        when(fridgeService.listMyFridges()).thenReturn(List.of(fridgeVO(1L, "厨房冰箱", 3)));

        AIChatDataVO result = aiChatService.chat(request("删除阳台冰箱"));

        assertThat(result.getReply().getMessageType()).isEqualTo("text");
        assertThat(result.getReply().getText()).contains("没有找到名称包含「阳台」的冰箱");
    }

    /**
     * 删除空冰箱：风险等级为中，提示不带清空数量。
     */
    @Test
    void shouldAskConfirmationForEmptyFridgeWithMediumRisk() {
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"intent\":\"action_confirm\",\"params\":{\"action\":\"delete_fridge\",\"targetName\":\"厨房\"}}");
        when(fridgeService.listMyFridges()).thenReturn(List.of(fridgeVO(1L, "厨房冰箱", 0)));

        AIChatDataVO result = aiChatService.chat(request("删除厨房冰箱"));

        assertThat(mapData(result))
                .containsEntry("targetId", 1L)
                .containsEntry("targetName", "厨房冰箱")
                .containsEntry("riskLevel", "medium")
                .containsEntry("affectedCount", 0);
        assertThat(result.getReply().getText()).contains("该操作不可撤销。");
    }

    /**
     * 清空过期物品没有可执行的接口：返回文本说明，不出确认卡片。
     */
    @Test
    void shouldReturnUnsupportedTextForClearExpired() {
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"intent\":\"action_confirm\",\"params\":{\"action\":\"clear_expired\",\"targetName\":\"\"}}");

        AIChatDataVO result = aiChatService.chat(request("清空过期的"));

        assertThat(result.getReply().getMessageType()).isEqualTo("text");
        assertThat(result.getReply().getData()).isNull();
        assertThat(result.getReply().getText()).contains("暂不支持该操作");
    }

    /**
     * 未支持的 action 返回文本说明，不出确认卡片。
     */
    @Test
    void shouldReturnUnsupportedTextForUnsupportedAction() {
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"intent\":\"action_confirm\",\"params\":{\"action\":\"delete_item\",\"targetName\":\"鸡蛋\"}}");

        AIChatDataVO result = aiChatService.chat(request("删除鸡蛋"));

        assertThat(result.getReply().getMessageType()).isEqualTo("text");
        assertThat(result.getReply().getText()).contains("暂不支持该操作");
    }

    /**
     * 多台冰箱名称都包含关键词时不出卡片，列出候选让用户确认。
     */
    @Test
    void shouldAskToSpecifyFridgeWhenMultipleNamesMatch() {
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"intent\":\"action_confirm\",\"params\":{\"action\":\"delete_fridge\",\"targetName\":\"厨房\"}}");
        when(fridgeService.listMyFridges()).thenReturn(List.of(
                fridgeVO(1L, "厨房冰箱", 3), fridgeVO(2L, "厨房小冰箱", 1)));

        AIChatDataVO result = aiChatService.chat(request("删除厨房冰箱"));

        assertThat(result.getReply().getMessageType()).isEqualTo("text");
        assertThat(result.getReply().getText())
                .contains("有多台冰箱的名称包含「厨房」")
                .contains("厨房冰箱")
                .contains("厨房小冰箱");
    }

    /**
     * 精确同名优先于包含匹配，避免删错冰箱。
     */
    @Test
    void shouldPreferExactNameMatchOverContains() {
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"intent\":\"action_confirm\",\"params\":{\"action\":\"delete_fridge\",\"targetName\":\"厨房\"}}");
        when(fridgeService.listMyFridges()).thenReturn(List.of(
                fridgeVO(2L, "厨房冰箱", 3), fridgeVO(1L, "厨房", 1)));

        AIChatDataVO result = aiChatService.chat(request("删除厨房"));

        assertThat(mapData(result))
                .containsEntry("targetId", 1L)
                .containsEntry("targetName", "厨房")
                .containsEntry("riskLevel", "high");
    }

    /**
     * 没有给出冰箱名称时不查库，直接提示用户说明。
     */
    @Test
    void shouldAskForFridgeNameWhenTargetNameBlank() {
        when(aiModelService.chat(any(AiModelChatRequest.class))).thenReturn(
                "{\"intent\":\"action_confirm\",\"params\":{\"action\":\"delete_fridge\",\"targetName\":\"  \"}}");

        AIChatDataVO result = aiChatService.chat(request("删除冰箱"));

        assertThat(result.getReply().getMessageType()).isEqualTo("text");
        assertThat(result.getReply().getText()).contains("请说明要删除哪一台冰箱");
    }

    /**
     * 意图识别提示词模板缺失时请求直接失败，由启动自检的 ERROR 日志定位。
     */
    @Test
    void shouldFailChatWhenIntentPromptTemplateMissing() {
        when(promptLoader.getRequiredPrompt(eq("intent-recognition")))
                .thenThrow(BusinessException.aiPromptTemplateMissing("intent-recognition"));

        assertThatThrownBy(() -> aiChatService.chat(request("你好")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("intent-recognition");
        verifyNoInteractions(aiModelService);
    }

    // ==================== 意图初始化 ====================

    /**
     * 意图为创建冰箱时返回第 0 步空表单。
     */
    @Test
    void shouldInitializeFridgeWizardFromIntent() {
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"fridge_creation_wizard\",\"params\":{}}");

        AIChatDataVO result = aiChatService.chat(request("帮我创建一个冰箱"));

        Map<String, Object> data = mapData(result);
        assertThat(result.getReply().getMessageType()).isEqualTo(FRIDGE_WIZARD_REPLY);
        assertThat(data).containsEntry("currentStep", 0).containsEntry("totalSteps", 6);
        assertThat(formDataOf(result))
                .containsEntry("name", "")
                .containsEntry("isDefault", false)
                .containsEntry("address", "")
                .containsEntry("remark", "")
                .containsEntry("fridgeTypeId", null);
        assertThat(currentInputOf(result)).containsEntry("field", "name").containsEntry("type", "text");
        assertThat(result.getReply().getText()).isEqualTo("好的，让我们开始创建冰箱吧！");
    }

    /**
     * 意图为添加物品时，请求中的 fridgeId 写入初始表单。
     */
    @Test
    void shouldInitializeItemWizardFromIntentWithFridgeId() {
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"item_creation_wizard\",\"params\":{}}");
        AIChatRequest request = request("帮我添加一个物品");
        request.setFridgeId(5L);

        AIChatDataVO result = aiChatService.chat(request);

        Map<String, Object> data = mapData(result);
        assertThat(result.getReply().getMessageType()).isEqualTo(ITEM_WIZARD_REPLY);
        assertThat(data).containsEntry("currentStep", 0).containsEntry("totalSteps", 7);
        assertThat(formDataOf(result)).containsEntry("fridgeId", 5L).containsEntry("itemName", "");
        assertThat(currentInputOf(result)).containsEntry("type", "text")
                .containsEntry("placeholder", "例如：鸡蛋、牛奶");
    }

    // ==================== 冰箱创建向导 ====================

    /**
     * 冰箱向导全流程：名称 → 类型 → 容量 → 默认 → 地址 → 确认。
     * 向导必须不触发 LLM 与统一奖励结算。
     */
    @Test
    void shouldAdvanceFridgeWizardThroughAllSteps() {
        AIChatDataVO step1 = aiChatService.chat(
                wizardRequest(FRIDGE_WIZARD, 0, formData("name", ""), "厨房冰箱"));
        assertThat(mapData(step1)).containsEntry("currentStep", 1).containsEntry("totalSteps", 6);
        assertThat(formDataOf(step1)).containsEntry("name", "厨房冰箱");
        assertThat(currentInputOf(step1)).containsEntry("field", "fridgeTypeId")
                .containsEntry("type", "select");
        assertThat(step1.getSuggestions()).isEmpty();

        AIChatDataVO stillType = aiChatService.chat(
                wizardRequest(FRIDGE_WIZARD, 1, formDataOf(step1), ""));
        assertThat(mapData(stillType)).containsEntry("currentStep", 1);
        assertThat(stillType.getReply().getText()).isEqualTo("请选择冰箱类型。");

        Map<String, Object> withType = formDataOf(stillType);
        withType.put("fridgeTypeId", 2);
        AIChatDataVO step2 = aiChatService.chat(
                wizardRequest(FRIDGE_WIZARD, 1, withType, ""));
        assertThat(mapData(step2)).containsEntry("currentStep", 2);
        assertThat(currentInputOf(step2)).containsEntry("field", "totalCapacity")
                .containsEntry("type", "number");

        AIChatDataVO step3 = aiChatService.chat(
                wizardRequest(FRIDGE_WIZARD, 2, formDataOf(step2), "总容量 300 升"));
        assertThat(mapData(step3)).containsEntry("currentStep", 3);
        assertThat(formDataOf(step3)).containsEntry("totalCapacity", 300);
        assertThat(currentInputOf(step3)).containsEntry("field", "isDefault")
                .containsEntry("type", "switch");

        Map<String, Object> withoutDefault = new LinkedHashMap<>(formDataOf(step3));
        withoutDefault.remove("isDefault");
        AIChatDataVO step4 = aiChatService.chat(
                wizardRequest(FRIDGE_WIZARD, 3, withoutDefault, "是的"));
        assertThat(mapData(step4)).containsEntry("currentStep", 4);
        assertThat(formDataOf(step4)).containsEntry("isDefault", false);
        assertThat(currentInputOf(step4)).containsEntry("field", "address");

        Map<String, Object> withoutAddress = new LinkedHashMap<>(formDataOf(step4));
        withoutAddress.remove("address");
        withoutAddress.remove("remark");
        AIChatDataVO step5 = aiChatService.chat(
                wizardRequest(FRIDGE_WIZARD, 4, withoutAddress, "北京市朝阳区"));
        assertThat(mapData(step5)).containsEntry("currentStep", 5)
                .doesNotContainKey("currentInput");
        assertThat(formDataOf(step5)).containsEntry("address", "").containsEntry("remark", "");

        AIChatDataVO done = aiChatService.chat(
                wizardRequest(FRIDGE_WIZARD, 5, formDataOf(step5), "确认"));
        assertThat(done.getReply().getMessageType()).isEqualTo("text");
        assertThat(done.getReply().getText()).contains("请点击确认创建按钮完成创建");
        assertThat(done.getReply().getData()).isNull();

        verify(aiModelService, never()).chat(any(AiModelChatRequest.class));
        verify(achievementSettlementService, never()).settle(
                anyLong(), any(ExpActionType.class), anyList());
        verify(messageRepository, times(14)).save(any(AiChatMessage.class));
    }

    /**
     * 可选字段支持"跳过"：容量、默认、地址与备注。
     */
    @Test
    void shouldSkipOptionalFridgeWizardFields() {
        AIChatDataVO capacity = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 2,
                formData("name", "冰箱", "fridgeTypeId", 2, "totalCapacity", 300), "跳过"));
        assertThat(formDataOf(capacity)).containsEntry("totalCapacity", null);
        assertThat(mapData(capacity)).containsEntry("currentStep", 3);

        AIChatDataVO defaultOption = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 3,
                formData("name", "冰箱", "isDefault", true), "不用填"));
        assertThat(formDataOf(defaultOption)).containsEntry("isDefault", false);
        assertThat(mapData(defaultOption)).containsEntry("currentStep", 4);

        AIChatDataVO address = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 4,
                formData("name", "冰箱", "address", "家", "remark", "备注"), "略过"));
        assertThat(formDataOf(address)).containsEntry("address", "").containsEntry("remark", "");
        assertThat(mapData(address)).containsEntry("currentStep", 5);

        verify(aiModelService, never()).chat(any(AiModelChatRequest.class));
        verify(achievementSettlementService, never()).settle(
                anyLong(), any(ExpActionType.class), anyList());
    }

    /**
     * 必填项缺失时停留在当前步骤：空名称、类型未选择（含非数字类型值）。
     */
    @Test
    void shouldKeepFridgeWizardStepWhenRequiredInputMissing() {
        AIChatDataVO blankName = aiChatService.chat(
                wizardRequest(FRIDGE_WIZARD, 0, formData("name", ""), ""));
        assertThat(mapData(blankName)).containsEntry("currentStep", 0).containsEntry("totalSteps", 6);
        assertThat(blankName.getReply().getText()).isEqualTo("冰箱名称不能为空哦，请给它取个名字吧。");

        AIChatDataVO wrongType = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 1,
                formData("name", "冰箱", "fridgeTypeId", "2"), ""));
        assertThat(mapData(wrongType)).containsEntry("currentStep", 1);
        assertThat(wrongType.getReply().getText()).isEqualTo("请选择冰箱类型。");
    }

    /**
     * 取消意图直接结束向导。
     */
    @Test
    void shouldCancelFridgeWizard() {
        AIChatDataVO result = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 2,
                formData("name", "冰箱"), "退出"));

        assertThat(result.getReply().getMessageType()).isEqualTo("text");
        assertThat(result.getReply().getText()).isEqualTo("已取消创建冰箱，有什么其他可以帮你的吗？");
        verify(aiModelService, never()).chat(any(AiModelChatRequest.class));
    }

    // ==================== 物品创建向导 ====================

    /**
     * 物品向导全流程：名称 → 分类 → 数量单位 → 存放位置 → 保质期 → 备注 → 确认。
     * 向导必须不触发 LLM 与统一奖励结算。
     */
    @Test
    void shouldAdvanceItemWizardThroughAllSteps() {
        AIChatDataVO step1 = aiChatService.chat(
                wizardRequest(ITEM_WIZARD, 0, formData("itemName", ""), "鸡蛋"));
        assertThat(mapData(step1)).containsEntry("currentStep", 1).containsEntry("totalSteps", 7);
        assertThat(formDataOf(step1)).containsEntry("itemName", "鸡蛋");
        assertThat(currentInputOf(step1)).containsEntry("field", "categoryId")
                .containsEntry("type", "select");
        assertThat(step1.getSuggestions()).isEmpty();

        AIChatDataVO stillCategory = aiChatService.chat(
                wizardRequest(ITEM_WIZARD, 1, formDataOf(step1), ""));
        assertThat(mapData(stillCategory)).containsEntry("currentStep", 1);
        assertThat(stillCategory.getReply().getText()).isEqualTo("请选择物品的分类。");

        Map<String, Object> withCategory = formDataOf(stillCategory);
        withCategory.put("categoryId", 3);
        AIChatDataVO step2 = aiChatService.chat(
                wizardRequest(ITEM_WIZARD, 1, withCategory, ""));
        assertThat(mapData(step2)).containsEntry("currentStep", 2);
        assertThat(currentInputOf(step2)).containsEntry("type", "combined_unit");

        AIChatDataVO stillUnit = aiChatService.chat(
                wizardRequest(ITEM_WIZARD, 2, formDataOf(step2), ""));
        assertThat(mapData(stillUnit)).containsEntry("currentStep", 2);
        assertThat(stillUnit.getReply().getText()).isEqualTo("请填写数量并选择单位。");

        Map<String, Object> withUnit = formDataOf(stillUnit);
        withUnit.put("itemNum", 12);
        withUnit.put("itemUnitId", 5);
        AIChatDataVO step3 = aiChatService.chat(
                wizardRequest(ITEM_WIZARD, 2, withUnit, ""));
        assertThat(mapData(step3)).containsEntry("currentStep", 3);
        assertThat(currentInputOf(step3)).containsEntry("field", "storageLocation");

        Map<String, Object> withoutStorage = new LinkedHashMap<>(formDataOf(step3));
        withoutStorage.remove("storageLocation");
        AIChatDataVO step4 = aiChatService.chat(
                wizardRequest(ITEM_WIZARD, 3, withoutStorage, "冷藏室"));
        assertThat(mapData(step4)).containsEntry("currentStep", 4);
        assertThat(formDataOf(step4)).containsEntry("storageLocation", "");
        assertThat(currentInputOf(step4)).containsEntry("type", "combined_date_number");

        Map<String, Object> withoutDate = new LinkedHashMap<>(formDataOf(step4));
        withoutDate.remove("productionDate");
        withoutDate.remove("shelfLifeDays");
        AIChatDataVO step5 = aiChatService.chat(
                wizardRequest(ITEM_WIZARD, 4, withoutDate, "2026-12-01"));
        assertThat(mapData(step5)).containsEntry("currentStep", 5);
        assertThat(currentInputOf(step5)).containsEntry("type", "textarea");

        Map<String, Object> withoutRemark = new LinkedHashMap<>(formDataOf(step5));
        withoutRemark.remove("remark");
        AIChatDataVO step6 = aiChatService.chat(
                wizardRequest(ITEM_WIZARD, 5, withoutRemark, "备注内容"));
        assertThat(mapData(step6)).containsEntry("currentStep", 6).doesNotContainKey("currentInput");
        assertThat(formDataOf(step6)).containsEntry("remark", "");
        assertThat(step6.getReply().getText()).isEqualTo("请确认以下信息，无误后点击确认添加：");

        AIChatDataVO done = aiChatService.chat(
                wizardRequest(ITEM_WIZARD, 6, formDataOf(step6), "确认"));
        assertThat(done.getReply().getMessageType()).isEqualTo("text");
        assertThat(done.getReply().getText()).contains("请点击确认添加按钮完成添加");

        verify(aiModelService, never()).chat(any(AiModelChatRequest.class));
        verify(achievementSettlementService, never()).settle(
                anyLong(), any(ExpActionType.class), anyList());
        verify(messageRepository, times(18)).save(any(AiChatMessage.class));
    }

    /**
     * 物品向导可选字段跳过：存放位置、生产日期/保质期、备注。
     */
    @Test
    void shouldSkipOptionalItemWizardFields() {
        AIChatDataVO storage = aiChatService.chat(wizardRequest(ITEM_WIZARD, 3,
                formData("itemName", "鸡蛋", "storageLocation", "冷藏室"), "跳过"));
        assertThat(formDataOf(storage)).containsEntry("storageLocation", "");
        assertThat(mapData(storage)).containsEntry("currentStep", 4);

        AIChatDataVO shelfLife = aiChatService.chat(wizardRequest(ITEM_WIZARD, 4,
                formData("itemName", "鸡蛋", "productionDate", "2026-12-01", "shelfLifeDays", 10), "skip"));
        assertThat(formDataOf(shelfLife)).containsEntry("productionDate", null)
                .containsEntry("shelfLifeDays", null);
        assertThat(mapData(shelfLife)).containsEntry("currentStep", 5);

        AIChatDataVO remark = aiChatService.chat(wizardRequest(ITEM_WIZARD, 5,
                formData("itemName", "鸡蛋", "remark", "旧备注"), "算了"));
        assertThat(formDataOf(remark)).containsEntry("remark", "");
        assertThat(mapData(remark)).containsEntry("currentStep", 6);

        verify(aiModelService, never()).chat(any(AiModelChatRequest.class));
        verify(achievementSettlementService, never()).settle(
                anyLong(), any(ExpActionType.class), anyList());
    }

    /**
     * 物品向导必填缺失：空名称、缺数量/单位。
     */
    @Test
    void shouldKeepItemWizardStepWhenRequiredFieldsMissing() {
        AIChatDataVO blankName = aiChatService.chat(
                wizardRequest(ITEM_WIZARD, 0, formData("itemName", ""), ""));
        assertThat(mapData(blankName)).containsEntry("currentStep", 0);
        assertThat(blankName.getReply().getText())
                .isEqualTo("物品名称不能为空哦，请告诉我你想添加什么物品？");

        AIChatDataVO missingUnit = aiChatService.chat(wizardRequest(ITEM_WIZARD, 2,
                formData("itemName", "鸡蛋", "itemNum", 1), ""));
        assertThat(mapData(missingUnit)).containsEntry("currentStep", 2);
        assertThat(missingUnit.getReply().getText()).isEqualTo("请填写数量并选择单位。");
    }

    /**
     * 取消意图（"停止"）直接结束物品向导。
     */
    @Test
    void shouldCancelItemWizard() {
        AIChatDataVO result = aiChatService.chat(wizardRequest(ITEM_WIZARD, 3,
                formData("itemName", "鸡蛋"), "停止"));

        assertThat(result.getReply().getMessageType()).isEqualTo("text");
        assertThat(result.getReply().getText()).isEqualTo("已取消添加物品，有什么其他可以帮你的吗？");
        verify(aiModelService, never()).chat(any(AiModelChatRequest.class));
    }

    // ==================== SSE 流式流程 ====================

    /**
     * 流式向导：推送 text + card + done + reward，但不调用 LLM。
     */
    @Test
    void shouldStreamWizardWithoutCallingLlm() throws Exception {
        SseEmitter emitter = mock(SseEmitter.class);
        CountDownLatch completed = latchOnComplete(emitter);
        AIChatRequest request = wizardRequest(ITEM_WIZARD, 0, formData("itemName", ""), "鸡蛋");

        aiChatService.streamChat(request, emitter);

        assertThat(completed.await(5, TimeUnit.SECONDS)).as("SSE 应完成").isTrue();
        verify(emitter, times(4)).send(any(SseEmitter.SseEventBuilder.class));
        verify(emitter).complete();
        verify(aiModelService, never()).chat(any(AiModelChatRequest.class));
        verify(aiModelService, never()).chatStream(any(AiModelChatRequest.class), any());
        verify(messageRepository, times(2)).save(any(AiChatMessage.class));
        // 流式向导仍会推送奖励事件（与 chat() 向导路径不同）
        verify(achievementSettlementService).settle(
                eq(USER_ID), eq(ExpActionType.AI_CHAT), anyList());
    }

    /**
     * 流式流程中附件越权：推送 error 事件并以异常结束，不落库、不结算。
     */
    @Test
    void shouldSendStreamErrorWhenAttachmentForbidden() throws Exception {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));
        SseEmitter emitter = mock(SseEmitter.class);
        CountDownLatch failed = latchOnError(emitter);
        AIChatRequest request = request("分析这个冰箱");
        request.setAttachments(List.of(AIChatAttachment.builder()
                .type("fridge").id(99L).name("别人的冰箱").build()));

        aiChatService.streamChat(request, emitter);

        assertThat(failed.await(5, TimeUnit.SECONDS)).as("SSE 应以异常结束").isTrue();
        verify(emitter).send(any(SseEmitter.SseEventBuilder.class));
        verify(emitter).completeWithError(any(BusinessException.class));
        verify(messageRepository, never()).save(any(AiChatMessage.class));
        verify(achievementSettlementService, never()).settle(
                anyLong(), any(ExpActionType.class), anyList());
    }

    /**
     * 未认证时同步推送错误事件，不进入异步流程。
     */
    @Test
    void shouldSendStreamErrorWhenUnauthenticated() throws Exception {
        SecurityContextHolder.clearContext();
        SseEmitter emitter = mock(SseEmitter.class);
        CountDownLatch failed = latchOnError(emitter);

        aiChatService.streamChat(request("你好"), emitter);

        assertThat(failed.await(5, TimeUnit.SECONDS)).isTrue();
        verify(emitter).send(any(SseEmitter.SseEventBuilder.class));
        verify(sessionRepository, never()).save(any(AiChatSession.class));
        verify(aiModelService, never()).chat(any(AiModelChatRequest.class));
    }

    /**
     * 业务 Handler 抛非业务异常时降级为兜底文本，并继续完成 done/reward。
     */
    @Test
    void shouldStreamFallbackReplyWhenHandlerThrows() throws Exception {
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"fridge_list\",\"params\":{}}");
        when(fridgeService.listMyFridges()).thenThrow(new IllegalStateException("查询失败"));
        SseEmitter emitter = mock(SseEmitter.class);
        CountDownLatch completed = latchOnComplete(emitter);

        aiChatService.streamChat(request("我的冰箱"), emitter);

        assertThat(completed.await(5, TimeUnit.SECONDS)).isTrue();
        verify(emitter, times(4)).send(any(SseEmitter.SseEventBuilder.class));
        ArgumentCaptor<AiChatMessage> captor = ArgumentCaptor.forClass(AiChatMessage.class);
        verify(messageRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues().get(1).getContent())
                .isEqualTo("抱歉，处理你的请求时出了点问题，请稍后再试。");
        verify(achievementSettlementService).settle(
                eq(USER_ID), eq(ExpActionType.AI_CHAT), anyList());
    }

    // ==================== 物品列表新鲜度与权限边界 ====================

    /**
     * 物品列表的新鲜度分级：过期/临期/一般/新鲜/长保质期/未知。
     */
    @Test
    void shouldComputeAllFreshnessLabelsForItemList() {
        LocalDate today = LocalDate.now(ZONE);
        when(aiModelService.chat(any(AiModelChatRequest.class)))
                .thenReturn("{\"intent\":\"item_list\",\"params\":{}}");
        when(itemService.searchItems(any())).thenReturn(List.of(
                itemVO(1L, 1L, "牛奶", today.minusDays(40), 10),
                itemVO(2L, 1L, "酸奶", today.minusDays(9), 10),
                itemVO(3L, 1L, "面包", today.minusDays(6), 10),
                itemVO(4L, 1L, "鸡蛋", today.minusDays(1), 10),
                itemVO(5L, 1L, "食用油", today.minusDays(5), 365),
                itemVO(6L, null, "神秘物品", null, null)));
        when(fridgeRepository.findAllById(any())).thenReturn(List.of(fridgeEntity(1L, "厨房冰箱")));

        AIChatDataVO result = aiChatService.chat(request("冰箱里有什么"));

        List<Map<String, Object>> items = mapList(mapData(result).get("items"));
        assertThat(items).extracting(item -> item.get("freshnessLabel"))
                .containsExactly("已过期", "临期", "一般", "新鲜", "长保质期", "未知");
        assertThat(items.get(1)).containsEntry("freshnessType", "warning");
        assertThat(items.get(2)).containsEntry("freshnessType", "primary");
        assertThat(items.get(3)).containsEntry("freshnessType", "success");
        assertThat(items.get(5)).containsEntry("fridgeName", "未知")
                .containsEntry("freshnessType", "info");
        assertThat(result.getReply().getText()).isEqualTo("找到 6 个物品：");
    }

    /**
     * 安全上下文中的用户已不存在：直接抛 userNotFound，不落库。
     */
    @Test
    void shouldRejectChatWhenUserMissing() {
        when(userRepository.findByUsername("tester")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> aiChatService.chat(request("你好")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.userNotFound().getMessage());
        verify(sessionRepository, never()).save(any(AiChatSession.class));
    }

    /**
     * 无认证信息时抛认证失败。
     */
    @Test
    void shouldRejectChatWhenUnauthenticated() {
        SecurityContextHolder.clearContext();

        assertThatThrownBy(() -> aiChatService.chat(request("你好")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.authFailed().getMessage());
        verify(aiModelService, never()).chat(any(AiModelChatRequest.class));
    }

    /**
     * 会话列表对空最后活跃时间保持 null，不做时区格式化。
     */
    @Test
    void shouldListSessionsWithNullLastActiveTime() {
        AiChatSession session = session(SESSION_ID, USER_ID, (byte) 0);
        session.setTitle(null);
        session.setLastActiveTime(null);
        when(sessionRepository.findByUser_IdAndIsDeletedOrderByLastActiveTimeDesc(USER_ID, (byte) 0))
                .thenReturn(List.of(session));

        List<AIChatSessionVO> result = aiChatService.listSessions();

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getLastActiveTime()).isNull();
        assertThat(result.getFirst().getTitle()).isNull();
    }

    /**
     * 删除不存在的会话：抛 notFound，不写库。
     */
    @Test
    void shouldRejectDeleteOfMissingSession() {
        when(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(
                eq(SESSION_ID), eq(USER_ID), eq((byte) 0))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> aiChatService.deleteSession(SESSION_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.notFound().getMessage());
        verify(sessionRepository, never()).save(any(AiChatSession.class));
    }

    // ==================== 测试辅助 ====================

    /**
     * 模拟唯一键冲突：仅第一次 save 抛数据完整性异常，收尾的会话更新时间保存仍可成功。
     */
    private void failFirstSessionSave() {
        AtomicInteger saveCalls = new AtomicInteger();
        when(sessionRepository.save(any(AiChatSession.class))).thenAnswer(invocation -> {
            if (saveCalls.getAndIncrement() == 0) {
                throw new DataIntegrityViolationException("uk_ai_chat_session_session_id");
            }
            return invocation.getArgument(0);
        });
    }

    private AiModelChatRequest intentRequest() {
        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService, times(2)).chat(captor.capture());
        return captor.getAllValues().getFirst();
    }

    /**
     * 取第 index 次调用 LLM 时发送的最后一条（用户）消息内容。
     */
    private String userPromptAt(int index) {
        ArgumentCaptor<AiModelChatRequest> captor = ArgumentCaptor.forClass(AiModelChatRequest.class);
        verify(aiModelService, times(2)).chat(captor.capture());
        List<AiModelChatMessage> messages = captor.getAllValues().get(index).getMessages();
        return messages.getLast().getContent();
    }

    private static AIChatRequest request(String message) {
        return AIChatRequest.builder().sessionId(SESSION_ID).message(message).build();
    }

    private static AIChatRequest wizardRequest(String type, Integer step,
                                               Map<String, Object> formData, String message) {
        return AIChatRequest.builder()
                .sessionId(SESSION_ID)
                .message(message)
                .wizardContext(AIChatWizardContext.builder()
                        .type(type)
                        .currentStep(step)
                        .formData(formData)
                        .build())
                .build();
    }

    private static Map<String, Object> formData(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private static AiChatSession session(String sessionId, Long userId, byte isDeleted) {
        AiChatSession session = AiChatSession.builder()
                .sessionId(sessionId)
                .title("测试会话")
                .lastActiveTime(Instant.parse("2026-12-10T08:00:00Z"))
                .isDeleted(isDeleted)
                .build();
        session.setUserId(userId);
        return session;
    }

    private static BizFridge fridgeEntity(Long id, String name) {
        BizFridge fridge = new BizFridge();
        fridge.setId(id);
        fridge.setFridgeName(name);
        fridge.setIsDeleted(false);
        return fridge;
    }

    private static BizFridgeItem item(Long id, String name, String num, Long unitId, Long fridgeId,
                                      LocalDate productionDate, Integer shelfLifeDays) {
        BizFridgeItem item = new BizFridgeItem();
        item.setId(id);
        item.setItemName(name);
        item.setItemNum(new BigDecimal(num));
        item.setItemUnitId(unitId);
        item.setFridgeId(fridgeId);
        item.setProductionDate(productionDate);
        item.setShelfLifeDays(shelfLifeDays);
        item.setIsDeleted(false);
        return item;
    }

    private static BizItemUnit unit(Long id, String name, boolean deleted) {
        BizItemUnit unit = new BizItemUnit();
        unit.setId(id);
        unit.setUnitName(name);
        unit.setIsDeleted(deleted);
        return unit;
    }

    private static ItemVO itemVO(Long id, Long fridgeId, String name,
                                 LocalDate productionDate, Integer shelfLifeDays) {
        return ItemVO.builder()
                .id(id)
                .fridgeId(fridgeId)
                .itemName(name)
                .itemNum(BigDecimal.ONE)
                .unitName("盒")
                .categoryName("食品")
                .storedDate(LocalDate.now(ZONE))
                .productionDate(productionDate)
                .shelfLifeDays(shelfLifeDays)
                .build();
    }

    private static FridgeVO fridgeVO(Long id, String name, int itemCount) {
        return FridgeVO.builder()
                .id(id)
                .fridgeName(name)
                .itemCount(itemCount)
                .totalCapacity(300)
                .status(true)
                .isDefault(false)
                .build();
    }

    private static TakeOutDailyStatisticsVO stat(String date, long count) {
        return TakeOutDailyStatisticsVO.builder().date(date).count(count).build();
    }

    private static List<TakeOutDailyStatisticsVO> statistics(int days, long initialCount) {
        List<TakeOutDailyStatisticsVO> result = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            result.add(stat(LocalDate.of(2026, 12, 1).plusDays(i).toString(), initialCount + i));
        }
        return result;
    }

    private static AchievementSettlementResult settlement() {
        return AchievementSettlementResult.builder()
                .expGained(2)
                .dailyExpToday(20)
                .dailyExpLimit(150)
                .leveledUp(false)
                .currentLevel(3)
                .level(LevelInfoVO.builder().currentLevel(3).build())
                .badgesUnlocked(List.of())
                .build();
    }

    private static CountDownLatch latchOnComplete(SseEmitter emitter) {
        CountDownLatch latch = new CountDownLatch(1);
        doAnswer(invocation -> {
            latch.countDown();
            return null;
        }).when(emitter).complete();
        return latch;
    }

    private static CountDownLatch latchOnError(SseEmitter emitter) {
        CountDownLatch latch = new CountDownLatch(1);
        doAnswer(invocation -> {
            latch.countDown();
            return null;
        }).when(emitter).completeWithError(any());
        return latch;
    }

    @SuppressWarnings("unchecked")
    private List<BadgeTriggerRequest> capturedBadgeTriggers() {
        ArgumentCaptor<List<BadgeTriggerRequest>> captor = ArgumentCaptor.forClass(List.class);
        verify(achievementSettlementService).settle(
                eq(USER_ID), eq(ExpActionType.AI_CHAT), captor.capture());
        return captor.getValue();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapData(AIChatDataVO result) {
        return (Map<String, Object>) result.getReply().getData();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> formDataOf(AIChatDataVO result) {
        return (Map<String, Object>) mapData(result).get("formData");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> currentInputOf(AIChatDataVO result) {
        return (Map<String, Object>) mapData(result).get("currentInput");
    }

    // ==================== 缺陷修复回归：会话归属 ====================

    /**
     * 流式路径同样必须写入新建会话，而不是他人会话。
     */
    @Test
    void shouldStreamToNewSessionWhenSessionIdBelongsToOtherUser() throws Exception {
        when(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(
                anyString(), anyLong(), anyByte())).thenReturn(Optional.empty());
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        when(sessionRepository.save(any(AiChatSession.class))).thenAnswer(invocation -> {
            AiChatSession candidate = invocation.getArgument(0);
            if (SESSION_ID.equals(candidate.getSessionId())) {
                throw new DataIntegrityViolationException("uk_ai_chat_session_session_id");
            }
            return candidate;
        });
        when(sessionRepository.findBySessionSessionId(SESSION_ID))
                .thenReturn(Optional.of(session(SESSION_ID, 99L, (byte) 0)));
        SseEmitter emitter = mock(SseEmitter.class);
        CountDownLatch completed = latchOnComplete(emitter);

        aiChatService.streamChat(wizardRequest(ITEM_WIZARD, 0, formData("itemName", ""), "鸡蛋"), emitter);

        assertThat(completed.await(5, TimeUnit.SECONDS)).as("SSE 应完成").isTrue();
        ArgumentCaptor<AiChatMessage> messageCaptor = ArgumentCaptor.forClass(AiChatMessage.class);
        verify(messageRepository, times(2)).save(messageCaptor.capture());
        assertThat(messageCaptor.getAllValues()).allSatisfy(saved ->
                assertThat(saved.getSessionId()).isNotEqualTo(SESSION_ID).startsWith("sess_"));
        verify(messageRepository, never()).findBySessionSessionIdOrderByCreateTimeAsc(SESSION_ID);
    }

    // ==================== 缺陷修复回归：SSE 错误事件 ====================

    /**
     * 业务异常时 error 事件携带业务码与业务文案。
     */
    @Test
    void shouldSendBusinessCodeAndMessageInStreamErrorEvent() {
        BusinessException expected = BusinessException.forbidden();

        Map<String, Object> payload = streamErrorPayload(expected);

        assertThat(payload).containsEntry("code", expected.getCode())
                .containsEntry("message", expected.getMessage());
    }

    /**
     * 非业务异常时不得把内部异常消息暴露给客户端。
     */
    @Test
    void shouldHideInternalErrorMessageInStreamErrorEvent() {
        Map<String, Object> payload = streamErrorPayload(new IllegalStateException("db down"));

        assertThat(payload).containsEntry("code", 500);
        assertThat(String.valueOf(payload.get("message"))).doesNotContain("db down");
    }

    // ==================== 缺陷修复回归：意图误判 ====================

    /**
     * 含"无"等子串的正常内容不得被当作跳过而清空。
     */
    @Test
    void shouldKeepStorageLocationContainingSkipKeyword() {
        AIChatDataVO result = aiChatService.chat(wizardRequest(ITEM_WIZARD, 3,
                formData("itemName", "鸡蛋", "storageLocation", "无霜冷藏室"), "无霜冷藏室"));

        assertThat(mapData(result)).containsEntry("currentStep", 4);
        assertThat(formDataOf(result)).containsEntry("storageLocation", "无霜冷藏室");
    }

    @Test
    void shouldKeepAddressContainingSkipKeyword() {
        AIChatDataVO result = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 4,
                formData("name", "冰箱", "address", "无锡市", "remark", "备注"), "无锡市"));

        assertThat(mapData(result)).containsEntry("currentStep", 5);
        assertThat(formDataOf(result)).containsEntry("address", "无锡市").containsEntry("remark", "备注");
    }

    @Test
    void shouldNotCancelWizardWhenNameContainsCancelKeyword() {
        AIChatDataVO result = aiChatService.chat(wizardRequest(ITEM_WIZARD, 0,
                formData("itemName", ""), "结束语练习本"));

        assertThat(mapData(result)).containsEntry("currentStep", 1);
        assertThat(formDataOf(result)).containsEntry("itemName", "结束语练习本");
    }

    /**
     * 前端"跳过"按钮发送的是长短语，必须识别为跳过；
     * 同时锁定语义：命中跳过时忽略前端已回传的非空值并强制写空。
     */
    @Test
    void shouldRecognizeFrontendSkipPhrasesAndIgnoreSubmittedValues() {
        AIChatDataVO capacity = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 2,
                formData("name", "冰箱", "fridgeTypeId", 2, "totalCapacity", 300), "跳过容量"));
        assertThat(mapData(capacity)).containsEntry("currentStep", 3);
        assertThat(formDataOf(capacity)).containsEntry("totalCapacity", null);

        AIChatDataVO isDefault = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 3,
                formData("name", "冰箱", "isDefault", true), "跳过默认设置"));
        assertThat(mapData(isDefault)).containsEntry("currentStep", 4);
        assertThat(formDataOf(isDefault)).containsEntry("isDefault", false);

        AIChatDataVO address = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 4,
                formData("name", "冰箱", "address", "家", "remark", "备注"), "跳过地址和备注"));
        assertThat(mapData(address)).containsEntry("currentStep", 5);
        assertThat(formDataOf(address)).containsEntry("address", "").containsEntry("remark", "");

        AIChatDataVO storage = aiChatService.chat(wizardRequest(ITEM_WIZARD, 3,
                formData("itemName", "鸡蛋", "storageLocation", "冷藏室"), "跳过存放位置"));
        assertThat(mapData(storage)).containsEntry("currentStep", 4);
        assertThat(formDataOf(storage)).containsEntry("storageLocation", "");

        AIChatDataVO shelfLife = aiChatService.chat(wizardRequest(ITEM_WIZARD, 4,
                formData("itemName", "鸡蛋", "productionDate", "2026-12-01", "shelfLifeDays", 10),
                "跳过生产日期和保质期"));
        assertThat(mapData(shelfLife)).containsEntry("currentStep", 5);
        assertThat(formDataOf(shelfLife)).containsEntry("productionDate", null)
                .containsEntry("shelfLifeDays", null);

        AIChatDataVO remark = aiChatService.chat(wizardRequest(ITEM_WIZARD, 5,
                formData("itemName", "鸡蛋", "remark", "旧备注"), "跳过备注"));
        assertThat(mapData(remark)).containsEntry("currentStep", 6);
        assertThat(formDataOf(remark)).containsEntry("remark", "");
    }

    /**
     * 宽泛关键词只做整句匹配，正常内容里出现"没有""不需要"不应被当作跳过。
     */
    @Test
    void shouldNotTreatBroadSkipKeywordsInsideContentAsSkip() {
        AIChatDataVO location = aiChatService.chat(wizardRequest(ITEM_WIZARD, 3,
                formData("itemName", "鸡蛋", "storageLocation", "没有门的格子"), "没有门的格子"));
        assertThat(formDataOf(location)).containsEntry("storageLocation", "没有门的格子");

        AIChatDataVO address = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 4,
                formData("name", "冰箱", "address", "不需要快递的地址", "remark", "备注"), "不需要快递的地址"));
        assertThat(formDataOf(address)).containsEntry("address", "不需要快递的地址")
                .containsEntry("remark", "备注");
    }

    // ==================== 缺陷修复回归：容量解析 ====================

    @Test
    void shouldParseCapacityWithDecimalAndRange() {
        AIChatDataVO decimal = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 2,
                formData("name", "冰箱", "fridgeTypeId", 2, "totalCapacity", null), "1.5 升"));
        assertThat(formDataOf(decimal)).containsEntry("totalCapacity", 2);

        AIChatDataVO range = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 2,
                formData("name", "冰箱", "fridgeTypeId", 2, "totalCapacity", null), "2-3 升"));
        assertThat(formDataOf(range)).containsEntry("totalCapacity", 2);
    }

    @Test
    void shouldReturnNullCapacityForInvalidInput() {
        AIChatDataVO noDigits = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 2,
                formData("name", "冰箱", "fridgeTypeId", 2, "totalCapacity", null), "abc"));
        assertThat(formDataOf(noDigits)).containsEntry("totalCapacity", null);

        AIChatDataVO overflow = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 2,
                formData("name", "冰箱", "fridgeTypeId", 2, "totalCapacity", null), "99999999999999"));
        assertThat(formDataOf(overflow)).containsEntry("totalCapacity", null);

        AIChatDataVO withUnit = aiChatService.chat(wizardRequest(FRIDGE_WIZARD, 2,
                formData("name", "冰箱", "fridgeTypeId", 2, "totalCapacity", null), "300L"));
        assertThat(formDataOf(withUnit)).containsEntry("totalCapacity", 300);
    }

    /**
     * 调用私有方法构造 SSE 错误事件负载，避免依赖 SseEventBuilder 的内部结构。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> streamErrorPayload(Throwable e) {
        return (Map<String, Object>) ReflectionTestUtils.invokeMethod(
                aiChatService, "buildStreamErrorPayload", e);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> mapList(Object value) {
        return (List<Map<String, Object>>) value;
    }
}
