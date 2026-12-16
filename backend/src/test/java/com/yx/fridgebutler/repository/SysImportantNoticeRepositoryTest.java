package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.SysImportantNotice;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_notice_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class SysImportantNoticeRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private SysImportantNoticeRepository noticeRepository;

    @Test
    void shouldQueryActiveNoticesInOrderAndByDeletionStatus() {
        SysImportantNotice older = saveNotice("较早通知", BASE_TIME, null, (byte) 0);
        SysImportantNotice newer = saveNotice("最新通知", BASE_TIME.plusSeconds(60), null, (byte) 0);
        SysImportantNotice deleted = saveNotice("已删除通知", BASE_TIME.plusSeconds(120), null, (byte) 1);

        assertThat(noticeRepository.findAllActiveOrderByCreateTimeDesc(PageRequest.of(0, 10)))
                .extracting(SysImportantNotice::getId)
                .containsExactly(newer.getId(), older.getId());
        assertThat(noticeRepository.findAllActiveOrderByCreateTimeDesc(PageRequest.of(0, 1)))
                .extracting(SysImportantNotice::getId)
                .containsExactly(newer.getId());
        assertThat(noticeRepository.findByIdAndIsDeleted(newer.getId(), (byte) 0)).isPresent();
        assertThat(noticeRepository.findByIdAndIsDeleted(deleted.getId(), (byte) 1)).isPresent();
        assertThat(noticeRepository.findByIdAndIsDeleted(deleted.getId(), (byte) 0)).isEmpty();
        assertThat(noticeRepository.countActive()).isEqualTo(2L);
    }

    @Test
    void shouldCheckTitleAndBroadcastIdempotency() {
        SysImportantNotice target = saveNotice(
                "系统维护", BASE_TIME.plusSeconds(3600), BASE_TIME.plusSeconds(3600), (byte) 0);
        saveNotice("系统维护", BASE_TIME.minusSeconds(3600), null, (byte) 0);
        SysImportantNotice deleted = saveNotice(
                "系统维护", BASE_TIME.plusSeconds(7200), BASE_TIME.plusSeconds(7200), (byte) 1);

        assertThat(noticeRepository.existsByTitleAndCreateTimeGreaterThanEqual(
                "系统维护", BASE_TIME)).isTrue();
        assertThat(noticeRepository.existsByTitleAndCreateTimeGreaterThanEqual(
                "系统维护", BASE_TIME.plusSeconds(7200))).isFalse();
        assertThat(noticeRepository.existsBroadcastByIdAndTime(target.getId(), BASE_TIME)).isTrue();
        assertThat(noticeRepository.existsBroadcastByIdAndTime(
                target.getId(), BASE_TIME.plusSeconds(7200))).isFalse();
        assertThat(noticeRepository.existsBroadcastByIdAndTime(deleted.getId(), BASE_TIME)).isFalse();
    }

    private SysImportantNotice saveNotice(String title, Instant createTime,
                                          Instant broadcastTime, byte isDeleted) {
        return noticeRepository.save(SysImportantNotice.builder()
                .title(title)
                .content("测试内容")
                .priority((byte) 0)
                .createTime(createTime)
                .isDeleted(isDeleted)
                .status(broadcastTime == null ? (byte) 0 : (byte) 1)
                .broadcastTime(broadcastTime)
                .broadcastCount(broadcastTime == null ? 0 : 1)
                .build());
    }
}
