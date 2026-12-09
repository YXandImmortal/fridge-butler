package com.yx.fridgebutler.repository;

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
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_user_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class SysUserRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-01T02:00:00Z");

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    @Autowired
    private EntityManager entityManager;

    private SysRole role;

    @BeforeEach
    void setUp() {
        role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
    }

    @Test
    void shouldCountNewAndActiveUsersByDay() {
        saveUser("first-user", BASE_TIME, BASE_TIME.plusSeconds(86400), false);
        saveUser("second-user", BASE_TIME.plusSeconds(3600), BASE_TIME.plusSeconds(3600), false);
        saveUser("third-user", BASE_TIME.plusSeconds(86400), null, false);
        saveUser("deleted-user", BASE_TIME.plusSeconds(86400), BASE_TIME.plusSeconds(86400), true);
        saveUser("old-user", BASE_TIME.minusSeconds(86400), BASE_TIME.minusSeconds(86400), false);
        entityManager.flush();

        List<Object[]> newUsers = userRepository.countNewUsersTrend(BASE_TIME);
        assertDailyCounts(newUsers, new String[]{"2026-12-01", "2026-12-02"}, new long[]{2, 1});
        List<Object[]> activeUsers = userRepository.countActiveUsersTrend(BASE_TIME);
        assertDailyCounts(activeUsers, new String[]{"2026-12-01", "2026-12-02"}, new long[]{1, 1});

        assertThat(userRepository.countByIsDeletedFalse()).isEqualTo(4);
        assertThat(userRepository.countByIsDeletedFalseAndCreateTimeGreaterThanEqual(BASE_TIME))
                .isEqualTo(3);
        assertThat(userRepository.countByIsDeletedFalseAndLastLoginTimeGreaterThanEqual(BASE_TIME))
                .isEqualTo(2);
    }

    private void assertDailyCounts(List<Object[]> rows, String[] dates, long[] counts) {
        assertThat(rows).hasSize(dates.length);
        for (int i = 0; i < dates.length; i++) {
            assertThat(rows.get(i)[0].toString()).isEqualTo(dates[i]);
            assertThat(((Number) rows.get(i)[1]).longValue()).isEqualTo(counts[i]);
        }
    }

    private void saveUser(String username, Instant createTime, Instant lastLoginTime, boolean isDeleted) {
        userRepository.save(SysUser.builder()
                .username(username)
                .password("{noop}test-password")
                .role(role)
                .avatar("bot")
                .guideCompleted(false)
                .isActivated(true)
                .createTime(createTime)
                .lastLoginTime(lastLoginTime)
                .isDeleted(isDeleted)
                .build());
    }
}
