package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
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

    @Test
    void shouldFindUsersByUsernameMobileAndEmail() {
        SysUser saved = saveUser("lookup-user", BASE_TIME, null, false,
                "13800000000", "lookup@example.com");

        assertThat(userRepository.findByUsername("lookup-user"))
                .isPresent()
                .get()
                .extracting(SysUser::getId)
                .isEqualTo(saved.getId());
        assertThat(userRepository.findByUsernameOrMobile("missing", "13800000000"))
                .isPresent()
                .get()
                .extracting(SysUser::getId)
                .isEqualTo(saved.getId());
        assertThat(userRepository.findByEmail("lookup@example.com")).isPresent();
        assertThat(userRepository.findByEmail("missing@example.com")).isEmpty();
        assertThat(userRepository.existsByUsername("lookup-user")).isTrue();
        assertThat(userRepository.existsByUsername("missing")).isFalse();
        assertThat(userRepository.existsByMobile("13800000000")).isTrue();
        assertThat(userRepository.existsByMobile("13900000000")).isFalse();
        assertThat(userRepository.existsByEmail("lookup@example.com")).isTrue();
        assertThat(userRepository.existsByEmail("missing@example.com")).isFalse();
    }

    @Test
    void shouldFilterUsersByKeywordAndDeletionStatus() {
        SysUser alice = saveUser("alice", BASE_TIME, null, false);
        SysUser bob = saveUser("bob", BASE_TIME, null, false, "13900000000", null);
        SysUser deleted = saveUser("alice-deleted", BASE_TIME, null, true);

        assertThat(userRepository.findByKeywordAndStatus(
                "alice", false, PageRequest.of(0, 10)).getContent())
                .extracting(SysUser::getId)
                .containsExactly(alice.getId());
        assertThat(userRepository.findByKeywordAndStatus(
                null, false, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);
        assertThat(userRepository.findByKeywordAndStatus(
                "139", null, PageRequest.of(0, 10)).getContent())
                .extracting(SysUser::getId)
                .containsExactly(bob.getId());
        assertThat(userRepository.findByKeywordAndStatus(
                null, true, PageRequest.of(0, 10)).getContent())
                .extracting(SysUser::getId)
                .containsExactly(deleted.getId());
        assertThat(userRepository.findByKeywordAndStatus(
                "missing", null, PageRequest.of(0, 10)).getContent()).isEmpty();
    }

    private void assertDailyCounts(List<Object[]> rows, String[] dates, long[] counts) {
        assertThat(rows).hasSize(dates.length);
        for (int i = 0; i < dates.length; i++) {
            assertThat(rows.get(i)[0].toString()).isEqualTo(dates[i]);
            assertThat(((Number) rows.get(i)[1]).longValue()).isEqualTo(counts[i]);
        }
    }

    private SysUser saveUser(String username, Instant createTime, Instant lastLoginTime, boolean isDeleted) {
        return saveUser(username, createTime, lastLoginTime, isDeleted, null, null);
    }

    private SysUser saveUser(String username, Instant createTime, Instant lastLoginTime,
                             boolean isDeleted, String mobile, String email) {
        return userRepository.save(SysUser.builder()
                .username(username)
                .password("{noop}test-password")
                .role(role)
                .avatar("bot")
                .guideCompleted(false)
                .isActivated(true)
                .createTime(createTime)
                .lastLoginTime(lastLoginTime)
                .isDeleted(isDeleted)
                .mobile(mobile)
                .email(email)
                .build());
    }
}
