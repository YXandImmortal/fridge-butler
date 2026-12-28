package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.ai.AiRuntimeConfig;
import com.yx.fridgebutler.dto.aimodel.AiModelChatMessage;
import com.yx.fridgebutler.dto.aimodel.AiModelChatRequest;
import com.yx.fridgebutler.dto.aimodel.AiModelChatResponse;
import com.yx.fridgebutler.enums.AiProvider;
import com.yx.fridgebutler.enums.AiRequestStatus;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.service.AiConfigService;
import com.yx.fridgebutler.service.AiRequestStatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * AiModelServiceImpl 分支与异常路径测试。
 * <p>全部使用 MockRestServiceServer 拦截 RestClient，不会发起真实 HTTP 请求。</p>
 */
@ExtendWith(MockitoExtension.class)
class AiModelServiceImplBranchTest {

    private static final String BASE_URL = "https://api.example.test/v1";
    private static final String ENDPOINT = BASE_URL + "/chat/completions";

    @Mock
    private AiConfigService aiConfigService;

    @Mock
    private AiRequestStatsService requestStatsService;

    @InjectMocks
    private AiModelServiceImpl deepSeekService;

    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        RestClient.Builder clientBuilder = RestClient.builder();
        server = MockRestServiceServer.bindTo(clientBuilder).build();
        ReflectionTestUtils.setField(deepSeekService, "restClient", clientBuilder.build());
        ReflectionTestUtils.setField(deepSeekService, "objectMapper", new ObjectMapper());
    }

    // ======================== 重载方法参数传递 ========================

    @Test
    void chatUserMessageOverloadSerializesSingleUserMessageAndReturnsContent() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test"))
                .andExpect(jsonPath("$.model").value("cfg-model"))
                .andExpect(jsonPath("$.temperature").value(0.7))
                .andExpect(jsonPath("$.max_tokens").value(4096))
                .andExpect(jsonPath("$.stream").value(false))
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].role").value("user"))
                .andExpect(jsonPath("$.messages[0].content").value("你好"))
                .andRespond(withSuccess(chatResponse("回复"), MediaType.APPLICATION_JSON));

        String result = deepSeekService.chat("你好");

        assertThat(result).isEqualTo("回复");
        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.SUCCESS), any(Instant.class));
        server.verify();
    }

    @Test
    void chatSystemAndUserOverloadSerializesBothMessages() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[0].content").value("你是冰箱管家"))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.messages[1].content").value("今天吃什么"))
                .andRespond(withSuccess(chatResponse("吃番茄炒蛋"), MediaType.APPLICATION_JSON));

        String result = deepSeekService.chat("你是冰箱管家", "今天吃什么");

        assertThat(result).isEqualTo("吃番茄炒蛋");
        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.SUCCESS), any(Instant.class));
        server.verify();
    }

    @Test
    void chatMessageListOverloadPassesMessagesThrough() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[1].role").value("assistant"))
                .andRespond(withSuccess(chatResponse("好的"), MediaType.APPLICATION_JSON));
        List<AiModelChatMessage> messages = List.of(
                AiModelChatMessage.builder().role("system").content("提示").build(),
                AiModelChatMessage.builder().role("assistant").content("历史").build());

        String result = deepSeekService.chat(messages);

        assertThat(result).isEqualTo("好的");
        server.verify();
    }

    @Test
    void chatCompleteReturnsRawResponseAndFillsDefaults() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.model").value("cfg-model"))
                .andExpect(jsonPath("$.temperature").value(0.7))
                .andExpect(jsonPath("$.max_tokens").value(4096))
                .andExpect(jsonPath("$.stream").value(false))
                .andExpect(jsonPath("$.messages[0].content").value("你好"))
                .andRespond(withSuccess(chatResponse("完整响应"), MediaType.APPLICATION_JSON));
        AiModelChatRequest request = chatRequest();

        AiModelChatResponse response = deepSeekService.chatComplete(request);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo("chat-test");
        assertThat(response.getChoices().getFirst().getMessage().getContent()).isEqualTo("完整响应");
        assertThat(request.getModel()).isEqualTo("cfg-model");
        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.SUCCESS), any(Instant.class));
        server.verify();
    }

    // ======================== 响应体异常与空字段 ========================

    @Test
    void chatTreatsNullResponseBodyAsBusinessException() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess("null", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> deepSeekService.chat(chatRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("API 返回空响应").getMessage());

        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        server.verify();
    }

    @Test
    void chatRejectsNullChoices() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess("{\"id\":\"chat-test\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> deepSeekService.chat(chatRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("响应中无有效内容").getMessage());

        // 内容无效按失败统计，且不得记为成功
        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        verify(requestStatsService, never()).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.SUCCESS), any(Instant.class));
        server.verify();
    }

    @Test
    void chatRejectsEmptyChoices() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess("{\"choices\":[]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> deepSeekService.chat(chatRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("响应中无有效内容").getMessage());

        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        verify(requestStatsService, never()).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.SUCCESS), any(Instant.class));
        server.verify();
    }

    @Test
    void chatRejectsChoiceWithNullMessage() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess("{\"choices\":[{}]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> deepSeekService.chat(chatRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("响应中消息体为空").getMessage());

        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        verify(requestStatsService, never()).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.SUCCESS), any(Instant.class));
        server.verify();
    }

    @Test
    void chatHandlesResponseWithoutUsage() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(
                        "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"无用量\"}}]}",
                        MediaType.APPLICATION_JSON));

        String result = deepSeekService.chat(chatRequest());

        assertThat(result).isEqualTo("无用量");
        server.verify();
    }

    // ======================== 默认值填充 ========================

    @Test
    void nullRequestIsRejectedBeforeAnyHttpCall() {
        assertThatThrownBy(() -> deepSeekService.chat((AiModelChatRequest) null))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("请求体不能为空").getMessage());

        verifyNoInteractions(requestStatsService);
        server.verify();
    }

    @Test
    void fillDefaultsReplacesBlankModelAndKeepsExplicitValues() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.model").value("cfg-model"))
                .andExpect(jsonPath("$.temperature").value(0.2))
                .andExpect(jsonPath("$.max_tokens").value(100))
                .andExpect(jsonPath("$.stream").value(true))
                .andRespond(withSuccess(chatResponse("覆盖值"), MediaType.APPLICATION_JSON));
        AiModelChatRequest request = chatRequest();
        request.setModel("   ");
        request.setTemperature(0.2);
        request.setMaxTokens(100);
        request.setStream(true);

        String result = deepSeekService.chat(request);

        assertThat(result).isEqualTo("覆盖值");
        assertThat(request.getModel()).isEqualTo("cfg-model");
        assertThat(request.getTemperature()).isEqualTo(0.2);
        assertThat(request.getMaxTokens()).isEqualTo(100);
        assertThat(request.getStream()).isTrue();
        server.verify();
    }

    // ======================== HTTP 错误与连接异常映射 ========================

    @Test
    void executeCompleteMapsServerErrorStatusToBusinessException() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertThatThrownBy(() -> deepSeekService.chat(chatRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("HTTP 502: Bad Gateway").getMessage());

        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        server.verify();
    }

    @Test
    void executeCompleteMapsConnectionFailureToBusinessException() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withException(new IOException("connection refused")));

        assertThatThrownBy(() -> deepSeekService.chat(chatRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("请求失败，请稍后重试").getMessage());

        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        server.verify();
    }

    @Test
    void executeCompleteMapsTimeoutToBusinessException() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> deepSeekService.chatComplete(chatRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("请求失败，请稍后重试").getMessage());

        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        server.verify();
    }

    // ======================== 统计记录失败不影响主流程 ========================

    @Test
    void statsFailureDoesNotAffectSuccessfulChat() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        doThrow(new RuntimeException("stats db down"))
                .when(requestStatsService).record(any(), any(), any(), any());
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(chatResponse("正常返回"), MediaType.APPLICATION_JSON));

        String result = deepSeekService.chat(chatRequest());

        assertThat(result).isEqualTo("正常返回");
        server.verify();
    }

    @Test
    void statsFailureDoesNotMaskHttpError() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        doThrow(new RuntimeException("stats db down"))
                .when(requestStatsService).record(any(), any(), any(), any());
        server.expect(requestTo(ENDPOINT))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> deepSeekService.chat(chatRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("HTTP 503: Service Unavailable").getMessage());

        server.verify();
    }

    // ======================== 请求序列化分支 ========================

    @Test
    void deepSeekRequestKeepsThinkingAndReasoningEffort() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.thinking.type").value("enabled"))
                .andExpect(jsonPath("$.reasoning_effort").value("high"))
                .andRespond(withSuccess(chatResponse("深度思考"), MediaType.APPLICATION_JSON));
        AiModelChatRequest request = chatRequest();
        request.setThinking(Map.of("type", "enabled"));
        request.setReasoningEffort("high");

        String result = deepSeekService.chat(request);

        assertThat(result).isEqualTo("深度思考");
        server.verify();
    }

    @Test
    void qwenRequestRemovesThinkingAndReasoningEffort() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.QWEN));
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.thinking").doesNotExist())
                .andExpect(jsonPath("$.reasoning_effort").doesNotExist())
                .andExpect(jsonPath("$.max_tokens").value(4096))
                .andRespond(withSuccess(chatResponse("千问"), MediaType.APPLICATION_JSON));
        AiModelChatRequest request = chatRequest();
        request.setThinking(Map.of("type", "enabled"));
        request.setReasoningEffort("high");

        AiModelChatResponse response = deepSeekService.chatComplete(request);

        assertThat(response.getChoices().getFirst().getMessage().getContent()).isEqualTo("千问");
        server.verify();
    }

    @Test
    void openAiRequestKeepsSamplingParamsWhenReasoningEffortIsNone() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.OPENAI));
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.max_completion_tokens").value(2048))
                .andExpect(jsonPath("$.max_tokens").doesNotExist())
                .andExpect(jsonPath("$.temperature").value(0.3))
                .andExpect(jsonPath("$.top_p").value(0.8))
                .andExpect(jsonPath("$.thinking").doesNotExist())
                .andRespond(withSuccess(chatResponse("OpenAI"), MediaType.APPLICATION_JSON));
        AiModelChatRequest request = chatRequest();
        request.setThinking(Map.of("type", "enabled"));
        request.setReasoningEffort("NONE");
        request.setTemperature(0.3);
        request.setTopP(0.8);
        request.setMaxTokens(2048);

        String result = deepSeekService.chat(request);

        assertThat(result).isEqualTo("OpenAI");
        server.verify();
    }

    @Test
    void openAiRequestOmitsMaxCompletionTokensWhenMaxTokensAbsent() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(new AiRuntimeConfig(
                AiProvider.OPENAI, BASE_URL, "cfg-model", "sk-test", 0.7, null));
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.model").value("cfg-model"))
                .andExpect(jsonPath("$.max_tokens").doesNotExist())
                .andExpect(jsonPath("$.max_completion_tokens").doesNotExist())
                .andRespond(withSuccess(chatResponse("无 token 上限"), MediaType.APPLICATION_JSON));
        AiModelChatRequest request = chatRequest();
        request.setReasoningEffort("none");

        String result = deepSeekService.chat(request);

        assertThat(result).isEqualTo("无 token 上限");
        server.verify();
    }

    @Test
    void serializationFailureIsMappedToBusinessException() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        doThrow(new RuntimeException("boom")).when(failingMapper).valueToTree(any());
        ReflectionTestUtils.setField(deepSeekService, "objectMapper", failingMapper);

        assertThatThrownBy(() -> deepSeekService.chatComplete(chatRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("请求序列化失败").getMessage());

        verifyNoInteractions(requestStatsService);
        server.verify();
    }

    @Test
    void trailingSlashInBaseUrlIsNormalized() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(new AiRuntimeConfig(
                AiProvider.DEEPSEEK, BASE_URL + "/", "cfg-model", "sk-test", 0.7, 4096));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(chatResponse("正常路径"), MediaType.APPLICATION_JSON));

        String result = deepSeekService.chat(chatRequest());

        assertThat(result).isEqualTo("正常路径");
        server.verify();
    }

    // ======================== 流式路径 ========================

    @Test
    void chatStreamMessageListOverloadSetsStreamFlagAndDeliversChunks() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        String sse = """
                data: {"choices":[{"delta":{"content":"流"}}]}

                data: {"choices":[{"delta":{"content":"式"}}]}

                data: [DONE]

                """;
        server.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.ACCEPT, containsString("text/event-stream")))
                .andExpect(jsonPath("$.stream").value(true))
                .andExpect(jsonPath("$.messages[0].content").value("流式输入"))
                .andRespond(withSuccess(sse, MediaType.TEXT_EVENT_STREAM));
        List<String> chunks = new ArrayList<>();

        deepSeekService.chatStream(
                List.of(AiModelChatMessage.builder().role("user").content("流式输入").build()),
                chunks::add);

        assertThat(chunks).containsExactly("流", "式");
        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.SUCCESS), any(Instant.class));
        server.verify();
    }

    @Test
    void chatStreamSkipsMalformedChunksAndParsesValidChunk() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        String sse = """
                : keep-alive
                event: message

                data:
                data: {invalid json
                data: {}
                data: {"choices":[]}
                data: {"choices":[{}]}
                data: {"choices":[{"delta":{}}]}
                data: {"choices":[{"delta":{"content":""}}]}
                data: {"choices":[{"delta":{"content":"有效片段"}}]}
                data: [DONE]

                """;
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.stream").value(true))
                .andRespond(withSuccess(sse, MediaType.TEXT_EVENT_STREAM));
        List<String> chunks = new ArrayList<>();
        // 请求中显式设为非流式，验证 chatStream 会强制改写为 true
        AiModelChatRequest request = chatRequest();
        request.setStream(false);

        deepSeekService.chatStream(request, chunks::add);

        assertThat(chunks).containsExactly("有效片段");
        assertThat(request.getStream()).isTrue();
        verify(requestStatsService, times(1)).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.SUCCESS), any(Instant.class));
        server.verify();
    }

    @Test
    void chatStreamFailsWhenDoneMarkerIsMissing() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        String sse = """
                data: {"choices":[{"delta":{"content":"半截"}}]}

                """;
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(sse, MediaType.TEXT_EVENT_STREAM));
        List<String> chunks = new ArrayList<>();

        assertThatThrownBy(() -> deepSeekService.chatStream(chatRequest(), chunks::add))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("流式响应提前结束").getMessage());

        assertThat(chunks).containsExactly("半截");
        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        server.verify();
    }

    @Test
    void chatStreamMapsHttpErrorStatusToBusinessException() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        List<String> chunks = new ArrayList<>();

        assertThatThrownBy(() -> deepSeekService.chatStream(chatRequest(), chunks::add))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("HTTP 503: Service Unavailable").getMessage());

        // 错误响应体不得被当作 SSE chunk 回调
        assertThat(chunks).isEmpty();
        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        server.verify();
    }

    @Test
    void chatStreamMapsTooManyRequestsToBusinessException() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        List<String> chunks = new ArrayList<>();

        assertThatThrownBy(() -> deepSeekService.chatStream(chatRequest(), chunks::add))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("HTTP 429: Too Many Requests").getMessage());

        assertThat(chunks).isEmpty();
        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        server.verify();
    }

    @Test
    void chatStreamMapsUnauthorizedToBusinessException() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        List<String> chunks = new ArrayList<>();

        assertThatThrownBy(() -> deepSeekService.chatStream(chatRequest(), chunks::add))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("HTTP 401: Unauthorized").getMessage());

        assertThat(chunks).isEmpty();
        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        server.verify();
    }

    @Test
    void chatStreamMapsInternalServerErrorToBusinessException() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        List<String> chunks = new ArrayList<>();

        assertThatThrownBy(() -> deepSeekService.chatStream(chatRequest(), chunks::add))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("HTTP 500: Internal Server Error").getMessage());

        assertThat(chunks).isEmpty();
        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        server.verify();
    }

    @Test
    void chatStreamFallsBackToStatusCodeWhenStatusTextMissing() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT)).andRespond(request -> {
            ClientHttpResponse response = mock(ClientHttpResponse.class);
            when(response.getStatusCode()).thenReturn(HttpStatus.SERVICE_UNAVAILABLE);
            when(response.getStatusText()).thenReturn(null);
            when(response.getBody()).thenReturn(
                    new ByteArrayInputStream("busy".getBytes(StandardCharsets.UTF_8)));
            return response;
        });

        assertThatThrownBy(() -> deepSeekService.chatStream(chatRequest(), chunk -> { }))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("HTTP 503: 503 SERVICE_UNAVAILABLE").getMessage());

        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
    }

    @Test
    void chatStreamFallsBackToStatusCodeWhenStatusTextThrows() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT)).andRespond(request -> {
            ClientHttpResponse response = mock(ClientHttpResponse.class);
            when(response.getStatusCode()).thenReturn(HttpStatus.SERVICE_UNAVAILABLE);
            when(response.getStatusText()).thenThrow(new IOException("status line broken"));
            when(response.getBody()).thenReturn(new ByteArrayInputStream(new byte[0]));
            return response;
        });

        assertThatThrownBy(() -> deepSeekService.chatStream(chatRequest(), chunk -> { }))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("HTTP 503: 503 SERVICE_UNAVAILABLE").getMessage());

        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
    }

    @Test
    void chatStreamKeepsStatusMessageWhenErrorBodyUnreadable() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT)).andRespond(request -> {
            ClientHttpResponse response = mock(ClientHttpResponse.class);
            when(response.getStatusCode()).thenReturn(HttpStatus.SERVICE_UNAVAILABLE);
            when(response.getStatusText()).thenReturn("Service Unavailable");
            when(response.getBody()).thenThrow(new IOException("body closed"));
            return response;
        });

        assertThatThrownBy(() -> deepSeekService.chatStream(chatRequest(), chunk -> { }))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("HTTP 503: Service Unavailable").getMessage());

        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
    }

    @Test
    void chatStreamMapsRestClientResponseExceptionToHttpError() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        RestClient mockedClient = mock(RestClient.class);
        RestClient.RequestBodyUriSpec uriSpec = mock(RestClient.RequestBodyUriSpec.class);
        RestClient.RequestBodySpec bodySpec = mock(RestClient.RequestBodySpec.class);
        when(mockedClient.post()).thenReturn(uriSpec);
        when(uriSpec.uri(any(String.class))).thenReturn(bodySpec);
        when(bodySpec.headers(any())).thenReturn(bodySpec);
        when(bodySpec.body(any(Object.class))).thenReturn(bodySpec);
        when(bodySpec.exchange(any(), eq(true)))
                .thenThrow(new HttpClientErrorException(HttpStatus.SERVICE_UNAVAILABLE, "Service Unavailable"));
        ReflectionTestUtils.setField(deepSeekService, "restClient", mockedClient);

        assertThatThrownBy(() -> deepSeekService.chatStream(chatRequest(), chunk -> { }))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("HTTP 503: Service Unavailable").getMessage());

        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
    }

    @Test
    void chatStreamMapsConnectionFailureToBusinessException() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        server.expect(requestTo(ENDPOINT))
                .andRespond(withException(new IOException("connection reset")));

        assertThatThrownBy(() -> deepSeekService.chatStream(chatRequest(), chunk -> { }))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.aiApiError("流式请求失败，请稍后重试").getMessage());

        verify(requestStatsService).record(eq(AiProvider.DEEPSEEK), eq("cfg-model"),
                eq(AiRequestStatus.FAILURE), any(Instant.class));
        server.verify();
    }

    @Test
    void chatStreamStatsFailureDoesNotAffectChunks() {
        when(aiConfigService.getRuntimeConfig(any())).thenReturn(config(AiProvider.DEEPSEEK));
        doThrow(new RuntimeException("stats db down"))
                .when(requestStatsService).record(any(), any(), any(), any());
        String sse = """
                data: {"choices":[{"delta":{"content":"成功"}}]}

                data: [DONE]

                """;
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(sse, MediaType.TEXT_EVENT_STREAM));
        List<String> chunks = new ArrayList<>();

        deepSeekService.chatStream(chatRequest(), chunks::add);

        assertThat(chunks).containsExactly("成功");
        server.verify();
    }

    // ======================== 测试辅助方法 ========================

    private AiRuntimeConfig config(AiProvider provider) {
        return new AiRuntimeConfig(provider, BASE_URL, "cfg-model", "sk-test", 0.7, 4096);
    }

    private AiModelChatRequest chatRequest() {
        return AiModelChatRequest.builder()
                .messages(List.of(AiModelChatMessage.builder().role("user").content("你好").build()))
                .build();
    }

    private String chatResponse(String content) {
        return """
                {"id":"chat-test","choices":[{"message":{"role":"assistant","content":"%s"}}],
                "usage":{"prompt_tokens":1,"completion_tokens":1,"total_tokens":2}}
                """.formatted(content);
    }
}
