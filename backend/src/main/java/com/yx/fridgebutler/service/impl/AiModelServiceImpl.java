package com.yx.fridgebutler.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.yx.fridgebutler.service.AiModelService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import com.yx.fridgebutler.dto.ai.AiRuntimeConfig;
import com.yx.fridgebutler.dto.aimodel.AiModelChatContentPart;
import com.yx.fridgebutler.dto.aimodel.AiModelChatMessage;
import com.yx.fridgebutler.dto.aimodel.AiModelChatRequest;
import com.yx.fridgebutler.dto.aimodel.AiModelChatResponse;
import com.yx.fridgebutler.enums.AiProvider;
import com.yx.fridgebutler.enums.AiScene;
import com.yx.fridgebutler.enums.AiRequestStatus;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.service.AiConfigService;
import com.yx.fridgebutler.service.AiRequestStatsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * AI 大模型服务实现。
 * <p>基于 OpenAI 兼容的 {@code /chat/completions} 协议调用当前配置的模型厂商（DeepSeek、通义千问、OpenAI），
 * 支持同步对话、完整响应获取与 SSE 流式对话，并记录每次请求的统计信息。</p>
 */
@Slf4j
@Service
public class AiModelServiceImpl implements AiModelService {

    private static final String CHAT_COMPLETIONS_PATH = "/chat/completions";

    /**
     * 错误响应体写入日志的最大字符数，避免大响应体刷日志。
     */
    private static final int ERROR_BODY_PREVIEW_LIMIT = 500;

    /** 通用 AI HTTP 客户端 */
    @Autowired
    @Qualifier("aiRestClient")
    private RestClient restClient;

    /** JSON 序列化工具 */
    @Autowired
    private ObjectMapper objectMapper;

    /** AI 全局配置服务 */
    @Autowired
    private AiConfigService aiConfigService;

    /** AI 请求统计服务 */
    @Autowired
    private AiRequestStatsService requestStatsService;

    /** {@inheritDoc} */
    @Override
    public String chat(String userMessage) {
        List<AiModelChatMessage> messages = new ArrayList<>();
        messages.add(AiModelChatMessage.builder()
                .role("user")
                .content(userMessage)
                .build());
        return chat(messages);
    }

    /** {@inheritDoc} */
    @Override
    public String chat(String systemMessage, String userMessage) {
        List<AiModelChatMessage> messages = new ArrayList<>();
        messages.add(AiModelChatMessage.builder()
                .role("system")
                .content(systemMessage)
                .build());
        messages.add(AiModelChatMessage.builder()
                .role("user")
                .content(userMessage)
                .build());
        return chat(messages);
    }

    /** {@inheritDoc} */
    @Override
    public String chat(List<AiModelChatMessage> messages) {
        AiModelChatRequest request = AiModelChatRequest.builder()
                .messages(messages)
                .build();
        return chat(request);
    }

    /** {@inheritDoc} */
    @Override
    public String chat(AiModelChatRequest request) {
        AiRuntimeConfig config = aiConfigService.getRuntimeConfig(resolveScene(request));
        fillDefaults(request, config);
        Instant requestTime = Instant.now();
        AiModelChatResponse response = executeComplete(request, config, requestTime);

        if (response.getChoices() == null || response.getChoices().isEmpty()) {
            recordRequest(config, request.getModel(), AiRequestStatus.FAILURE, requestTime);
            log.error("AI 响应中无有效选择项，厂商：{}，模型：{}", config.getProvider(), request.getModel());
            throw BusinessException.aiApiError("响应中无有效内容");
        }
        var firstChoice = response.getChoices().getFirst();
        if (firstChoice.getMessage() == null) {
            recordRequest(config, request.getModel(), AiRequestStatus.FAILURE, requestTime);
            log.error("AI 响应中消息体为空，厂商：{}，模型：{}", config.getProvider(), request.getModel());
            throw BusinessException.aiApiError("响应中消息体为空");
        }
        String content = firstChoice.getMessage().getContent();
        recordRequest(config, request.getModel(), AiRequestStatus.SUCCESS, requestTime);
        log.info("AI 对话成功，厂商：{}，模型：{}，消耗 token：prompt={}, completion={}, total={}",
                config.getProvider(), request.getModel(),
                response.getUsage() != null ? response.getUsage().getPromptTokens() : "N/A",
                response.getUsage() != null ? response.getUsage().getCompletionTokens() : "N/A",
                response.getUsage() != null ? response.getUsage().getTotalTokens() : "N/A");
        return content;
    }

