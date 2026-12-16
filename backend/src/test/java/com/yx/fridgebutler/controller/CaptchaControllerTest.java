package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.config.SecurityConfig;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.util.CaptchaManager;
import com.yx.fridgebutler.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CaptchaController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class CaptchaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CaptchaManager captchaManager;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    @Test
    void generateAcceptsFrontendCacheBustingTimestampQueryParam() throws Exception {
        when(captchaManager.generateCaptcha(anyString())).thenReturn("captcha-1");

        mockMvc.perform(get("/captcha/generate")
                        .param("timestamp", String.valueOf(System.currentTimeMillis()))
                        .param("theme", "light"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Captcha-Id", "captcha-1"));

        verify(captchaManager).generateCaptcha(anyString());
    }

    @Test
    void postVerifyReturnsCaptchaResult() throws Exception {
        when(captchaManager.verifyCaptcha("captcha-1", "1234")).thenReturn(true);

        mockMvc.perform(post("/captcha/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"captchaId\":\"captcha-1\",\"captcha\":\"1234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(true));

        verify(captchaManager).verifyCaptcha("captcha-1", "1234");
    }

    @Test
    void postVerifyReturnsFalseWhenCaptchaDoesNotMatch() throws Exception {
        when(captchaManager.verifyCaptcha("captcha-1", "0000")).thenReturn(false);

        mockMvc.perform(post("/captcha/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"captchaId\":\"captcha-1\",\"captcha\":\"0000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(false));

        verify(captchaManager).verifyCaptcha("captcha-1", "0000");
    }

    @Test
    void postVerifyRejectsMissingOrBlankFields() throws Exception {
        mockMvc.perform(post("/captcha/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"captchaId\":\"captcha-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        mockMvc.perform(post("/captcha/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"captchaId\":\" \",\"captcha\":\"1234\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(captchaManager);
    }

    @Test
    void getVerifyIsNoLongerSupported() throws Exception {
        mockMvc.perform(get("/captcha/verify")
                        .param("captchaId", "captcha-1")
                        .param("captcha", "1234"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value(405));

        verifyNoInteractions(captchaManager);
    }
}
