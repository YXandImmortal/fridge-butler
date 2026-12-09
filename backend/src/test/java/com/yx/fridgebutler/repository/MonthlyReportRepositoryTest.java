package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizMonthlyReport;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_monthly_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class MonthlyReportRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private MonthlyReportRepository reportRepository;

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
        user = saveUser(role, "monthly-user");
        otherUser = saveUser(role, "other-monthly-user");
    }

    @Test
    void shouldQueryMonthlyReportsByUserAndYearMonth() {
        BizMonthlyReport november = saveReport(user, "2026-11", 85);
        saveReport(user, "2026-10", 80);
        BizMonthlyReport otherUsersNovember = saveReport(otherUser, "2026-11", 95);

        assertThat(reportRepository.findByUser_IdAndYearMonth(user.getId(), "2026-11"))
                .isPresent()
                .get()
                .satisfies(report -> {
                    assertThat(report.getId()).isEqualTo(november.getId());
                    assertThat(report.getAvgScore()).isEqualTo(85);
                    assertThat(report.getUserId()).isEqualTo(user.getId());
                });
        assertThat(reportRepository.findByUser_IdAndYearMonth(otherUser.getId(), "2026-11"))
                .isPresent()
                .get()
                .extracting(BizMonthlyReport::getId)
                .isEqualTo(otherUsersNovember.getId());
        assertThat(reportRepository.findByUser_IdAndYearMonth(user.getId(), "2026-09")).isEmpty();
        assertThat(reportRepository.existsByUser_IdAndYearMonth(user.getId(), "2026-10")).isTrue();
        assertThat(reportRepository.existsByUser_IdAndYearMonth(user.getId(), "2026-09")).isFalse();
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

    private BizMonthlyReport saveReport(SysUser reportUser, String yearMonth, int averageScore) {
        return reportRepository.save(BizMonthlyReport.builder()
                .user(reportUser)
                .yearMonth(yearMonth)
                .avgScore(averageScore)
                .maxScore(averageScore)
                .minScore(averageScore)
                .expiredCount(0)
                .expiringCount(0)
                .itemsAdded(0)
                .itemsTakenOut(0)
                .newBadges(0)
                .levelStart(1)
                .levelEnd(1)
                .streakMax(0)
                .generatedAt(BASE_TIME)
                .build());
    }
}