    /** {@inheritDoc} */
    @Override
    public AiModelChatResponse chatComplete(AiModelChatRequest request) {
        AiRuntimeConfig config = aiConfigService.getRuntimeConfig(resolveScene(request));
        fillDefaults(request, config);
        Instant requestTime = Instant.now();
        AiModelChatResponse response = executeComplete(request, config, requestTime);
        // 不做内容校验：HTTP 成功且有响应体即视为成功
        recordRequest(config, request.getModel(), AiRequestStatus.SUCCESS, requestTime);
        return response;
    }

    /** {@inheritDoc} */
    @Override
    public void chatStream(List<AiModelChatMessage> messages, Consumer<String> onChunk) {
        AiModelChatRequest request = AiModelChatRequest.builder()
                .messages(messages)
                .stream(true)
                .build();
        chatStream(request, onChunk);
    }

    /** {@inheritDoc} */
    @Override
    public void chatStream(AiModelChatRequest request, Consumer<String> onChunk) {
        AiRuntimeConfig config = aiConfigService.getRuntimeConfig(resolveScene(request));
        fillDefaults(request, config);
        request.setStream(true);
        executeStream(request, config, onChunk);
    }

    private AiModelChatResponse executeComplete(AiModelChatRequest request, AiRuntimeConfig config,
                                                Instant requestTime) {
        String url = buildUrl(config.getBaseUrl());
        String requestBody = serializeRequest(request, config.getProvider());
        HttpHeaders headers = createHeaders(config.getApiKey(), false);
        log.debug("调用 AI API，厂商：{}，URL：{}，模型：{}", config.getProvider(), url, request.getModel());

        try {
            ResponseEntity<AiModelChatResponse> response = restClient.post()
                    .uri(url)
                    .headers(requestHeaders -> requestHeaders.addAll(headers))
                    .body(requestBody)
                    .retrieve()
                    .toEntity(AiModelChatResponse.class);
            AiModelChatResponse body = response.getBody();
            if (body == null) {
                recordRequest(config, request.getModel(), AiRequestStatus.FAILURE, requestTime);
                log.error("AI API 返回空响应体，厂商：{}，HTTP 状态：{}", config.getProvider(), response.getStatusCode());
                throw BusinessException.aiApiError("API 返回空响应");
            }
            // 成功统计由调用方在内容校验通过后记录
            return body;
        } catch (BusinessException e) {
            throw e;
        } catch (RestClientResponseException e) {
            recordRequest(config, request.getModel(), AiRequestStatus.FAILURE, requestTime);
            log.error("AI API 调用失败，厂商：{}，模型：{}，HTTP 状态：{}",
                    config.getProvider(), request.getModel(), e.getStatusCode(), e);
            throw BusinessException.aiApiError("HTTP " + e.getStatusCode().value() + ": " + e.getStatusText());
        } catch (Exception e) {
            recordRequest(config, request.getModel(), AiRequestStatus.FAILURE, requestTime);
            log.error("AI API 调用异常，厂商：{}，模型：{}", config.getProvider(), request.getModel(), e);
            throw BusinessException.aiApiError("请求失败，请稍后重试");
        }
    }

