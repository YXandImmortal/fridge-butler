package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.dto.wechat.WechatSession;
import com.yx.fridgebutler.entity.SysActivationKey;
import com.yx.fridgebutler.entity.SysConfig;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.repository.SysActivationKeyRepository;
import com.yx.fridgebutler.repository.SysConfigRepository;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.repository.SysUserWechatRepository;
import com.yx.fridgebutler.service.WechatMiniProgramClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 微信新用户首次登录与激活密钥完整流程集成测试。
 * <p>使用 H2 与 Mock 微信客户端，验证两步登录、自动注册、未激活拦截及激活密钥换发新 Token。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wechat_activation_flow;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
        "jwt.expiration=3600000",
        "jwt.remember-me-expiration=2592000000",
        "spring.mail.host=localhost",
        "spring.mail.port=2525",
        "spring.mail.username=test",
        "spring.mail.password=test",
        "spring.mail.properties.mail.smtp.auth=false",
        "spring.mail.properties.mail.smtp.starttls.enable=false",
        "system.admin.auto-init.enabled=false",
        "system.data.init.enabled=false",
        "system.role.init.enabled=false",
        "system.badge.retrofit.enabled=false",
        "wechat.miniprogram.enabled=true",
        "wechat.miniprogram.app-id=wx-test-app",
        "wechat.miniprogram.app-secret=test-placeholder-secret",
        "logging.level.com.yx.fridgebutler=WARN"
})
@AutoConfigureMockMvc
class WechatActivationFlowIntegrationTest {

    private static final String APP_ID = "wx-test-app";
    private static final String MOBILE = "13900000001";
    private static final String OPENID = "openid-activation-flow";
    private static final String ACTIVATION_KEY = "WX-ACT-0001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SysRoleRepository roleRepository;

    @Autowired
    private SysConfigRepository configRepository;

    @Autowired
    private SysActivationKeyRepository activationKeyRepository;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysUserWechatRepository wechatRepository;

    @MockitoBean
    private WechatMiniProgramClient wechatMiniProgramClient;

    @Test
    void shouldRegisterViaWechatAndRequireActivationBeforeBusinessAccess() throws Exception {
        seedRoles();
        saveConfig("sys.register_open", "true");
        saveConfig("sys.require_activation_key", "true");
        Instant now = Instant.now();
        activationKeyRepository.save(SysActivationKey.builder()
                .keyCode(ACTIVATION_KEY)
                .status("UNUSED")
                .remark("微信激活流程测试")
                .createTime(now)
                .updateTime(now)
                .build());

        when(wechatMiniProgramClient.code2Session("login-code"))
                .thenReturn(new WechatSession(OPENID, "union-activation"));
        when(wechatMiniProgramClient.getPhoneNumber("phone-code-1")).thenReturn(MOBILE);

        ObjectMapper mapper = new ObjectMapper();

        // 1. 首次微信登录：返回绑定票据，不创建用户
        MvcResult loginResult = mockMvc.perform(post("/auth/wechat/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"login-code\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.needBindPhone").value(true))
                .andExpect(jsonPath("$.data.bindTicket").isString())
                .andReturn();
        JsonNode loginJson = mapper.readTree(
                loginResult.getResponse().getContentAsString(StandardCharsets.UTF_8));
        String bindTicket = loginJson.path("data").path("bindTicket").asString();
        assertThat(bindTicket).isNotBlank();
        assertThat(userRepository.findByMobile(MOBILE)).isEmpty();

        // 2. 手机号绑定：自动注册并返回未激活登录凭证
        MvcResult bindResult = mockMvc.perform(post("/auth/wechat/bind-phone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "bindTicket", bindTicket,
                                "phoneCode", "phone-code-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.needActivation").value(true))
                .andExpect(jsonPath("$.data.isActivated").value(false))
                .andExpect(jsonPath("$.data.token").isString())
                .andReturn();
        JsonNode bindJson = mapper.readTree(
                bindResult.getResponse().getContentAsString(StandardCharsets.UTF_8));
        String unactivatedToken = bindJson.path("data").path("token").asString();
        assertThat(unactivatedToken).isNotBlank();

        SysUser created = userRepository.findByMobile(MOBILE).orElseThrow();
        assertThat(created.getUsername()).startsWith("wx_");
        assertThat(created.getRoleId()).isEqualTo(2L);
        assertThat(created.getIsActivated()).isFalse();
        assertThat(created.getPasswordUpdatedAt()).isNotNull();
        assertThat(wechatRepository.findByAppIdAndOpenid(APP_ID, OPENID))
                .isPresent()
                .get()
                .extracting(binding -> binding.getUserId())
                .isEqualTo(created.getId());

        // 3. 未激活 JWT 访问业务接口被拦截
        mockMvc.perform(get("/fridge/list")
                        .header("Authorization", "Bearer " + unactivatedToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(460));

        // 4. 使用激活密钥换取新 Token
        MvcResult activationResult = mockMvc.perform(post("/api/activation-key/verify")
                        .contextPath("/api")
                        .header("Authorization", "Bearer " + unactivatedToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyCode\":\"WX-ACT-0001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isActivated").value(true))
                .andExpect(jsonPath("$.data.needActivation").value(false))
                .andReturn();
        JsonNode activationJson = mapper.readTree(
                activationResult.getResponse().getContentAsString(StandardCharsets.UTF_8));
        String activatedToken = activationJson.path("data").path("token").asString();
        assertThat(activatedToken).isNotBlank().isNotEqualTo(unactivatedToken);

        // 5. 新 Token 可正常访问业务接口
        mockMvc.perform(get("/fridge/list")
                        .header("Authorization", "Bearer " + activatedToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        assertThat(activationKeyRepository.findByKeyCode(ACTIVATION_KEY))
                .isPresent()
                .get()
                .extracting(SysActivationKey::getStatus)
                .isEqualTo("BOUND");
    }

    private void seedRoles() {
        roleRepository.saveAndFlush(SysRole.builder()
                .roleName("超级管理员")
                .roleCode("SUPER_ADMIN")
                .isDeleted(false)
                .build());
        roleRepository.saveAndFlush(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
    }

    private void saveConfig(String key, String value) {
        configRepository.saveAndFlush(SysConfig.builder()
                .configKey(key)
                .configValue(value)
                .updateTime(Instant.now())
                .build());
    }
}
