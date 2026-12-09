package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeType;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_fridge_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class BizFridgeRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private BizFridgeRepository fridgeRepository;

    @Autowired
    private BizFridgeTypeRepository fridgeTypeRepository;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    @Autowired
    private EntityManager entityManager;

    private SysUser owner;
    private SysUser otherOwner;
    private BizFridgeType homeType;

    @BeforeEach
    void setUp() {
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
        owner = saveUser(role, "fridge-owner");
        otherOwner = saveUser(role, "other-fridge-owner");
        homeType = fridgeTypeRepository.save(BizFridgeType.builder()
                .typeName("家用冰箱")
                .createTime(BASE_TIME)
                .isDeleted(false)
                .build());
    }

    @Test
    void shouldQueryFridgesByOwnerAndExcludeDeleted() {
        BizFridge older = saveFridge(owner, "客厅冰箱", homeType, false, false, BASE_TIME);
        BizFridge newer = saveFridge(owner, "厨房冰箱", homeType, true, false,
                BASE_TIME.plusSeconds(60));
        BizFridge deleted = saveFridge(owner, "已删除冰箱", homeType, false, true,
                BASE_TIME.plusSeconds(120));
        saveFridge(otherOwner, "厨房冰箱", homeType, true, false, BASE_TIME);

        List<BizFridge> fridges = fridgeRepository.findByOwner_IdAndIsDeletedFalse(
                owner.getId(), Sort.by(Sort.Direction.DESC, "createTime"));

        assertThat(fridges).extracting(BizFridge::getFridgeName)
                .containsExactly("厨房冰箱", "客厅冰箱");
        assertThat(fridges).allMatch(fridge -> fridge.getOwnerId().equals(owner.getId()));
        assertThat(fridgeRepository.countByOwner_IdAndIsDeletedFalse(owner.getId())).isEqualTo(2);
        assertThat(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(
                older.getId(), owner.getId())).isPresent();
        assertThat(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(
                older.getId(), otherOwner.getId())).isEmpty();
        assertThat(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(
                deleted.getId(), owner.getId())).isEmpty();
        assertThat(fridgeRepository.existsByFridgeNameAndOwner_IdAndIsDeletedFalse(
                "厨房冰箱", owner.getId())).isTrue();
        assertThat(fridgeRepository.existsByFridgeNameAndOwner_IdAndIsDeletedFalse(
                "已删除冰箱", owner.getId())).isFalse();
        assertThat(fridgeRepository.searchByKeyword(
                owner.getId(), "%厨房%", homeType.getId()))
                .extracting(BizFridge::getId)
                .containsExactly(newer.getId());
        assertThat(fridgeRepository.findByOwner_IdAndIsDefaultTrueAndIsDeletedFalse(owner.getId()))
                .isPresent()
                .get()
                .extracting(BizFridge::getId)
                .isEqualTo(newer.getId());
        List<Object[]> typeCounts = fridgeRepository.countFridgeGroupByType();
        assertThat(typeCounts).hasSize(1);
        assertThat(typeCounts.getFirst()[0]).isEqualTo("家用冰箱");
        assertThat(((Number) typeCounts.getFirst()[1]).longValue()).isEqualTo(3);
        assertThat(fridgeRepository.countByIsDeletedFalse()).isEqualTo(3);
    }

    @Test
    void shouldUnsetDefaultOnlyForTargetOwnersActiveFridges() {
        BizFridge firstDefault = saveFridge(
                owner, "默认冰箱一", homeType, true, false, BASE_TIME);
        BizFridge secondDefault = saveFridge(
                owner, "默认冰箱二", homeType, true, false, BASE_TIME.plusSeconds(60));
        BizFridge deletedDefault = saveFridge(
                owner, "已删除默认冰箱", homeType, true, true, BASE_TIME);
        BizFridge otherOwnersDefault = saveFridge(
                otherOwner, "其他用户默认冰箱", homeType, true, false, BASE_TIME);

        fridgeRepository.unsetDefaultByOwner_Id(owner.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(fridgeRepository.findById(firstDefault.getId()).orElseThrow().getIsDefault()).isFalse();
        assertThat(fridgeRepository.findById(secondDefault.getId()).orElseThrow().getIsDefault()).isFalse();
        assertThat(fridgeRepository.findById(deletedDefault.getId()).orElseThrow().getIsDefault()).isTrue();
        assertThat(fridgeRepository.findById(otherOwnersDefault.getId()).orElseThrow().getIsDefault()).isTrue();
        assertThat(fridgeRepository.findByOwner_IdAndIsDefaultTrueAndIsDeletedFalse(owner.getId()))
                .isEmpty();
        assertThat(fridgeRepository.findByOwner_IdAndIsDefaultTrueAndIsDeletedFalse(otherOwner.getId()))
                .isPresent();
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

    private BizFridge saveFridge(SysUser fridgeOwner, String name, BizFridgeType type,
                                 boolean isDefault, boolean isDeleted, Instant createTime) {
        return fridgeRepository.save(BizFridge.builder()
                .fridgeName(name)
                .owner(fridgeOwner)
                .fridgeType(type)
                .isDefault(isDefault)
                .fridgeAddress("测试地址")
                .totalCapacity(300)
                .createTime(createTime)
                .status(true)
                .updateTime(createTime)
                .isDeleted(isDeleted)
                .build());
    }
}
