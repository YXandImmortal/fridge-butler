package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.SysNotification;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_notification_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class SysNotificationRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");
    private static final String REMINDER_TYPE = "BIND_EMAIL_REMINDER";

    @Autowired
    private SysNotificationRepository notificationRepository;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    @Autowired
    private EntityManager entityManager;

    private SysUser user;
    private SysUser otherUser;

    @BeforeEach
    void setUp() {
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
        user = saveUser(role, "notification-user");
        otherUser = saveUser(role, "notification-other-user");
    }

    @Test
    void shouldMarkOnlyMatchingUnreadNotificationsAsRead() {
        SysNotification target = saveNotification(user, REMINDER_TYPE, (byte) 0, (byte) 0);
        SysNotification alreadyRead = saveNotification(user, REMINDER_TYPE, (byte) 1, (byte) 0);
        SysNotification deleted = saveNotification(user, REMINDER_TYPE, (byte) 0, (byte) 1);
        SysNotification otherType = saveNotification(user, "SYSTEM", (byte) 0, (byte) 0);
        SysNotification otherUsers = saveNotification(otherUser, REMINDER_TYPE, (byte) 0, (byte) 0);
        Instant readTime = BASE_TIME.plusSeconds(3600);

        int updated = notificationRepository.markAsReadByUser_IdAndType(
                user.getId(), REMINDER_TYPE, readTime);
        entityManager.flush();
        entityManager.clear();

        assertThat(updated).isEqualTo(1);
        SysNotification reloaded = notificationRepository.findById(target.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo((byte) 1);
        assertThat(reloaded.getReadTime()).isEqualTo(readTime);
        assertThat(notificationRepository.findByIdAndUserId(target.getId(), user.getId())).isPresent();
        assertThat(notificationRepository.findByIdAndUserId(target.getId(), otherUser.getId())).isEmpty();
        assertThat(notificationRepository.findById(alreadyRead.getId()).orElseThrow().getReadTime()).isNull();
        assertThat(notificationRepository.findById(deleted.getId()).orElseThrow().getStatus()).isZero();
        assertThat(notificationRepository.findById(otherType.getId()).orElseThrow().getStatus()).isZero();
        assertThat(notificationRepository.findById(otherUsers.getId()).orElseThrow().getStatus()).isZero();
        assertThat(notificationRepository.countUnreadByUser_Id(user.getId())).isEqualTo(1);
        assertThat(notificationRepository.countUnreadByUser_IdAndType(
                otherUser.getId(), REMINDER_TYPE)).isEqualTo(1);
    }

    @Test
    void shouldMarkOnlySpecifiedUnreadIdsAsRead() {
        SysNotification target = saveNotification(user, "IMPORTANT_NOTICE", (byte) 0, (byte) 0);
        SysNotification notIncluded = saveNotification(user, "IMPORTANT_NOTICE", (byte) 0, (byte) 0);
        SysNotification alreadyRead = saveNotification(user, "IMPORTANT_NOTICE", (byte) 1, (byte) 0);
        SysNotification deleted = saveNotification(user, "IMPORTANT_NOTICE", (byte) 0, (byte) 1);
        Instant readTime = BASE_TIME.plusSeconds(7200);

        int updated = notificationRepository.markAsReadByIds(
                List.of(target.getId(), alreadyRead.getId(), deleted.getId()), readTime);
        entityManager.flush();
        entityManager.clear();

        assertThat(updated).isEqualTo(1);
        SysNotification reloaded = notificationRepository.findById(target.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo((byte) 1);
        assertThat(reloaded.getReadTime()).isEqualTo(readTime);
        SysNotification untouched = notificationRepository.findById(notIncluded.getId()).orElseThrow();
        assertThat(untouched.getStatus()).isZero();
        assertThat(untouched.getReadTime()).isNull();
        assertThat(notificationRepository.findById(alreadyRead.getId()).orElseThrow().getReadTime()).isNull();
        assertThat(notificationRepository.findById(deleted.getId()).orElseThrow().getStatus()).isZero();
        assertThat(notificationRepository.countUnreadByUser_IdAndType(
                user.getId(), "IMPORTANT_NOTICE")).isEqualTo(1);
    }

    private SysUser saveUser(SysRole role, String username) {
        return userRepository.save(SysUser.builder()
                .username(username)
                .password("{noop}test-password")
                .role(role)
                .avatar("bot")
                .guideCompleted(false)
                .isActivated(true)
                .createTime(BASE_TIME)
                .isDeleted(false)
                .build());
    }

    private SysNotification saveNotification(SysUser owner, String type, byte status, byte isDeleted) {
        return notificationRepository.save(SysNotification.builder()
                .user(owner)
                .title("测试通知")
                .content("测试内容")
                .type(type)
                .priority((byte) 0)
                .status(status)
                .createTime(BASE_TIME)
                .isDeleted(isDeleted)
                .build());
    }
}
