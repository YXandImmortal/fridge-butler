package com.yx.fridgebutler.job;

import com.yx.fridgebutler.entity.AiChatMessage;
import com.yx.fridgebutler.entity.AiChatSession;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.repository.AiChatMessageRepository;
import com.yx.fridgebutler.repository.AiChatSessionRepository;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;

@DataJpaTest
@Import(AIChatHistoryCleanupJob.class)
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_cleanup_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "ai.history.retention-days=7",
        "ai.history.purge-days=30"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AIChatHistoryCleanupJobTest {

    @Autowired
    private AIChatHistoryCleanupJob cleanupJob;

    @MockitoSpyBean
    private AiChatMessageRepository messageRepository;

    @MockitoSpyBean
    private AiChatSessionRepository sessionRepository;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    private SysUser user;

    @BeforeEach
    void setUp() {
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
        user = userRepository.save(SysUser.builder()
                .username("cleanup-test-user")
                .password("{noop}test-password")
                .role(role)
                .avatar("bot")
                .guideCompleted(false)
                .isActivated(true)
                .createTime(Instant.now())
                .isDeleted(false)
                .build());
    }

    @AfterEach
    void tearDown() {
        messageRepository.deleteAll();
        sessionRepository.deleteAll();
        userRepository.deleteAll();
        roleRepository.deleteAll();
    }

    @Test
    void shouldPurgeOnlyExpiredSoftDeletedSessionsAndDeleteMessagesFirst() {
        Instant now = Instant.now();
        AiChatSession expiredDeleted = saveSession(
                "expired-deleted", now.minus(31, ChronoUnit.DAYS), (byte) 1);
        AiChatSession recentDeleted = saveSession(
                "recent-deleted", now.minus(1, ChronoUnit.DAYS), (byte) 1);
        AiChatSession expiredActive = saveSession(
                "expired-active", now.minus(40, ChronoUnit.DAYS), (byte) 0);
        saveMessage(expiredDeleted, "应当物理删除");
        saveMessage(recentDeleted, "软删除时间不足，应当保留");
        saveMessage(expiredActive, "会话未软删除，应当保留");

        cleanupJob.purgeSoftDeletedData();

        InOrder deletionOrder = inOrder(messageRepository, sessionRepository);
        deletionOrder.verify(messageRepository)
                .deleteBySessionSessionIdIn(List.of("expired-deleted"));
        deletionOrder.verify(sessionRepository).deleteAll(anyIterable());

        assertThat(sessionRepository.findBySessionSessionId("expired-deleted")).isEmpty();
        assertThat(messageRepository.findBySessionSessionIdOrderByCreateTimeAsc("expired-deleted"))
                .isEmpty();
        assertThat(sessionRepository.findBySessionSessionId("recent-deleted")).isPresent();
        assertThat(messageRepository.findBySessionSessionIdOrderByCreateTimeAsc("recent-deleted"))
                .hasSize(1);
        assertThat(sessionRepository.findBySessionSessionId("expired-active")).isPresent();
        assertThat(messageRepository.findBySessionSessionIdOrderByCreateTimeAsc("expired-active"))
                .hasSize(1);
    }

    @Test
    void shouldRollbackMessageDeletionWhenSessionDeletionFails() {
        AiChatSession expiredDeleted = saveSession(
                "rollback-session", Instant.now().minus(31, ChronoUnit.DAYS), (byte) 1);
        saveMessage(expiredDeleted, "会话删除失败后必须保留这条消息");
        doThrow(new IllegalStateException("模拟会话删除失败"))
                .when(sessionRepository).deleteAll(anyIterable());

        assertThatThrownBy(cleanupJob::purgeSoftDeletedData)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("模拟会话删除失败");

        assertThat(sessionRepository.findBySessionSessionId("rollback-session")).isPresent();
        assertThat(messageRepository.findBySessionSessionIdOrderByCreateTimeAsc("rollback-session"))
                .hasSize(1)
                .first()
                .extracting(AiChatMessage::getContent)
                .isEqualTo("会话删除失败后必须保留这条消息");
    }

    private AiChatSession saveSession(String sessionId, Instant lastActiveTime, byte isDeleted) {
        return sessionRepository.save(AiChatSession.builder()
                .sessionId(sessionId)
                .user(user)
                .title("清理测试会话")
                .lastActiveTime(lastActiveTime)
                .isDeleted(isDeleted)
                .createTime(Instant.now())
                .updateTime(Instant.now())
                .build());
    }

    private void saveMessage(AiChatSession session, String content) {
        messageRepository.save(AiChatMessage.builder()
                .chatSession(session)
                .role("user")
                .content(content)
                .createTime(Instant.now())
                .build());
    }
}
