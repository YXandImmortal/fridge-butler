package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizDailyFreshnessSnapshot;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_snapshot_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class DailyFreshnessSnapshotRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private DailyFreshnessSnapshotRepository snapshotRepository;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    private SysUser user;
    private SysUser otherUser;

    @BeforeEach
    void setUp() {
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
        user = saveUser(role, "snapshot-user");
        otherUser = saveUser(role, "other-snapshot-user");
    }

    @Test
    void shouldQuerySnapshotsByUserDateScoreAndGrade() {
        LocalDate firstDate = LocalDate.of(2026, 12, 1);
        LocalDate secondDate = LocalDate.of(2026, 12, 2);
        LocalDate thirdDate = LocalDate.of(2026, 12, 4);
        saveSnapshot(user, firstDate, 80, "A");
        BizDailyFreshnessSnapshot highest = saveSnapshot(user, secondDate, 95, "A");
        saveSnapshot(user, thirdDate, 60, "B");
        saveSnapshot(otherUser, secondDate, 100, "A");

        assertThat(snapshotRepository.findByUser_IdAndSnapshotDate(user.getId(), secondDate))
                .isPresent()
                .get()
                .extracting(BizDailyFreshnessSnapshot::getId)
                .isEqualTo(highest.getId());
        assertThat(snapshotRepository.findByUser_IdAndSnapshotDate(-1L, secondDate)).isEmpty();

        List<BizDailyFreshnessSnapshot> range = snapshotRepository
                .findByUser_IdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                        user.getId(), firstDate, secondDate);
        assertThat(range).extracting(BizDailyFreshnessSnapshot::getSnapshotDate)
                .containsExactly(firstDate, secondDate);
        assertThat(range).allMatch(snapshot -> snapshot.getUserId().equals(user.getId()));

        assertThat(snapshotRepository.existsByUser_IdAndSnapshotDate(user.getId(), thirdDate)).isTrue();
        assertThat(snapshotRepository.existsByUser_IdAndSnapshotDate(
                user.getId(), LocalDate.of(2026, 12, 3))).isFalse();
        assertThat(snapshotRepository.findTopByUser_IdOrderByFreshnessScoreDesc(user.getId()))
                .isPresent()
                .get()
                .extracting(BizDailyFreshnessSnapshot::getFreshnessScore)
                .isEqualTo(95);
        assertThat(snapshotRepository.countByUser_IdAndScoreGrade(user.getId(), "A")).isEqualTo(2);
        assertThat(snapshotRepository.countByUser_IdAndScoreGrade(user.getId(), "B")).isEqualTo(1);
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

    private BizDailyFreshnessSnapshot saveSnapshot(SysUser snapshotUser, LocalDate date,
                                                   int score, String grade) {
        return snapshotRepository.save(BizDailyFreshnessSnapshot.builder()
                .user(snapshotUser)
                .snapshotDate(date)
                .freshnessScore(score)
                .scoreGrade(grade)
                .hasExpired((byte) 0)
                .itemCount(10)
                .expiredCount(0)
                .expiring3dCount(1)
                .fridgeCount(1)
                .capacityRateAvg(BigDecimal.valueOf(50))
                .createdAt(BASE_TIME)
                .freshnessScoreFreshness(BigDecimal.valueOf(score))
                .freshnessScoreTurnover(BigDecimal.valueOf(score))
                .freshnessScoreExpired(BigDecimal.valueOf(score))
                .freshnessScoreCapacity(BigDecimal.valueOf(score))
                .build());
    }
}
