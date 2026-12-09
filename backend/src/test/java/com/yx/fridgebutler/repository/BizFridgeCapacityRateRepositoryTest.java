package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeCapacityRate;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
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
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_capacity_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class BizFridgeCapacityRateRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private BizFridgeCapacityRateRepository capacityRateRepository;

    @Autowired
    private BizFridgeRepository fridgeRepository;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    private SysUser owner;

    @BeforeEach
    void setUp() {
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
        owner = userRepository.save(SysUser.builder()
                .username("capacity-owner")
                .password("{noop}test-password")
                .role(role)
                .avatar("bot")
                .guideCompleted(false)
                .isActivated(true)
                .createTime(BASE_TIME)
                .isDeleted(false)
                .build());
    }

    @Test
    void shouldQueryCapacityRatesByFridgeAndExcludeDeleted() {
        BizFridge firstFridge = saveFridge("厨房冰箱");
        BizFridge deletedRateFridge = saveFridge("已删除利用率冰箱");
        BizFridge secondFridge = saveFridge("客厅冰箱");
        BizFridgeCapacityRate firstRate = saveRate(firstFridge, 65, (byte) 0);
        saveRate(deletedRateFridge, 80, (byte) 1);
        BizFridgeCapacityRate secondRate = saveRate(secondFridge, 40, (byte) 0);

        assertThat(capacityRateRepository.findByFridge_Id(firstFridge.getId()))
                .isPresent()
                .get()
                .satisfies(rate -> {
                    assertThat(rate.getId()).isEqualTo(firstRate.getId());
                    assertThat(rate.getRate()).isEqualTo(65);
                    assertThat(rate.getFridgeId()).isEqualTo(firstFridge.getId());
                });
        assertThat(capacityRateRepository.findByFridge_Id(deletedRateFridge.getId())).isEmpty();
        assertThat(capacityRateRepository.findByFridge_Id(-1L)).isEmpty();
        assertThat(capacityRateRepository.findByFridge_IdIn(
                List.of(firstFridge.getId(), deletedRateFridge.getId(), secondFridge.getId())))
                .extracting(BizFridgeCapacityRate::getId)
                .containsExactlyInAnyOrder(firstRate.getId(), secondRate.getId());
    }

    private BizFridge saveFridge(String name) {
        return fridgeRepository.save(BizFridge.builder()
                .fridgeName(name)
                .owner(owner)
                .isDefault(false)
                .totalCapacity(300)
                .createTime(BASE_TIME)
                .status(true)
                .isDeleted(false)
                .build());
    }

    private BizFridgeCapacityRate saveRate(BizFridge fridge, int rate, byte isDeleted) {
        return capacityRateRepository.save(BizFridgeCapacityRate.builder()
                .fridge(fridge)
                .rate(rate)
                .itemCount(10)
                .totalCapacity(300)
                .lastCalculateTime(BASE_TIME)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .isDeleted(isDeleted)
                .build());
    }
}
