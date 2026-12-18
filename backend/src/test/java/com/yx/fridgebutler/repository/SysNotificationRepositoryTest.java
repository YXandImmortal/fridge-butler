package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.SysNotification;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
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
    private BizFridgeRepository fridgeRepository;

    @Autowired
    private BizFridgeItemRepository itemRepository;

    @Autowired
    private EntityManager entityManager;

    private SysUser user;
    private SysUser otherUser;
    private BizFridge fridge;
    private BizFridgeItem item;

    @BeforeEach
    void setUp() {
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
        user = saveUser(role, "notification-user");
        otherUser = saveUser(role, "notification-other-user");
        fridge = fridgeRepository.save(BizFridge.builder()
                .fridgeName("厨房冰箱")
                .owner(user)
                .isDefault(true)
                .createTime(BASE_TIME)
                .status(true)
                .isDeleted(false)
                .build());
        item = itemRepository.save(BizFridgeItem.builder()
                .fridge(fridge)
                .itemName("牛奶")
                .operator(user)
                .itemNum(BigDecimal.ONE)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .isDeleted(false)
                .build());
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

    @Test
    void shouldFilterNotificationsByTypeStatusAndTime() {
        SysNotification latest = saveNotification(user, "IMPORTANT_NOTICE", (byte) 0, (byte) 0,
                "重要提醒", BASE_TIME.plusSeconds(3600));
        SysNotification older = saveNotification(user, "IMPORTANT_NOTICE", (byte) 0, (byte) 0,
                "重要提醒", BASE_TIME.minusSeconds(3600));
        saveNotification(user, "IMPORTANT_NOTICE", (byte) 1, (byte) 0,
                "已读提醒", BASE_TIME.plusSeconds(7200));
        saveNotification(user, "IMPORTANT_NOTICE", (byte) 0, (byte) 1,
                "已删除提醒", BASE_TIME.plusSeconds(7200));
        saveNotification(otherUser, "IMPORTANT_NOTICE", (byte) 0, (byte) 0,
                "其他用户提醒", BASE_TIME);

        assertThat(notificationRepository.findByUser_IdAndTypeAndStatus(
                user.getId(), "IMPORTANT_NOTICE", 0, PageRequest.of(0, 10)))
                .extracting(SysNotification::getId)
                .containsExactly(latest.getId(), older.getId());
        assertThat(notificationRepository.findByUser_IdAndTypeAndStatus(
                user.getId(), null, null, PageRequest.of(0, 10)))
                .hasSize(3);
        assertThat(notificationRepository.existsByTypeAndTitleAndCreateTimeGreaterThanEqual(
                "IMPORTANT_NOTICE", "重要提醒", BASE_TIME)).isTrue();
        assertThat(notificationRepository.existsByTypeAndTitleAndCreateTimeGreaterThanEqual(
                "IMPORTANT_NOTICE", "重要提醒", BASE_TIME.plusSeconds(7200))).isFalse();
        assertThat(notificationRepository.existsByUser_IdAndTypeAndCreateTimeGreaterThanEqual(
                user.getId(), "IMPORTANT_NOTICE", BASE_TIME)).isTrue();
        assertThat(notificationRepository.existsByUser_IdAndTypeAndCreateTimeGreaterThanEqual(
                otherUser.getId(), "IMPORTANT_NOTICE", BASE_TIME.plusSeconds(3600))).isFalse();
        assertThat(notificationRepository.findUnreadByUser_IdAndType(
                user.getId(), "IMPORTANT_NOTICE", PageRequest.of(0, 1)))
                .extracting(SysNotification::getId)
                .containsExactly(latest.getId());
    }

    @Test
    void shouldCheckUnreadNotificationsThroughFridgeAndItemAssociations() {
        saveNotification(user, "CAPACITY_WARNING", (byte) 0, (byte) 0);
        saveNotification(user, "CAPACITY_WARNING", (byte) 1, (byte) 0);
        saveNotification(user, "EXPIRING", (byte) 0, (byte) 0);
        saveNotification(user, "EXPIRING", (byte) 0, (byte) 1);

        assertThat(notificationRepository.existsUnreadByFridge_IdAndType(
                fridge.getId(), "CAPACITY_WARNING")).isTrue();
        assertThat(notificationRepository.existsUnreadByFridge_IdAndType(
                fridge.getId(), "UNKNOWN")).isFalse();
        assertThat(notificationRepository.existsUnreadByUser_IdAndItemIdAndType(
                user.getId(), item.getId(), "EXPIRING")).isTrue();
        assertThat(notificationRepository.existsUnreadByUser_IdAndItemIdAndType(
                otherUser.getId(), item.getId(), "EXPIRING")).isFalse();
        assertThat(notificationRepository.existsUnreadByUser_IdAndItemIdAndType(
                user.getId(), -1L, "EXPIRING")).isFalse();
        assertThat(notificationRepository.existsUnreadByUser_IdAndItemIdAndType(
                user.getId(), item.getId(), "UNKNOWN")).isFalse();
    }

    @Test
    void shouldMarkAllAndCapacityWarningsAsRead() {
        SysNotification first = saveNotification(user, "SYSTEM", (byte) 0, (byte) 0);
        SysNotification second = saveNotification(user, "SYSTEM", (byte) 0, (byte) 0);
        saveNotification(user, "SYSTEM", (byte) 1, (byte) 0);
        SysNotification otherUsers = saveNotification(otherUser, "SYSTEM", (byte) 0, (byte) 0);
        SysNotification capacity = saveNotification(user, "CAPACITY_WARNING", (byte) 0, (byte) 0);

        int capacityUpdated = notificationRepository.markCapacityWarningAsReadByFridge_Id(
                fridge.getId(), "CAPACITY_WARNING");
        entityManager.flush();
        entityManager.clear();
        assertThat(capacityUpdated).isEqualTo(1);
        assertThat(notificationRepository.findById(capacity.getId()).orElseThrow().getStatus())
                .isEqualTo((byte) 1);

        int allUpdated = notificationRepository.markAllAsReadByUser_Id(user.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(allUpdated).isEqualTo(2);
        assertThat(notificationRepository.findById(first.getId()).orElseThrow().getStatus())
                .isEqualTo((byte) 1);
        assertThat(notificationRepository.findById(second.getId()).orElseThrow().getStatus())
                .isEqualTo((byte) 1);
        assertThat(notificationRepository.findById(otherUsers.getId()).orElseThrow().getStatus())
                .isZero();
    }

    @Test
    void shouldSoftDeleteOnlyOwnedNotification() {
        SysNotification target = saveNotification(user, "SYSTEM", (byte) 0, (byte) 0);
        SysNotification otherUsers = saveNotification(otherUser, "SYSTEM", (byte) 0, (byte) 0);

        int wrongOwner = notificationRepository.softDeleteByIdAndUserId(target.getId(), otherUser.getId());
        int updated = notificationRepository.softDeleteByIdAndUserId(target.getId(), user.getId());
        int repeated = notificationRepository.softDeleteByIdAndUserId(target.getId(), user.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(wrongOwner).isZero();
        assertThat(updated).isEqualTo(1);
        assertThat(repeated).isZero();
        assertThat(notificationRepository.findById(target.getId()).orElseThrow().getIsDeleted())
                .isEqualTo((byte) 1);
        assertThat(notificationRepository.findById(otherUsers.getId()).orElseThrow().getIsDeleted())
                .isZero();
    }

    @Test
    void shouldCountUnreadGroupedByType() {
        saveNotification(user, "SYSTEM", (byte) 0, (byte) 0);
        saveNotification(user, "SYSTEM", (byte) 0, (byte) 0);
        saveNotification(user, "IMPORTANT_NOTICE", (byte) 0, (byte) 0);
        saveNotification(user, "SYSTEM", (byte) 1, (byte) 0);
        saveNotification(user, "SYSTEM", (byte) 0, (byte) 1);
        saveNotification(otherUser, "SYSTEM", (byte) 0, (byte) 0);
        entityManager.flush();

        List<Object[]> rows = notificationRepository.countUnreadGroupByType(user.getId());

        assertThat(rows).hasSize(2);
        for (Object[] row : rows) {
            String type = String.valueOf(row[0]);
            long count = ((Number) row[1]).longValue();
            if ("SYSTEM".equals(type)) {
                assertThat(count).isEqualTo(2L);
            } else if ("IMPORTANT_NOTICE".equals(type)) {
                assertThat(count).isEqualTo(1L);
            } else {
                throw new AssertionError("unexpected notification type: " + type);
            }
        }
    }

    @Test
    void shouldMarkUnreadTypeExceptKeepIdAsRead() {
        SysNotification latest = saveNotification(user, "IMPORTANT_NOTICE", (byte) 0, (byte) 0);
        SysNotification older1 = saveNotification(user, "IMPORTANT_NOTICE", (byte) 0, (byte) 0,
                "旧通知1", BASE_TIME.minusSeconds(60));
        SysNotification older2 = saveNotification(user, "IMPORTANT_NOTICE", (byte) 0, (byte) 0,
                "旧通知2", BASE_TIME.minusSeconds(120));
        SysNotification alreadyRead = saveNotification(user, "IMPORTANT_NOTICE", (byte) 1, (byte) 0,
                "已读", BASE_TIME.minusSeconds(180));
        SysNotification deleted = saveNotification(user, "IMPORTANT_NOTICE", (byte) 0, (byte) 1,
                "已删除", BASE_TIME.minusSeconds(240));
        SysNotification otherType = saveNotification(user, "SYSTEM", (byte) 0, (byte) 0,
                "其它类型", BASE_TIME.minusSeconds(300));
        SysNotification otherUserNotification = saveNotification(otherUser, "IMPORTANT_NOTICE", (byte) 0, (byte) 0,
                "其他用户", BASE_TIME.minusSeconds(360));
        Instant readTime = BASE_TIME.plusSeconds(600);

        int updated = notificationRepository.markUnreadByUser_IdAndTypeExceptId(
                user.getId(), "IMPORTANT_NOTICE", latest.getId(), readTime);
        entityManager.flush();
        entityManager.clear();

        assertThat(updated).isEqualTo(2);
        assertThat(notificationRepository.findById(older1.getId()).orElseThrow().getStatus()).isEqualTo((byte) 1);
        assertThat(notificationRepository.findById(older1.getId()).orElseThrow().getReadTime()).isEqualTo(readTime);
        assertThat(notificationRepository.findById(older2.getId()).orElseThrow().getStatus()).isEqualTo((byte) 1);
        assertThat(notificationRepository.findById(older2.getId()).orElseThrow().getReadTime()).isEqualTo(readTime);
        assertThat(notificationRepository.findById(latest.getId()).orElseThrow().getStatus()).isZero();
        assertThat(notificationRepository.findById(alreadyRead.getId()).orElseThrow().getReadTime()).isNull();
        assertThat(notificationRepository.findById(deleted.getId()).orElseThrow().getStatus()).isZero();
        assertThat(notificationRepository.findById(otherType.getId()).orElseThrow().getStatus()).isZero();
        assertThat(notificationRepository.findById(otherUserNotification.getId()).orElseThrow().getStatus()).isZero();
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
        return saveNotification(owner, type, status, isDeleted, "测试通知", BASE_TIME);
    }

    private SysNotification saveNotification(SysUser owner, String type, byte status, byte isDeleted,
                                             String title, Instant createTime) {
        return notificationRepository.save(SysNotification.builder()
                .user(owner)
                .fridge(fridge)
                .item(item)
                .title(title)
                .content("测试内容")
                .type(type)
                .priority((byte) 0)
                .status(status)
                .createTime(createTime)
                .isDeleted(isDeleted)
                .build());
    }
}
