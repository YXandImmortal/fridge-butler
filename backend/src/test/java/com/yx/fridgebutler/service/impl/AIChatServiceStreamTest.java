package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.dto.aichat.AIChatRequest;
import com.yx.fridgebutler.dto.deepseek.DeepSeekChatRequest;
import com.yx.fridgebutler.entity.AiChatMessage;
import com.yx.fridgebutler.entity.AiChatSession;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.ExpActionType;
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
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.gamification.LevelInfoVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AIChatServiceStreamTest {

    private static final Long USER_ID = 7L;
    private static final String SESSION_ID = "sess_stream";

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
        ReflectionTestUtils.setField(aiChatService, "maxHistoryRounds", 10);
        lenient().when(promptLoader.getPrompt(anyString(), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldStreamStructuredReplyDoneAndRewardEvents() throws Exception {
        prepareChat();
        when(deepSeekService.chat(any(DeepSeekChatRequest.class)))
                .thenReturn("{\"intent\":\"fridge_list\",\"params\":{}}");
        when(fridgeService.listMyFridges()).thenReturn(List.of());
        SseEmitter emitter = mock(SseEmitter.class);
        CountDownLatch completed = completionLatch(emitter);

        aiChatService.streamChat(request(), emitter);

        assertThat(completed.await(5, TimeUnit.SECONDS)).as("SSE 应正常完成").isTrue();
        verify(emitter, times(4)).send(any(SseEmitter.SseEventBuilder.class));
        verify(emitter).complete();
        verify(messageRepository, times(2)).save(any(AiChatMessage.class));
        verify(achievementSettlementService).settle(
                eq(USER_ID), eq(ExpActionType.AI_CHAT), anyList());
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName()).isEqualTo("tester");
    }

    @Test
    void shouldStreamTextChunksAndPersistCombinedAssistantMessage() throws Exception {
        prepareChat();
        when(deepSeekService.chat(any(DeepSeekChatRequest.class)))
                .thenReturn("{\"intent\":\"text\",\"params\":{}}");
        doAnswer(invocation -> {
            DeepSeekChatRequest chatRequest = invocation.getArgument(0);
            assertThat(chatRequest.getStream()).isTrue();
            Consumer<String> chunkConsumer = invocation.getArgument(1);
            chunkConsumer.accept("你");
            chunkConsumer.accept("好");
            return null;
        }).when(deepSeekService).chatStream(any(DeepSeekChatRequest.class), any());
        SseEmitter emitter = mock(SseEmitter.class);
        CountDownLatch completed = completionLatch(emitter);

        aiChatService.streamChat(request(), emitter);

        assertThat(completed.await(5, TimeUnit.SECONDS)).as("SSE 应正常完成").isTrue();
        verify(emitter, times(4)).send(any(SseEmitter.SseEventBuilder.class));
        verify(emitter).complete();
        ArgumentCaptor<AiChatMessage> messageCaptor = ArgumentCaptor.forClass(AiChatMessage.class);
        verify(messageRepository, times(2)).save(messageCaptor.capture());
        assertThat(messageCaptor.getAllValues()).extracting(AiChatMessage::getRole)
                .containsExactly("user", "assistant");
        assertThat(messageCaptor.getAllValues().get(1).getContent()).isEqualTo("你好");
        assertThat(messageCaptor.getAllValues().get(1).getMessageType()).isEqualTo("text");
    }

    private void prepareChat() {
        AiChatSession session = AiChatSession.builder()
                .sessionId(SESSION_ID)
                .title("流式会话")
                .lastActiveTime(Instant.parse("2026-12-10T08:00:00Z"))
                .isDeleted((byte) 0)
                .build();
        session.setUserId(USER_ID);
        when(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(SESSION_ID, USER_ID, (byte) 0))
                .thenReturn(Optional.of(session));
        when(sessionRepository.findBySessionSessionId(SESSION_ID)).thenReturn(Optional.of(session));
        when(messageRepository.findBySessionSessionIdOrderByCreateTimeAsc(SESSION_ID)).thenReturn(List.of());
        when(achievementSettlementService.settle(eq(USER_ID), eq(ExpActionType.AI_CHAT), anyList()))
                .thenReturn(AchievementSettlementResult.builder()
                        .expGained(2)
                        .dailyExpToday(20)
                        .dailyExpLimit(150)
                        .currentLevel(1)
                        .level(LevelInfoVO.builder().currentLevel(1).build())
                        .badgesUnlocked(List.of())
                        .build());
    }

    private static AIChatRequest request() {
        return AIChatRequest.builder().sessionId(SESSION_ID).message("你好").build();
    }

    private static CountDownLatch completionLatch(SseEmitter emitter) {
        CountDownLatch completed = new CountDownLatch(1);
        doAnswer(invocation -> {
            completed.countDown();
            return null;
        }).when(emitter).complete();
        return completed;
    }
}
