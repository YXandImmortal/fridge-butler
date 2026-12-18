package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.SysImportantNotice;
import com.yx.fridgebutler.entity.SysNotification;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.NotificationType;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.SysImportantNoticeRepository;
import com.yx.fridgebutler.repository.SysNotificationRepository;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.vo.notification.ImportantNoticeVO;
import com.yx.fridgebutler.vo.notification.NotificationPollVO;
import com.yx.fridgebutler.vo.notification.NotificationSummaryVO;
import com.yx.fridgebutler.vo.notification.NotificationVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final String USERNAME = "notification-tester";
    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Mock
    private SysNotificationRepository notificationRepository;

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private BizFridgeItemRepository itemRepository;

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private SysRoleRepository roleRepository;

    @Mock
    private SysImportantNoticeRepository importantNoticeRepository;

    @InjectMocks
    private NotificationServiceImpl notificationService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(USERNAME, null, List.of()));
        SysUser user = SysUser.builder().id(USER_ID).username(USERNAME).build();
        lenient().when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(user));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldListNotificationsWithNormalizedPageAndViewData() {
        SysNotification notification = notification(1L, NotificationType.SYSTEM);
        when(notificationRepository.findByUser_IdAndTypeAndStatus(
                eq(USER_ID), eq("SYSTEM"), eq(0), any(Pageable.class)))
                .thenReturn(List.of(notification));

        List<NotificationVO> result = notificationService.listNotifications("SYSTEM", 0, -1, 10);

        assertThat(result).hasSize(1);
        NotificationVO vo = result.getFirst();
        assertThat(vo.getId()).isEqualTo(1L);
        assertThat(vo.getTypeLabel()).isEqualTo("系统通知");
        assertThat(vo.getStatus()).isEqualTo("UNREAD");
        assertThat(vo.getCreateTime()).isEqualTo("2026-12-09 08:00:00");
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationRepository).findByUser_IdAndTypeAndStatus(
                eq(USER_ID), eq("SYSTEM"), eq(0), captor.capture());
        assertThat(captor.getValue().getPageNumber()).isZero();
        assertThat(captor.getValue().getPageSize()).isEqualTo(10);
    }

    @Test
    void shouldReturnUnreadCountAndTypedSummary() {
        when(notificationRepository.countUnreadByUser_Id(USER_ID)).thenReturn(8L);
        when(notificationRepository.countUnreadGroupByType(USER_ID)).thenReturn(List.of(
                new Object[]{NotificationType.EXPIRED.name(), 1L},
                new Object[]{NotificationType.EXPIRING_CRITICAL.name(), 1L},
                new Object[]{NotificationType.EXPIRING_WARNING.name(), 1L},
                new Object[]{NotificationType.EXPIRING_NOTICE.name(), 1L},
                new Object[]{NotificationType.CAPACITY_WARNING.name(), 1L},
                new Object[]{NotificationType.IMPORTANT_NOTICE.name(), 2L},
                new Object[]{NotificationType.BIND_EMAIL_REMINDER.name(), 1L},
                new Object[]{NotificationType.SYSTEM.name(), 1L},
                new Object[]{"UNKNOWN_TYPE", 1L}
        ));

        Long unread = notificationService.getUnreadCount();
        NotificationSummaryVO summary = notificationService.getSummary();

        assertThat(unread).isEqualTo(8L);
        assertThat(summary.getTotalUnread()).isEqualTo(10L);
        assertThat(summary.getExpiredCount()).isEqualTo(1L);
        assertThat(summary.getExpiringCriticalCount()).isEqualTo(1L);
        assertThat(summary.getExpiringWarningCount()).isEqualTo(1L);
        assertThat(summary.getExpiringNoticeCount()).isEqualTo(1L);
        assertThat(summary.getCapacityWarningCount()).isEqualTo(1L);
        assertThat(summary.getImportantNoticeCount()).isEqualTo(2L);
        assertThat(summary.getBindEmailReminderCount()).isEqualTo(1L);
        assertThat(summary.getSystemNotificationCount()).isEqualTo(1L);
    }

    @Test
    void shouldReturnPollDataAndCleanOlderImportantNotices() {
        SysNotification latest = notification(11L, NotificationType.IMPORTANT_NOTICE);
        SysNotification older = notification(10L, NotificationType.IMPORTANT_NOTICE);
        when(notificationRepository.findUnreadByUser_IdAndType(
                eq(USER_ID), eq(NotificationType.IMPORTANT_NOTICE.name()), any(Pageable.class)))
                .thenReturn(List.of(latest, older));
        when(notificationRepository.markUnreadByUser_IdAndTypeExceptId(
                eq(USER_ID), eq(NotificationType.IMPORTANT_NOTICE.name()), eq(11L), any(Instant.class)))
                .thenReturn(1);
        when(notificationRepository.countUnreadGroupByType(USER_ID)).thenReturn(List.of(
                new Object[]{NotificationType.IMPORTANT_NOTICE.name(), 1L},
                new Object[]{NotificationType.SYSTEM.name(), 2L}
        ));

        NotificationPollVO poll = notificationService.getPollData();

        assertThat(poll.getUnreadCount()).isEqualTo(3L);
        assertThat(poll.getSummary().getTotalUnread()).isEqualTo(3L);
        assertThat(poll.getSummary().getImportantNoticeCount()).isEqualTo(1L);
        assertThat(poll.getSummary().getSystemNotificationCount()).isEqualTo(2L);
        assertThat(poll.getLatestImportantNotice()).isNotNull();
        assertThat(poll.getLatestImportantNotice().getId()).isEqualTo(11L);
        verify(userRepository, times(1)).findByUsername(USERNAME);
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationRepository).findUnreadByUser_IdAndType(
                eq(USER_ID), eq(NotificationType.IMPORTANT_NOTICE.name()), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(2);
        verify(notificationRepository).markUnreadByUser_IdAndTypeExceptId(
                eq(USER_ID), eq(NotificationType.IMPORTANT_NOTICE.name()), eq(11L), any(Instant.class));
    }

    @Test
    void shouldReturnPollDataWithoutCleanupWhenOnlyOneImportantNotice() {
        SysNotification latest = notification(12L, NotificationType.IMPORTANT_NOTICE);
        when(notificationRepository.findUnreadByUser_IdAndType(
                eq(USER_ID), eq(NotificationType.IMPORTANT_NOTICE.name()), any(Pageable.class)))
                .thenReturn(List.of(latest));
        when(notificationRepository.countUnreadGroupByType(USER_ID)).thenReturn(List.<Object[]>of(
                new Object[]{NotificationType.IMPORTANT_NOTICE.name(), 1L}
        ));

        NotificationPollVO poll = notificationService.getPollData();

        assertThat(poll.getUnreadCount()).isEqualTo(1L);
        assertThat(poll.getSummary().getImportantNoticeCount()).isEqualTo(1L);
        assertThat(poll.getLatestImportantNotice()).isNotNull();
        assertThat(poll.getLatestImportantNotice().getId()).isEqualTo(12L);
        verify(notificationRepository, never()).markUnreadByUser_IdAndTypeExceptId(
                any(), anyString(), any(), any());
    }

    @Test
    void shouldMarkOwnedNotificationAndAllNotificationsAsRead() {
        SysNotification notification = notification(1L, NotificationType.SYSTEM);
        when(notificationRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(notification));
        when(notificationRepository.markAllAsReadByUser_Id(USER_ID)).thenReturn(3);

        notificationService.markAsRead(1L);
        notificationService.markAllAsRead();

        assertThat(notification.getStatus()).isEqualTo((byte) 1);
        assertThat(notification.getReadTime()).isNotNull();
        verify(notificationRepository).save(notification);
        verify(notificationRepository).markAllAsReadByUser_Id(USER_ID);
    }

    @Test
    void shouldSoftDeleteOwnedNotificationAndRejectSecondDelete() {
        when(notificationRepository.softDeleteByIdAndUserId(1L, USER_ID))
                .thenReturn(1, 0);

        notificationService.deleteNotification(1L);

        assertThatThrownBy(() -> notificationService.deleteNotification(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.notificationNotFound().getMessage());
        verify(notificationRepository, times(2)).softDeleteByIdAndUserId(1L, USER_ID);
    }

    @Test
    void shouldGenerateEachExpiringTypeOnceAndSkipDuplicatesAndFutureItems() {
        LocalDate today = LocalDate.now();
        BizFridge fridge = BizFridge.builder().id(20L).fridgeName("厨房冰箱").status(true).isDeleted(false).build();
        fridge.setOwnerId(USER_ID);
        BizFridge deleted = BizFridge.builder().id(21L).status(true).isDeleted(true).build();
        BizFridge disabled = BizFridge.builder().id(22L).status(false).isDeleted(false).build();
        when(fridgeRepository.findAll()).thenReturn(List.of(fridge, deleted, disabled));
        List<BizFridgeItem> items = List.of(
                item(1L, "过期牛奶", today.minusDays(10), 5),
                item(2L, "明天过期", today, 1),
                item(3L, "三天过期", today, 3),
                item(4L, "七天过期", today, 7),
                item(5L, "远期物品", today, 8),
                item(6L, "重复过期", today.minusDays(1), 0),
                item(7L, "缺少日期", null, 5)
        );
        when(itemRepository.findByFridge_IdAndIsDeletedFalse(20L)).thenReturn(items);
        when(notificationRepository.existsUnreadByUser_IdAndItemIdAndType(
                eq(USER_ID), any(), anyString())).thenReturn(false);
        when(notificationRepository.existsUnreadByUser_IdAndItemIdAndType(
                USER_ID, 6L, NotificationType.EXPIRED.name())).thenReturn(true);

        notificationService.generateExpiringNotifications();

        ArgumentCaptor<SysNotification> captor = ArgumentCaptor.forClass(SysNotification.class);
        verify(notificationRepository, times(4)).save(captor.capture());
        List<SysNotification> saved = captor.getAllValues();
        assertThat(saved).extracting(SysNotification::getType)
                .containsExactly("EXPIRED", "EXPIRING_CRITICAL", "EXPIRING_WARNING", "EXPIRING_NOTICE");
        assertThat(saved).allMatch(n -> n.getUserId().equals(USER_ID)
                && n.getStatus() == 0 && n.getActionType().equals("VIEW_ITEM"));
        assertThat(saved.get(0).getTitle()).contains("已过期");
        assertThat(saved.get(1).getTitle()).contains("明天过期");
        assertThat(saved.get(2).getTitle()).contains("3 天后过期");
        assertThat(saved.get(3).getTitle()).contains("7 天后过期");
        verify(itemRepository, never()).findByFridge_IdAndIsDeletedFalse(21L);
        verify(itemRepository, never()).findByFridge_IdAndIsDeletedFalse(22L);
    }

    @Test
    void shouldCreateCapacityWarningOnlyWhenAbsentAndClearIt() {
        BizFridge fridge = BizFridge.builder().id(20L).fridgeName("厨房冰箱").build();
        fridge.setOwnerId(USER_ID);
        when(notificationRepository.existsUnreadByFridge_IdAndType(
                20L, NotificationType.CAPACITY_WARNING.name())).thenReturn(true, false);
        when(notificationRepository.markCapacityWarningAsReadByFridge_Id(
                20L, NotificationType.CAPACITY_WARNING.name())).thenReturn(1);

        notificationService.createCapacityWarningIfAbsent(fridge, 95);
        notificationService.createCapacityWarningIfAbsent(fridge, 95);
        notificationService.clearCapacityWarning(20L);

        ArgumentCaptor<SysNotification> captor = ArgumentCaptor.forClass(SysNotification.class);
        verify(notificationRepository).save(captor.capture());
        assertThat(captor.getValue().getContent()).contains("95%");
        assertThat(captor.getValue().getType()).isEqualTo("CAPACITY_WARNING");
        assertThat(captor.getValue().getActionType()).isEqualTo("VIEW_FRIDGE");
        verify(notificationRepository).markCapacityWarningAsReadByFridge_Id(
                20L, NotificationType.CAPACITY_WARNING.name());
    }

    @Test
    void shouldBroadcastImportantNoticeOnlyToActiveNormalUsers() {
        when(notificationRepository.existsByTypeAndTitleAndCreateTimeGreaterThanEqual(
                eq(NotificationType.IMPORTANT_NOTICE.name()), eq("系统维护"), any(Instant.class)))
                .thenReturn(false);
        when(roleRepository.findByRoleCode("SUPER_ADMIN"))
                .thenReturn(Optional.of(SysRole.builder().id(1L).build()));
        SysUser normal = user(7L, 2L, false);
        SysUser admin = user(8L, 1L, false);
        SysUser deleted = user(9L, 2L, true);
        when(userRepository.findAll()).thenReturn(List.of(normal, admin, deleted));

        notificationService.broadcastImportantNotice("系统维护", "今晚升级");

        ArgumentCaptor<SysImportantNotice> templateCaptor = ArgumentCaptor.forClass(SysImportantNotice.class);
        verify(importantNoticeRepository).save(templateCaptor.capture());
        assertThat(templateCaptor.getValue().getBroadcastCount()).isEqualTo(1);
        assertThat(templateCaptor.getValue().getStatus()).isZero();
        ArgumentCaptor<SysNotification> notificationCaptor = ArgumentCaptor.forClass(SysNotification.class);
        verify(notificationRepository).save(notificationCaptor.capture());
        assertThat(notificationCaptor.getValue().getUserId()).isEqualTo(7L);
        assertThat(notificationCaptor.getValue().getType()).isEqualTo("IMPORTANT_NOTICE");
    }

    @Test
    void shouldRejectDuplicateImportantBroadcast() {
        when(notificationRepository.existsByTypeAndTitleAndCreateTimeGreaterThanEqual(
                eq(NotificationType.IMPORTANT_NOTICE.name()), eq("重复通知"), any(Instant.class)))
                .thenReturn(true);

        assertThatThrownBy(() -> notificationService.broadcastImportantNotice("重复通知", "内容"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.duplicateBroadcast().getMessage());
        verifyNoInteractions(importantNoticeRepository);
    }

    @Test
    void shouldInitializeLatestNoticeAndReadOnlyLatestWhileClosingOlder() {
        SysImportantNotice template = SysImportantNotice.builder()
                .title("欢迎").content("欢迎使用").status((byte) 0).build();
        when(importantNoticeRepository.findAllActiveOrderByCreateTimeDesc(PageRequest.of(0, 1)))
                .thenReturn(List.of(template));
        when(notificationRepository.countUnreadByUser_IdAndType(
                USER_ID, NotificationType.IMPORTANT_NOTICE.name())).thenReturn(0L);

        notificationService.initializeImportantNoticeForNewUser(USER_ID);

        ArgumentCaptor<SysNotification> initialized = ArgumentCaptor.forClass(SysNotification.class);
        verify(notificationRepository).save(initialized.capture());
        assertThat(initialized.getValue().getTitle()).isEqualTo("欢迎");

        SysNotification latest = notification(11L, NotificationType.IMPORTANT_NOTICE);
        SysNotification older = notification(10L, NotificationType.IMPORTANT_NOTICE);
        when(notificationRepository.findUnreadByUser_IdAndType(
                eq(USER_ID), eq(NotificationType.IMPORTANT_NOTICE.name()), any(Pageable.class)))
                .thenReturn(List.of(latest, older), List.of());
        when(notificationRepository.markUnreadByUser_IdAndTypeExceptId(
                eq(USER_ID), eq(NotificationType.IMPORTANT_NOTICE.name()), eq(11L), any(Instant.class)))
                .thenReturn(1);

        NotificationVO latestVO = notificationService.getLatestImportantNotice();
        NotificationVO empty = notificationService.getLatestImportantNotice();

        assertThat(latestVO.getId()).isEqualTo(11L);
        assertThat(empty).isNull();
        verify(notificationRepository).markUnreadByUser_IdAndTypeExceptId(
                eq(USER_ID), eq(NotificationType.IMPORTANT_NOTICE.name()), eq(11L), any(Instant.class));
    }

    @Test
    void shouldCreateBindEmailReminderOnceAndClearIt() {
        SysUser withoutEmail = SysUser.builder().id(USER_ID).email(" ").build();
        SysUser withEmail = SysUser.builder().id(USER_ID).email("user@example.com").build();
        when(notificationRepository.existsByUser_IdAndTypeAndCreateTimeGreaterThanEqual(
                eq(USER_ID), eq(NotificationType.BIND_EMAIL_REMINDER.name()), any(Instant.class)))
                .thenReturn(false, true, false);
        when(userRepository.findById(USER_ID)).thenReturn(
                Optional.of(withoutEmail), Optional.of(withEmail));
        when(notificationRepository.markAsReadByUser_IdAndType(
                eq(USER_ID), eq(NotificationType.BIND_EMAIL_REMINDER.name()), any(Instant.class)))
                .thenReturn(1);

        notificationService.createBindEmailReminderIfAbsent(USER_ID);
        notificationService.createBindEmailReminderIfAbsent(USER_ID);
        notificationService.createBindEmailReminderIfAbsent(USER_ID);
        notificationService.clearBindEmailReminder(USER_ID);

        ArgumentCaptor<SysNotification> captor = ArgumentCaptor.forClass(SysNotification.class);
        verify(notificationRepository).save(captor.capture());
        assertThat(captor.getValue().getType()).isEqualTo("BIND_EMAIL_REMINDER");
        assertThat(captor.getValue().getActionType()).isEqualTo("BIND_EMAIL");
        verify(notificationRepository).markAsReadByUser_IdAndType(
                eq(USER_ID), eq(NotificationType.BIND_EMAIL_REMINDER.name()), any(Instant.class));
    }

    @Test
    void shouldCreateSystemNotificationWithExpectedDefaults() {
        notificationService.createSystemNotification(USER_ID, "安全提醒", "密码已修改", "SECURITY");

        ArgumentCaptor<SysNotification> captor = ArgumentCaptor.forClass(SysNotification.class);
        verify(notificationRepository).save(captor.capture());
        SysNotification saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getTitle()).isEqualTo("安全提醒");
        assertThat(saved.getType()).isEqualTo("SYSTEM");
        assertThat(saved.getPriority()).isZero();
        assertThat(saved.getStatus()).isZero();
        assertThat(saved.getActionType()).isEqualTo("SECURITY");
        assertThat(saved.getIsDeleted()).isZero();
    }

    @Test
    void shouldListImportantNoticesWithStatusAndTime() {
        SysImportantNotice notice = SysImportantNotice.builder()
                .id(1L)
                .title("系统维护")
                .content("今晚升级")
                .priority((byte) 2)
                .status((byte) 1)
                .broadcastCount(3)
                .broadcastTime(BASE_TIME)
                .createTime(BASE_TIME)
                .build();
        when(importantNoticeRepository.findAllActiveOrderByCreateTimeDesc(any(Pageable.class)))
                .thenReturn(List.of(notice));

        List<ImportantNoticeVO> result = notificationService.listImportantNotices(0, 5);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getStatus()).isEqualTo("CLOSED");
        assertThat(result.getFirst().getBroadcastCount()).isEqualTo(3);
        assertThat(result.getFirst().getCreateTime()).isEqualTo("2026-12-09 08:00:00");
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(importantNoticeRepository).findAllActiveOrderByCreateTimeDesc(captor.capture());
        assertThat(captor.getValue().getPageNumber()).isZero();
        assertThat(captor.getValue().getPageSize()).isEqualTo(5);
    }

    @Test
    void shouldCountActiveImportantNotices() {
        when(importantNoticeRepository.countActive()).thenReturn(12L);

        long total = notificationService.countActiveImportantNotices();

        assertThat(total).isEqualTo(12L);
        verify(importantNoticeRepository).countActive();
    }


    @Test
    void shouldBroadcastNoticeByIdAndIncrementBroadcastCount() {
        SysImportantNotice notice = SysImportantNotice.builder()
                .id(1L).title("系统维护").content("今晚升级")
                .status((byte) 0).broadcastCount(1).build();
        when(importantNoticeRepository.findByIdAndIsDeleted(1L, (byte) 0))
                .thenReturn(Optional.of(notice));
        when(importantNoticeRepository.existsBroadcastByIdAndTime(eq(1L), any(Instant.class)))
                .thenReturn(false);
        when(roleRepository.findByRoleCode("SUPER_ADMIN"))
                .thenReturn(Optional.of(SysRole.builder().id(1L).build()));
        when(userRepository.findAll()).thenReturn(List.of(
                user(7L, 2L, false), user(8L, 1L, false), user(9L, 2L, true)));

        notificationService.broadcastImportantNoticeById(1L);

        ArgumentCaptor<SysNotification> notificationCaptor = ArgumentCaptor.forClass(SysNotification.class);
        verify(notificationRepository).save(notificationCaptor.capture());
        assertThat(notificationCaptor.getValue().getUserId()).isEqualTo(7L);
        assertThat(notificationCaptor.getValue().getTitle()).isEqualTo("系统维护");
        assertThat(notice.getBroadcastCount()).isEqualTo(2);
        assertThat(notice.getBroadcastTime()).isNotNull();
        verify(importantNoticeRepository).save(notice);
    }

    @Test
    void shouldRejectClosedOrRecentlyBroadcastTemplate() {
        SysImportantNotice closed = SysImportantNotice.builder().id(1L).status((byte) 1).build();
        when(importantNoticeRepository.findByIdAndIsDeleted(1L, (byte) 0))
                .thenReturn(Optional.of(closed));
        assertThatThrownBy(() -> notificationService.broadcastImportantNoticeById(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.importantNoticeAlreadyClosed().getMessage());

        SysImportantNotice recent = SysImportantNotice.builder().id(2L).status((byte) 0).build();
        when(importantNoticeRepository.findByIdAndIsDeleted(2L, (byte) 0))
                .thenReturn(Optional.of(recent));
        when(importantNoticeRepository.existsBroadcastByIdAndTime(eq(2L), any(Instant.class)))
                .thenReturn(true);
        assertThatThrownBy(() -> notificationService.broadcastImportantNoticeById(2L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.importantNoticeBroadcastTooFrequent().getMessage());

        verify(notificationRepository, never()).save(any(SysNotification.class));
        verify(userRepository, never()).findAll();
    }

    @Test
    void shouldCloseImportantNotice() {
        SysImportantNotice notice = SysImportantNotice.builder()
                .id(1L).title("系统维护").status((byte) 0).build();
        when(importantNoticeRepository.findByIdAndIsDeleted(1L, (byte) 0))
                .thenReturn(Optional.of(notice));

        notificationService.closeImportantNotice(1L);

        assertThat(notice.getStatus()).isEqualTo((byte) 1);
        verify(importantNoticeRepository).save(notice);
    }

    private BizFridgeItem item(Long id, String name, LocalDate productionDate, Integer shelfLifeDays) {
        return BizFridgeItem.builder()
                .id(id)
                .itemName(name)
                .productionDate(productionDate)
                .shelfLifeDays(shelfLifeDays)
                .build();
    }

    private SysNotification notification(Long id, NotificationType type) {
        SysNotification notification = SysNotification.builder()
                .id(id)
                .title("测试通知")
                .content("测试内容")
                .type(type.name())
                .priority((byte) type.getDefaultPriority())
                .status((byte) 0)
                .actionType("NONE")
                .createTime(BASE_TIME)
                .isDeleted((byte) 0)
                .build();
        notification.setUserId(USER_ID);
        return notification;
    }

    private SysUser user(Long id, Long roleId, boolean deleted) {
        SysUser user = SysUser.builder().id(id).isDeleted(deleted).build();
        user.setRoleId(roleId);
        return user;
    }
}
