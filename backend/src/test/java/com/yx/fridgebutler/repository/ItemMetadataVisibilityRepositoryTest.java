package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizItemCategory;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.BizUnitType;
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
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_metadata_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class ItemMetadataVisibilityRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private BizItemCategoryRepository categoryRepository;

    @Autowired
    private BizItemUnitRepository unitRepository;

    @Autowired
    private BizUnitTypeRepository unitTypeRepository;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    private SysUser user;
    private SysUser otherUser;
    private BizUnitType countType;
    private BizUnitType weightType;

    @BeforeEach
    void setUp() {
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
        user = saveUser(role, "metadata-user");
        otherUser = saveUser(role, "other-metadata-user");
        countType = saveUnitType("数量", user, false, false);
        weightType = saveUnitType("重量", user, false, false);
    }

    @Test
    void shouldReturnOwnAndSystemCategoriesOnly() {
        BizItemCategory own = saveCategory("个人分类", user, false, false);
        BizItemCategory system = saveCategory("系统分类", null, true, false);
        BizItemCategory other = saveCategory("他人分类", otherUser, false, false);
        saveCategory("已删除系统分类", null, true, true);

        assertThat(categoryRepository.findAllByOwner_IdOrSystemDefault(user.getId()))
                .extracting(BizItemCategory::getId)
                .containsExactlyInAnyOrder(own.getId(), system.getId());
        assertThat(categoryRepository.findAllByOwner_IdOrSystemDefault(otherUser.getId()))
                .extracting(BizItemCategory::getId)
                .containsExactlyInAnyOrder(other.getId(), system.getId());
        assertThat(categoryRepository.findByIsSystemDefaultTrueAndIsDeletedFalse())
                .extracting(BizItemCategory::getId)
                .containsExactly(system.getId());
    }

    @Test
    void shouldReturnOwnAndSystemUnitTypesOnly() {
        BizUnitType system = saveUnitType("系统类型", null, true, false);
        BizUnitType other = saveUnitType("他人类型", otherUser, false, false);
        saveUnitType("已删除系统类型", null, true, true);

        assertThat(unitTypeRepository.findAllByOwner_IdOrSystemDefault(user.getId()))
                .extracting(BizUnitType::getId)
                .containsExactlyInAnyOrder(countType.getId(), weightType.getId(), system.getId());
        assertThat(unitTypeRepository.findAllByOwner_IdOrSystemDefault(otherUser.getId()))
                .extracting(BizUnitType::getId)
                .containsExactlyInAnyOrder(other.getId(), system.getId());
        assertThat(unitTypeRepository.findByIsSystemDefaultTrueAndIsDeletedFalse())
                .extracting(BizUnitType::getId)
                .containsExactly(system.getId());
    }

    @Test
    void shouldFilterUnitsByOwnerSystemDefaultAndUnitType() {
        BizItemUnit own = saveUnit("个人盒", countType, user, false, false);
        BizItemUnit system = saveUnit("系统盒", countType, null, true, false);
        BizItemUnit systemWeight = saveUnit("系统千克", weightType, null, true, false);
        saveUnit("他人盒", countType, otherUser, false, false);
        saveUnit("已删除系统盒", countType, null, true, true);

        assertThat(unitRepository.findAllByOwner_IdOrSystemDefault(user.getId()))
                .extracting(BizItemUnit::getId)
                .containsExactlyInAnyOrder(own.getId(), system.getId(), systemWeight.getId());
        assertThat(unitRepository.findByIsSystemDefaultTrueAndIsDeletedFalse())
                .extracting(BizItemUnit::getId)
                .containsExactlyInAnyOrder(system.getId(), systemWeight.getId());
        assertThat(unitRepository.findAllByUnitType_IdAndOwnerIdOrSystemDefault(
                countType.getId(), user.getId()))
                .extracting(BizItemUnit::getId)
                .containsExactlyInAnyOrder(own.getId(), system.getId());
        assertThat(unitRepository.findAllByUnitType_IdAndOwnerIdOrSystemDefault(
                weightType.getId(), user.getId()))
                .extracting(BizItemUnit::getId)
                .containsExactly(systemWeight.getId());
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

    private BizItemCategory saveCategory(String name, SysUser owner,
                                         boolean systemDefault, boolean deleted) {
        return categoryRepository.save(BizItemCategory.builder()
                .categoryName(name)
                .owner(owner)
                .isSystemDefault(systemDefault)
                .createTime(BASE_TIME)
                .isDeleted(deleted)
                .build());
    }

    private BizUnitType saveUnitType(String name, SysUser owner,
                                     boolean systemDefault, boolean deleted) {
        return unitTypeRepository.save(BizUnitType.builder()
                .unitTypeName(name)
                .owner(owner)
                .isSystemDefault(systemDefault)
                .createTime(BASE_TIME)
                .isDeleted(deleted)
                .build());
    }

    private BizItemUnit saveUnit(String name, BizUnitType type, SysUser owner,
                                 boolean systemDefault, boolean deleted) {
        return unitRepository.save(BizItemUnit.builder()
                .unitName(name)
                .unitType(type)
                .owner(owner)
                .isSystemDefault(systemDefault)
                .createTime(BASE_TIME)
                .isDeleted(deleted)
                .build());
    }
}
