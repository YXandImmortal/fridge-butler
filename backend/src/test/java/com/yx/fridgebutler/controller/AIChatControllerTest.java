package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.config.SecurityConfig;
import com.yx.fridgebutler.dto.aichat.AIChatRequest;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.service.AIChatService;
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.vo.aichat.AIChatDataVO;
import com.yx.fridgebutler.vo.aichat.AIChatReplyVO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AIChatController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class AIChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AIChatService aiChatService;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void bothChatEndpointsRejectOverlongMessage() throws Exception {
        String body = "{\"message\":\"" + "a".repeat(2001) + "\"}";

        expectBadRequest("/ai/chat", body);
        expectBadRequest("/ai/chat/stream", body);

        verifyNoInteractions(aiChatService);
    }

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void bothChatEndpointsRejectTooManyHistoryMessages() throws Exception {
        String body = "{\"message\":\"你好\",\"history\":["
                + repeatJson(21, "{\"role\":\"user\",\"content\":\"hi\"}") + "]}";

        expectBadRequest("/ai/chat", body);
        expectBadRequest("/ai/chat/stream", body);

        verifyNoInteractions(aiChatService);
    }

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void bothChatEndpointsRejectTooManyAttachments() throws Exception {
        String body = "{\"message\":\"你好\",\"attachments\":["
                + repeatJson(11, "{\"type\":\"fridge\",\"id\":1,\"name\":\"冰箱\"}") + "]}";

        expectBadRequest("/ai/chat", body);
        expectBadRequest("/ai/chat/stream", body);

        verifyNoInteractions(aiChatService);
    }

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void chatAcceptsBoundaryRequest() throws Exception {
        String body = "{\"message\":\"" + "a".repeat(2000) + "\",\"history\":["
                + repeatJson(20, "{\"role\":\"user\",\"content\":\"hi\"}")
                + "],\"attachments\":["
                + repeatJson(10, "{\"type\":\"item\",\"id\":1,\"name\":\"鸡蛋\"}") + "]}";
        when(aiChatService.chat(any(AIChatRequest.class))).thenReturn(AIChatDataVO.builder()
                .sessionId("sess_test")
                .reply(AIChatReplyVO.builder().messageType("text").text("ok").build())
                .suggestions(List.of())
                .leveledUp(false)
                .build());

        mockMvc.perform(post("/ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.reply.messageType").value("text"));

        ArgumentCaptor<AIChatRequest> captor = ArgumentCaptor.forClass(AIChatRequest.class);
        verify(aiChatService).chat(captor.capture());
        assertThat(captor.getValue().getMessage()).hasSize(2000);
        assertThat(captor.getValue().getHistory()).hasSize(20);
        assertThat(captor.getValue().getAttachments()).hasSize(10);
    }

    private void expectBadRequest(String path, String body) throws Exception {
        mockMvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    private String repeatJson(int count, String json) {
        return IntStream.range(0, count)
                .mapToObj(i -> json)
                .collect(Collectors.joining(","));
    }
}