    private void executeStream(AiModelChatRequest request, AiRuntimeConfig config, Consumer<String> onChunk) {
        String url = buildUrl(config.getBaseUrl());
        String requestBody = serializeRequest(request, config.getProvider());
        HttpHeaders headers = createHeaders(config.getApiKey(), true);
        Instant requestTime = Instant.now();
        log.debug("调用 AI 流式 API，厂商：{}，URL：{}，模型：{}", config.getProvider(), url, request.getModel());
        try {
            restClient.post()
                    .uri(url)
                    .headers(requestHeaders -> requestHeaders.addAll(headers))
                    .body(requestBody)
                    .exchange((_, clientHttpResponse) -> {
                        HttpStatusCode statusCode = clientHttpResponse.getStatusCode();
                        if (!statusCode.is2xxSuccessful()) {
                            String statusText = resolveStatusText(clientHttpResponse, statusCode);
                            log.error("AI 流式 API 返回错误状态，厂商：{}，模型：{}，HTTP 状态：{}，响应片段：{}",
                                    config.getProvider(), request.getModel(), statusCode,
                                    readErrorBodyPreview(clientHttpResponse));
                            throw BusinessException.aiApiError(
                                    "HTTP " + statusCode.value() + ": " + statusText);
                        }
                        boolean completed = false;
                        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                                clientHttpResponse.getBody(), StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = reader.readLine()) != null) {
                                if (!line.startsWith("data:")) {
                                    continue;
                                }
                                String data = line.substring(5).trim();
                                if ("[DONE]".equals(data)) {
                                    completed = true;
                                    break;
                                }
                                if (data.isEmpty()) {
                                    continue;
                                }
                                String content = null;
                                try {
                                    JSONObject root = JSONUtil.parseObj(data);
                                    JSONArray choices = root.getJSONArray("choices");
                                    if (choices == null || choices.isEmpty()) {
                                        continue;
                                    }
                                    JSONObject choice = choices.getJSONObject(0);
                                    JSONObject delta = choice != null ? choice.getJSONObject("delta") : null;
                                    if (delta == null) {
                                        continue;
                                    }
                                    content = delta.getStr("content");
                                } catch (Exception e) {
                                    log.warn("AI 流式 chunk 解析失败，跳过。厂商：{}，模型：{}",
                                            config.getProvider(), request.getModel(), e);
                                }
                                if (content != null && !content.isEmpty()) {
                                    onChunk.accept(content);
                                }
                            }
                        }
                        if (!completed) {
                            throw BusinessException.aiApiError("流式响应提前结束");
                        }
                        return null;
                    }, true);
            recordRequest(config, request.getModel(), AiRequestStatus.SUCCESS, requestTime);
        } catch (RestClientResponseException e) {
            recordRequest(config, request.getModel(), AiRequestStatus.FAILURE, requestTime);
            log.error("AI 流式 API 调用失败，厂商：{}，模型：{}，HTTP 状态：{}",
                    config.getProvider(), request.getModel(), e.getStatusCode(), e);
            throw BusinessException.aiApiError("HTTP " + e.getStatusCode().value() + ": " + e.getStatusText());
        } catch (BusinessException e) {
            recordRequest(config, request.getModel(), AiRequestStatus.FAILURE, requestTime);
            throw e;
        } catch (Exception e) {
            recordRequest(config, request.getModel(), AiRequestStatus.FAILURE, requestTime);
            log.error("AI 流式 API 调用异常，厂商：{}，模型：{}", config.getProvider(), request.getModel(), e);
            throw BusinessException.aiApiError("流式请求失败，请稍后重试");
        }
    }

    /**
     * 解析 HTTP 状态文本；状态行缺少原因短语时回退到状态码自身描述，避免出现空尾巴。
     */
    private String resolveStatusText(ClientHttpResponse response, HttpStatusCode statusCode) {
        try {
            String statusText = response.getStatusText();
            if (StringUtils.hasText(statusText)) {
                return statusText;
            }
        } catch (IOException e) {
            log.debug("读取 HTTP 状态文本失败，回退到状态码，状态：{}", statusCode, e);
        }
        return statusCode.toString();
    }

    /**
     * 读取错误响应体的前若干字符，仅用于日志诊断，避免大响应体刷日志或耗尽内存。
     */
    private String readErrorBodyPreview(ClientHttpResponse response) {
        // 不手动关闭流：exchange(..., true) 会在回调结束后关闭响应
        try {
            InputStream inputStream = response.getBody();
            byte[] buffer = new byte[ERROR_BODY_PREVIEW_LIMIT];
            int read = inputStream.read(buffer);
            if (read <= 0) {
                return "";
            }
            return new String(buffer, 0, read, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "(读取响应体失败：" + e.getMessage() + ")";
        }
    }

    private String serializeRequest(AiModelChatRequest request, AiProvider provider) {
        try {
            ObjectNode root = objectMapper.valueToTree(request);
            applyMultimodalContent(root, request.getMessages());
            if (provider != AiProvider.DEEPSEEK) {
                root.remove("thinking");
            }
            if (provider == AiProvider.QWEN) {
                root.remove("reasoning_effort");
            }
            if (provider == AiProvider.OPENAI) {
                JsonNode maxTokens = root.remove("max_tokens");
                if (maxTokens != null && !maxTokens.isNull()) {
                    root.set("max_completion_tokens", maxTokens);
                }
                if (!"none".equalsIgnoreCase(request.getReasoningEffort())) {
                    root.remove(List.of("temperature", "top_p"));
                }
            }
            return objectMapper.writeValueAsString(root);
        } catch (Exception e) {
            log.error("AI 请求序列化失败，厂商：{}，模型：{}", provider, request.getModel(), e);
            throw BusinessException.aiApiError("请求序列化失败");
        }
    }

    /**
     * 将带多模态片段的消息改写为 OpenAI 兼容的 {@code content} 数组。
     * <p>{@link AiModelChatMessage#getParts()} 不参与默认序列化，由这里统一转换为
     * {@code [{"type":"text",...},{"type":"image_url",...}]} 形式并覆盖 {@code content} 字段。</p>
     *
     * @param root     已序列化的请求根节点
     * @param messages 原始消息列表
     */
    void applyMultimodalContent(ObjectNode root, List<AiModelChatMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        JsonNode messagesNode = root.get("messages");
        if (!(messagesNode instanceof ArrayNode messageNodes)) {
            return;
        }
        for (int index = 0; index < messages.size() && index < messageNodes.size(); index++) {
            List<AiModelChatContentPart> parts = messages.get(index).getParts();
            if (parts == null || parts.isEmpty()) {
                continue;
            }
            if (messageNodes.get(index) instanceof ObjectNode messageNode) {
                messageNode.set("content", objectMapper.valueToTree(parts));
            }
        }
    }

    private HttpHeaders createHeaders(String apiKey, boolean stream) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);
        if (stream) {
            headers.setAccept(List.of(MediaType.parseMediaType("text/event-stream"), MediaType.APPLICATION_JSON));
        }
        return headers;
    }

    private String buildUrl(String baseUrl) {
        String normalized = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return normalized + CHAT_COMPLETIONS_PATH;
    }

    /**
     * 解析请求所属场景，未指定时按对话场景处理。
     *
     * @param request 对话请求
     * @return 使用场景
     */
    private AiScene resolveScene(AiModelChatRequest request) {
        if (request == null || request.getScene() == null) {
            return AiScene.CHAT;
        }
        return request.getScene();
    }

    private void fillDefaults(AiModelChatRequest request, AiRuntimeConfig config) {
        if (request == null) {
            throw BusinessException.aiApiError("请求体不能为空");
        }
        if (request.getModel() == null || request.getModel().isBlank()) {
            request.setModel(config.getModel());
        }
        if (request.getTemperature() == null) {
            request.setTemperature(config.getTemperature());
        }
        if (request.getMaxTokens() == null) {
            request.setMaxTokens(config.getMaxTokens());
        }
        if (request.getStream() == null) {
            request.setStream(false);
        }
    }

    private void recordRequest(AiRuntimeConfig config, String model, AiRequestStatus status, Instant requestTime) {
        try {
            requestStatsService.record(config.getProvider(), model, status, requestTime);
        } catch (Exception e) {
            log.error("AI 请求统计记录异常，厂商：{}，模型：{}，状态：{}", config.getProvider(), model, status, e);
        }
    }
}
