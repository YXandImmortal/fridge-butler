package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.config.SecurityConfig;
import com.yx.fridgebutler.dto.gamification.AchievementSettingsUpdateRequest;
import com.yx.fridgebutler.repository.SysOperLogRepository;
import com.yx.fridgebutler.security.JwtAuthenticationFilter;
import com.yx.fridgebutler.service.AchievementSettlementService;
import com.yx.fridgebutler.service.AchievementSettingService;
import com.yx.fridgebutler.service.ExpService;
import com.yx.fridgebutler.service.GamificationService;
import com.yx.fridgebutler.util.JwtUtil;
import com.yx.fridgebutler.util.UserContextUtil;
import com.yx.fridgebutler.vo.gamification.ExpLogVO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(GamificationController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class GamificationControllerTest {

    private static final Long USER_ID = 7L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GamificationService gamificationService;

    @MockitoBean
    private ExpService expService;

    @MockitoBean
    private AchievementSettingService achievementSettingService;

    @MockitoBean
    private AchievementSettlementService achievementSettlementService;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private SysOperLogRepository sysOperLogRepository;

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void userCanUpdateSingleAchievementSetting() throws Exception {
        try (MockedStatic<UserContextUtil> userContext = mockStatic(UserContextUtil.class)) {
            userContext.when(UserContextUtil::getCurrentUserId).thenReturn(USER_ID);

            mockMvc.perform(post("/gamification/settings/update")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"panelHidden\":true}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));

            ArgumentCaptor<AchievementSettingsUpdateRequest> captor =
                    ArgumentCaptor.forClass(AchievementSettingsUpdateRequest.class);
            verify(achievementSettingService).updateSetting(eq(USER_ID), captor.capture());
            AchievementSettingsUpdateRequest request = captor.getValue();
            assertThat(request.getPanelHidden()).isTrue();
            assertThat(request.getAutoStreakProtect()).isNull();
            assertThat(request.getStreakProtectNotify()).isNull();
        }
    }

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void emptyAchievementSettingUpdateIsRejected() throws Exception {
        mockMvc.perform(post("/gamification/settings/update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", containsString("至少需要设置一项成就设置")));

        verifyNoInteractions(achievementSettingService);
    }

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void expLogRejectsOutOfRangePagination() throws Exception {
        mockMvc.perform(get("/gamification/exp-log").param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(get("/gamification/exp-log").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(expService);
    }

    @Test
    @WithMockUser(username = "tester", roles = "USER")
    void expLogAcceptsBoundaryPageSize() throws Exception {
        try (MockedStatic<UserContextUtil> userContext = mockStatic(UserContextUtil.class)) {
            userContext.when(UserContextUtil::getCurrentUserId).thenReturn(USER_ID);
            when(expService.getExpLogPage(eq(USER_ID), any(Pageable.class)))
                    .thenReturn(Page.<ExpLogVO>empty());

            mockMvc.perform(get("/gamification/exp-log")
                            .param("page", "1")
                            .param("size", "100"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));

            ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
            verify(expService).getExpLogPage(eq(USER_ID), captor.capture());
            assertThat(captor.getValue().getPageNumber()).isZero();
            assertThat(captor.getValue().getPageSize()).isEqualTo(100);
        }
    }
}
