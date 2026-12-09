package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizItemCategory;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.BizUnitType;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_item_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class BizFridgeItemRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private BizFridgeItemRepository itemRepository;

    @Autowired
    private BizFridgeRepository fridgeRepository;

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

    private SysUser owner;
    private BizFridge firstFridge;
    private BizFridge secondFridge;
    private BizItemCategory dairyCategory;
    private BizItemUnit boxUnit;
    private BizItemUnit kilogramUnit;
    private BizUnitType countType;
    private BizUnitType weightType;

    @BeforeEach
    void setUp() {
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
        owner = userRepository.save(SysUser.builder()
                .username("item-owner")
                .password("{noop}test-password")
                .role(role)
                .avatar("bot")
                .guideCompleted(false)
                .isActivated(true)
                .createTime(BASE_TIME)
                .isDeleted(false)
                .build());
        firstFridge = saveFridge("厨房冰箱");
        secondFridge = saveFridge("客厅冰箱");
        dairyCategory = categoryRepository.save(BizItemCategory.builder()
                .categoryName("乳制品")
                .owner(owner)
                .isSystemDefault(false)
                .createTime(BASE_TIME)
                .isDeleted(false)
                .build());
        countType = saveUnitType("数量");
        weightType = saveUnitType("重量");
        boxUnit = saveUnit("盒", countType);
        kilogramUnit = saveUnit("千克", weightType);
    }

    @Test
    void shouldQueryItemsByFridgeAndCategoryAndExcludeDeleted() {
        BizFridgeItem milk = saveItem("牛奶", firstFridge, dairyCategory, boxUnit, false);
        saveItem("已删除牛奶", firstFridge, dairyCategory, boxUnit, true);
        saveItem("鸡蛋", secondFridge, null, boxUnit, false);

        List<BizFridgeItem> items = itemRepository.findByFridge_IdAndIsDeletedFalse(firstFridge.getId());

        assertThat(items).hasSize(1);
        assertThat(items.getFirst().getId()).isEqualTo(milk.getId());
        assertThat(items.getFirst().getFridgeId()).isEqualTo(firstFridge.getId());
        assertThat(items.getFirst().getCategoryId()).isEqualTo(dairyCategory.getId());
        assertThat(itemRepository.countByFridge_IdAndIsDeletedFalse(firstFridge.getId())).isEqualTo(1);
        assertThat(itemRepository.countByCategory_IdAndIsDeletedFalse(dairyCategory.getId())).isEqualTo(1);
        assertThat(itemRepository.searchItemsByFridge_Id(
                firstFridge.getId(), "%奶%", null, null, null, Sort.unsorted()))
                .extracting(BizFridgeItem::getItemName)
                .containsExactly("牛奶");
    }

    @Test
    void shouldSearchItemsThroughNestedUnitTypeAssociation() {
        saveItem("牛奶", firstFridge, dairyCategory, boxUnit, false);
        BizFridgeItem butter = saveItem("黄油", firstFridge, dairyCategory, kilogramUnit, false);
        BizFridgeItem eggs = saveItem("鸡蛋", secondFridge, null, boxUnit, false);

        assertThat(itemRepository.searchItems(
                List.of(firstFridge.getId(), secondFridge.getId()),
                null, null, null, countType.getId(), Sort.unsorted()))
                .extracting(BizFridgeItem::getItemName)
                .containsExactlyInAnyOrder("牛奶", "鸡蛋");
        assertThat(itemRepository.searchItemsByFridge_Id(
                firstFridge.getId(), null, dairyCategory.getId(), null,
                weightType.getId(), Sort.unsorted()))
                .extracting(BizFridgeItem::getId)
                .containsExactly(butter.getId());
        assertThat(itemRepository.searchItemsByFridge_Id(
                secondFridge.getId(), null, null, boxUnit.getId(),
                countType.getId(), Sort.unsorted()))
                .extracting(BizFridgeItem::getId)
                .containsExactly(eggs.getId());
    }

    @Test
    void shouldResolveOwnerAssociationsForItemMetadata() {
        assertThat(categoryRepository.findByIdAndOwner_IdAndIsDeletedFalse(
                dairyCategory.getId(), owner.getId())).isPresent();
        assertThat(categoryRepository.findByIdAndOwner_IdAndIsDeletedFalse(
                dairyCategory.getId(), -1L)).isEmpty();
        assertThat(categoryRepository.existsByCategoryNameAndOwner_IdAndIsDeletedFalse(
                "乳制品", owner.getId())).isTrue();
        assertThat(categoryRepository.existsByCategoryNameAndOwner_IdAndIsDeletedFalse(
                "乳制品", -1L)).isFalse();

        assertThat(unitTypeRepository.findByIdAndOwner_IdAndIsDeletedFalse(
                countType.getId(), owner.getId())).isPresent();
        assertThat(unitTypeRepository.findByIdAndOwner_IdAndIsDeletedFalse(
                countType.getId(), -1L)).isEmpty();
        assertThat(unitTypeRepository.existsByUnitTypeNameAndOwner_IdAndIsDeletedFalse(
                "数量", owner.getId())).isTrue();
        assertThat(unitTypeRepository.existsByUnitTypeNameAndOwner_IdAndIsDeletedFalse(
                "数量", -1L)).isFalse();

        assertThat(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(
                boxUnit.getId(), owner.getId())).isPresent();
        assertThat(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(
                boxUnit.getId(), -1L)).isEmpty();
        assertThat(unitRepository.existsByUnitNameAndOwner_IdAndIsDeletedFalse(
                "盒", owner.getId())).isTrue();
        assertThat(unitRepository.existsByUnitNameAndOwner_IdAndIsDeletedFalse(
                "盒", -1L)).isFalse();
    }

    @Test
    void shouldFindExpiringCandidatesWithRequiredDatesAndShelfLife() {
        BizFridgeItem milk = saveItem("牛奶", firstFridge, dairyCategory, boxUnit, false);
        milk.setProductionDate(java.time.LocalDate.of(2026, 12, 1));
        milk.setShelfLifeDays(30);
        BizFridgeItem eggs = saveItem("鸡蛋", secondFridge, null, boxUnit, false);
        eggs.setProductionDate(java.time.LocalDate.of(2026, 12, 1));
        eggs.setShelfLifeDays(10);
        BizFridgeItem longShelfLife = saveItem("罐头", firstFridge, null, boxUnit, false);
        longShelfLife.setProductionDate(java.time.LocalDate.of(2026, 12, 1));
        longShelfLife.setShelfLifeDays(31);
        BizFridgeItem noProductionDate = saveItem("无生产日期", firstFridge, null, boxUnit, false);
        noProductionDate.setShelfLifeDays(10);
        BizFridgeItem noShelfLife = saveItem("无保质期", firstFridge, null, boxUnit, false);
        noShelfLife.setProductionDate(java.time.LocalDate.of(2026, 12, 1));
        BizFridgeItem deleted = saveItem("已删除", firstFridge, null, boxUnit, true);
        deleted.setProductionDate(java.time.LocalDate.of(2026, 12, 1));
        deleted.setShelfLifeDays(5);

        assertThat(itemRepository.findExpiringCandidates(
                List.of(firstFridge.getId(), secondFridge.getId())))
                .extracting(BizFridgeItem::getId)
                .containsExactlyInAnyOrder(milk.getId(), eggs.getId());
        assertThat(itemRepository.findExpiringCandidates(List.of(firstFridge.getId())))
                .extracting(BizFridgeItem::getId)
                .containsExactly(milk.getId());
        assertThat(itemRepository.countByIsDeletedFalse()).isEqualTo(5);
    }

    private BizFridge saveFridge(String name) {
        return fridgeRepository.save(BizFridge.builder()
                .fridgeName(name)
                .owner(owner)
                .isDefault(false)
                .createTime(BASE_TIME)
                .status(true)
                .isDeleted(false)
                .build());
    }

    private BizUnitType saveUnitType(String name) {
        return unitTypeRepository.save(BizUnitType.builder()
                .unitTypeName(name)
                .isSystemDefault(false)
                .owner(owner)
                .createTime(BASE_TIME)
                .isDeleted(false)
                .build());
    }

    private BizItemUnit saveUnit(String name, BizUnitType type) {
        return unitRepository.save(BizItemUnit.builder()
                .unitName(name)
                .unitType(type)
                .isSystemDefault(false)
                .owner(owner)
                .createTime(BASE_TIME)
                .isDeleted(false)
                .build());
    }

    private BizFridgeItem saveItem(String name, BizFridge fridge, BizItemCategory category,
                                   BizItemUnit unit, boolean isDeleted) {
        return itemRepository.save(BizFridgeItem.builder()
                .fridge(fridge)
                .itemName(name)
                .itemUnit(unit)
                .operator(owner)
                .category(category)
                .itemNum(BigDecimal.ONE)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .isDeleted(isDeleted)
                .build());
    }
}
