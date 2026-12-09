package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizUserAchievementSetting;
import com.yx.fridgebutler.entity.BizUserActionCounter;
import com.yx.fridgebutler.entity.BizUserBadge;
import com.yx.fridgebutler.entity.BizUserExp;
import com.yx.fridgebutler.entity.BizUserExpLog;
import com.yx.fridgebutler.entity.BizUserStreak;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_growth_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class UserGrowthRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private UserAchievementSettingRepository settingRepository;

    @Autowired
    private UserActionCounterRepository counterRepository;

    @Autowired
    private UserBadgeRepository badgeRepository;

    @Autowired
    private UserExpLogRepository expLogRepository;

    @Autowired
    private UserExpRepository expRepository;

    @Autowired
    private UserStreakRepository streakRepository;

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
        user = saveUser(role, "growth-user");
        otherUser = saveUser(role, "other-growth-user");
    }

    @Test
    void shouldQuerySingleGrowthRecordsByUser() {
        settingRepository.save(BizUserAchievementSetting.builder()
                .user(user)
                .panelHidden((byte) 0)
                .autoStreakProtect((byte) 1)
                .streakProtectNotify((byte) 1)
                .updatedAt(BASE_TIME)
                .build());
        expRepository.save(BizUserExp.builder()
                .user(user)
                .currentExp(120)
                .totalExp(500)
                .currentLevel(3)
                .dailyExpToday(20)
                .dailyExpDate(LocalDate.of(2026, 12, 9))
                .createdAt(BASE_TIME)
                .updatedAt(BASE_TIME)
                .build());
        streakRepository.save(BizUserStreak.builder()
                .user(user)
                .currentStreak(7)
                .maxStreak(15)
                .protectCountRemaining(2)
                .protectCountTotal(2)
                .protectCountUsed(0)
                .autoProtectEnabled((byte) 1)
                .protectNotifyEnabled((byte) 1)
                .lastCheckResult((byte) 0)
                .createdAt(BASE_TIME)
                .updatedAt(BASE_TIME)
                .build());

        assertThat(settingRepository.findByUser_Id(user.getId())).isPresent();
        assertThat(settingRepository.findByUser_Id(otherUser.getId())).isEmpty();
        assertThat(expRepository.findByUser_Id(user.getId()))
                .isPresent()
                .get()
                .satisfies(exp -> {
                    assertThat(exp.getCurrentExp()).isEqualTo(120);
                    assertThat(exp.getCurrentLevel()).isEqualTo(3);
                    assertThat(exp.getUserId()).isEqualTo(user.getId());
                });
        assertThat(expRepository.findByUser_Id(otherUser.getId())).isEmpty();
        assertThat(streakRepository.findByUser_Id(user.getId()))
                .isPresent()
                .get()
                .satisfies(streak -> {
                    assertThat(streak.getCurrentStreak()).isEqualTo(7);
                    assertThat(streak.getMaxStreak()).isEqualTo(15);
                });
        assertThat(streakRepository.findByUser_Id(otherUser.getId())).isEmpty();
    }

    @Test
    void shouldQueryBadgesByUserAndCode() {
        BizUserBadge firstBadge = saveBadge(user, "FIRST_ITEM");
        saveBadge(user, "ORGANIZE_DAY");
        saveBadge(otherUser, "FIRST_ITEM");

        assertThat(badgeRepository.findByUser_IdAndBadgeCode(user.getId(), "FIRST_ITEM"))
                .isPresent()
                .get()
                .extracting(BizUserBadge::getId)
                .isEqualTo(firstBadge.getId());
        assertThat(badgeRepository.findByUser_IdAndBadgeCode(user.getId(), "UNKNOWN")).isEmpty();
        assertThat(badgeRepository.findByUser_Id(user.getId()))
                .extracting(BizUserBadge::getBadgeCode)
                .containsExactlyInAnyOrder("FIRST_ITEM", "ORGANIZE_DAY");
        assertThat(badgeRepository.existsByUser_IdAndBadgeCode(user.getId(), "ORGANIZE_DAY")).isTrue();
        assertThat(badgeRepository.existsByUser_IdAndBadgeCode(otherUser.getId(), "ORGANIZE_DAY")).isFalse();
    }

    @Test
    void shouldQueryDatedAndGlobalActionCounters() {
        LocalDate firstDate = LocalDate.of(2026, 12, 8);
        LocalDate secondDate = LocalDate.of(2026, 12, 9);
        saveCounter(user, "ORGANIZE_DAY", firstDate);
        BizUserActionCounter secondDay = saveCounter(user, "ORGANIZE_DAY", secondDate);
        BizUserActionCounter global = saveCounter(user, "NIGHT_OWL", null);
        saveCounter(otherUser, "ORGANIZE_DAY", secondDate);

        assertThat(counterRepository.findByUser_IdAndCounterTypeAndCountDate(
                user.getId(), "ORGANIZE_DAY", secondDate))
                .isPresent()
                .get()
                .extracting(BizUserActionCounter::getId)
                .isEqualTo(secondDay.getId());
        assertThat(counterRepository.findByUser_IdAndCounterTypeAndCountDate(
                user.getId(), "ORGANIZE_DAY", firstDate.plusDays(1).plusDays(1))).isEmpty();
        assertThat(counterRepository.countByUser_IdAndCounterType(user.getId(), "ORGANIZE_DAY"))
                .isEqualTo(2);
        assertThat(counterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                user.getId(), "NIGHT_OWL"))
                .isPresent()
                .get()
                .extracting(BizUserActionCounter::getId)
                .isEqualTo(global.getId());
        assertThat(counterRepository.findByUser_IdAndCounterTypeAndCountDateIsNull(
                otherUser.getId(), "NIGHT_OWL")).isEmpty();
    }

    @Test
    void shouldPageAndCountExpLogsByUserAndTime() {
        saveExpLog(user, "ADD_ITEM", BASE_TIME);
        saveExpLog(user, "ADD_ITEM", BASE_TIME.plusSeconds(3600));
        saveExpLog(user, "TAKE_OUT_ITEM", BASE_TIME.plusSeconds(7200));
        saveExpLog(otherUser, "ADD_ITEM", BASE_TIME);

        Page<BizUserExpLog> page = expLogRepository.findByUser_IdOrderByCreatedAtDesc(
                user.getId(), PageRequest.of(0, 2));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getContent()).extracting(BizUserExpLog::getActionType)
                .containsExactly("TAKE_OUT_ITEM", "ADD_ITEM");
        assertThat(page.getContent()).allMatch(log -> log.getUserId().equals(user.getId()));
        assertThat(expLogRepository.countByUser_IdAndActionTypeAndCreatedAtBetween(
                user.getId(), "ADD_ITEM", BASE_TIME, BASE_TIME.plusSeconds(3600))).isEqualTo(2);
        assertThat(expLogRepository.countByUser_IdAndActionType(user.getId(), "ADD_ITEM"))
                .isEqualTo(2);
        assertThat(expLogRepository.countByUser_IdAndActionType(user.getId(), "UNKNOWN"))
                .isZero();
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

    private BizUserBadge saveBadge(SysUser badgeUser, String code) {
        return badgeRepository.save(BizUserBadge.builder()
                .user(badgeUser)
                .badgeCode(code)
                .unlockedAt(BASE_TIME)
                .build());
    }

    private BizUserActionCounter saveCounter(SysUser counterUser, String type, LocalDate date) {
        return counterRepository.save(BizUserActionCounter.builder()
                .user(counterUser)
                .counterType(type)
                .countValue(1)
                .countDate(date)
                .updatedAt(BASE_TIME)
                .build());
    }

    private void saveExpLog(SysUser logUser, String actionType, Instant createdAt) {
        expLogRepository.save(BizUserExpLog.builder()
                .user(logUser)
                .actionType(actionType)
                .actionDesc("测试经验日志")
                .expGained(10)
                .expBalance(100)
                .createdAt(createdAt)
                .build());
    }
}
