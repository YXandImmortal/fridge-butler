package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.AiChatMessage;
import com.yx.fridgebutler.entity.AiChatSession;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class AiChatMessageRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private AiChatMessageRepository messageRepository;

    @Autowired
    private AiChatSessionRepository sessionRepository;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    @Autowired
    private EntityManager entityManager;

    private SysUser user;
    private AiChatSession session;

    @BeforeEach
    void setUp() {
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());

        user = userRepository.save(SysUser.builder()
                .username("repository-test-user")
                .password("{noop}test-password")
                .role(role)
                .avatar("bot")
                .guideCompleted(false)
                .isActivated(true)
                .createTime(BASE_TIME)
                .isDeleted(false)
                .build());

        session = sessionRepository.save(newSession("session-1", user, BASE_TIME));
    }

    @Test
    void shouldQueryMessagesInOrderAndMapAttachmentArray() {
        List<Map<String, Object>> attachments = List.of(
                Map.of("type", "item", "id", 7, "name", "牛奶", "fridgeName", "厨房冰箱"),
                Map.of("type", "item", "id", 8, "name", "鸡蛋", "fridgeName", "厨房冰箱")
        );
        AiChatMessage earlier = AiChatMessage.builder()
                .chatSession(session)
                .role("user")
                .content("冰箱里还有什么？")
                .messageType("text")
                .attachments(attachments)
                .createTime(BASE_TIME)
                .build();
        AiChatMessage later = AiChatMessage.builder()
                .chatSession(session)
                .role("assistant")
                .content("有牛奶和鸡蛋。")
                .messageType("text")
                .createTime(BASE_TIME.plus(1, ChronoUnit.MINUTES))
                .build();
        messageRepository.saveAll(List.of(later, earlier));
        entityManager.flush();
        entityManager.clear();

        List<AiChatMessage> messages = messageRepository
                .findBySessionSessionIdOrderByCreateTimeAsc("session-1");

        assertThat(messages).hasSize(2);
        assertThat(messages).extracting(AiChatMessage::getRole)
                .containsExactly("user", "assistant");
        AiChatMessage loaded = messages.getFirst();
        assertThat(loaded.getChatSession().getSessionId()).isEqualTo("session-1");
        assertThat(loaded.getSessionId()).isEqualTo("session-1");
        assertThat(loaded.getAttachments()).hasSize(2);
        assertThat(loaded.getAttachments().get(0))
                .containsEntry("type", "item")
                .containsEntry("id", 7)
                .containsEntry("name", "牛奶")
                .containsEntry("fridgeName", "厨房冰箱");
        assertThat(loaded.getAttachments().get(1))
                .containsEntry("id", 8)
                .containsEntry("name", "鸡蛋");

        assertThat(sessionRepository.findBySessionSessionId("session-1"))
                .isPresent()
                .get()
                .extracting(AiChatSession::getUserId)
                .isEqualTo(user.getId());
        assertThat(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(
                "session-1", user.getId(), (byte) 0)).isPresent();
        assertThat(sessionRepository.findBySessionSessionIdAndUserIdAndIsDeleted(
                "session-1", -1L, (byte) 0)).isEmpty();
    }

    @Test
    void shouldDeleteOnlyMessagesOfSpecifiedSessions() {
        AiChatSession otherSession = sessionRepository.save(
                newSession("session-2", user, BASE_TIME.plus(2, ChronoUnit.MINUTES)));
        messageRepository.save(AiChatMessage.builder()
                .chatSession(session)
                .role("user")
                .content("删除这条消息")
                .createTime(BASE_TIME)
                .build());
        messageRepository.save(AiChatMessage.builder()
                .chatSession(otherSession)
                .role("user")
                .content("保留其他会话的消息")
                .createTime(BASE_TIME)
                .build());
        entityManager.flush();
        entityManager.clear();

        messageRepository.deleteBySessionSessionIdIn(List.of("session-1"));
        entityManager.flush();
        entityManager.clear();

        assertThat(messageRepository.findBySessionSessionIdOrderByCreateTimeAsc("session-1"))
                .isEmpty();
        assertThat(messageRepository.findBySessionSessionIdOrderByCreateTimeAsc("session-2"))
                .hasSize(1);
        assertThat(sessionRepository.findBySessionSessionId("session-1")).isPresent();
        assertThat(sessionRepository.findBySessionSessionId("session-2")).isPresent();
    }

    @Test
    void shouldQuerySessionsByUserDeletionStatusAndLastActiveTime() {
        AiChatSession older = sessionRepository.save(
                newSession("session-older", user, BASE_TIME.minusSeconds(3600)));
        AiChatSession newer = sessionRepository.save(
                newSession("session-newer", user, BASE_TIME.plusSeconds(3600)));
        AiChatSession deleted = newSession("session-deleted", user, BASE_TIME.plusSeconds(7200));
        deleted.setIsDeleted((byte) 1);
        sessionRepository.save(deleted);

        assertThat(sessionRepository.findByUser_IdAndIsDeletedOrderByLastActiveTimeDesc(
                user.getId(), (byte) 0))
                .extracting(AiChatSession::getSessionId)
                .containsExactly("session-newer", "session-1", "session-older");
        assertThat(sessionRepository.findByUser_IdAndIsDeletedOrderByLastActiveTimeDesc(
                user.getId(), (byte) 1))
                .extracting(AiChatSession::getSessionId)
                .containsExactly("session-deleted");
        assertThat(sessionRepository.findByUser_IdAndIsDeletedOrderByLastActiveTimeDesc(
                -1L, (byte) 0)).isEmpty();
        assertThat(sessionRepository.findByLastActiveTimeBeforeAndIsDeleted(BASE_TIME, (byte) 0))
                .extracting(AiChatSession::getId)
                .containsExactly(older.getId());
        assertThat(sessionRepository.findByLastActiveTimeBeforeAndIsDeleted(
                BASE_TIME.plusSeconds(10800), (byte) 1))
                .extracting(AiChatSession::getId)
                .containsExactly(deleted.getId());
    }

    private AiChatSession newSession(String sessionId, SysUser owner, Instant lastActiveTime) {
        return AiChatSession.builder()
                .sessionId(sessionId)
                .user(owner)
                .title("测试会话")
                .lastActiveTime(lastActiveTime)
                .isDeleted((byte) 0)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .build();
    }
}
