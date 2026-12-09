package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.BizPurchasePlan;
import com.yx.fridgebutler.entity.BizPurchasePlanItem;
import com.yx.fridgebutler.entity.BizPurchasePlanTemplate;
import com.yx.fridgebutler.entity.BizPurchasePlanTemplateItem;
import com.yx.fridgebutler.entity.BizUnitType;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_purchase_item_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class BizPurchaseItemRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private BizPurchasePlanItemRepository planItemRepository;

    @Autowired
    private BizPurchasePlanTemplateItemRepository templateItemRepository;

    @Autowired
    private BizPurchasePlanRepository planRepository;

    @Autowired
    private BizPurchasePlanTemplateRepository templateRepository;

    @Autowired
    private BizItemUnitRepository unitRepository;

    @Autowired
    private BizUnitTypeRepository unitTypeRepository;

    @Autowired
    private BizFridgeRepository fridgeRepository;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    private BizPurchasePlan plan;
    private BizPurchasePlan otherPlan;
    private BizPurchasePlanTemplate template;
    private BizPurchasePlanTemplate otherTemplate;
    private BizItemUnit unit;

    @BeforeEach
    void setUp() {
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
        SysUser user = userRepository.save(SysUser.builder()
                .username("purchase-item-user")
                .password("{noop}test-password")
                .role(role)
                .avatar("bot")
                .guideCompleted(false)
                .isActivated(true)
                .createTime(BASE_TIME)
                .isDeleted(false)
                .build());
        BizFridge fridge = fridgeRepository.save(BizFridge.builder()
                .fridgeName("厨房冰箱")
                .owner(user)
                .isDefault(true)
                .createTime(BASE_TIME)
                .status(true)
                .isDeleted(false)
                .build());
        plan = savePlan(user, fridge, "周末采购");
        otherPlan = savePlan(user, fridge, "节日采购");
        template = saveTemplate(user, "每周模板");
        otherTemplate = saveTemplate(user, "聚会模板");
        BizUnitType unitType = unitTypeRepository.save(BizUnitType.builder()
                .unitTypeName("数量")
                .isSystemDefault(false)
                .owner(user)
                .createTime(BASE_TIME)
                .isDeleted(false)
                .build());
        unit = unitRepository.save(BizItemUnit.builder()
                .unitName("盒")
                .unitType(unitType)
                .isSystemDefault(false)
                .owner(user)
                .createTime(BASE_TIME)
                .isDeleted(false)
                .build());
    }

    @Test
    void shouldQueryPlanItemsByPlanAndStatus() {
        BizPurchasePlanItem milk = savePlanItem(plan, "牛奶", (byte) 1);
        BizPurchasePlanItem eggs = savePlanItem(plan, "鸡蛋", (byte) 2);
        savePlanItem(otherPlan, "黄油", (byte) 1);

        assertThat(planItemRepository.findByPlan_Id(plan.getId()))
                .extracting(BizPurchasePlanItem::getItemName)
                .containsExactlyInAnyOrder("牛奶", "鸡蛋");
        assertThat(planItemRepository.findByPlan_Id(plan.getId()))
                .allMatch(item -> item.getPlanId().equals(plan.getId()));
        assertThat(planItemRepository.findByPlan_IdAndStatus(plan.getId(), (byte) 1))
                .extracting(BizPurchasePlanItem::getId)
                .containsExactly(milk.getId());
        assertThat(planItemRepository.findByPlan_IdAndStatus(plan.getId(), (byte) 2))
                .extracting(BizPurchasePlanItem::getId)
                .containsExactly(eggs.getId());
        assertThat(planItemRepository.findByPlan_IdAndStatus(otherPlan.getId(), (byte) 1))
                .extracting(BizPurchasePlanItem::getItemName)
                .containsExactly("黄油");
    }

    @Test
    void shouldQueryTemplateItemsByTemplateAssociation() {
        saveTemplateItem(template, "牛奶", 0);
        saveTemplateItem(template, "鸡蛋", 1);
        saveTemplateItem(otherTemplate, "黄油", 0);

        assertThat(templateItemRepository.findByTemplate_Id(template.getId()))
                .extracting(BizPurchasePlanTemplateItem::getItemName)
                .containsExactlyInAnyOrder("牛奶", "鸡蛋");
        assertThat(templateItemRepository.findByTemplate_Id(template.getId()))
                .allMatch(item -> item.getTemplateId().equals(template.getId()));
        assertThat(templateItemRepository.findByTemplate_Id(otherTemplate.getId()))
                .extracting(BizPurchasePlanTemplateItem::getItemName)
                .containsExactly("黄油");
    }

    private BizPurchasePlan savePlan(SysUser user, BizFridge fridge, String name) {
        return planRepository.save(BizPurchasePlan.builder()
                .user(user)
                .fridge(fridge)
                .planName(name)
                .source("MANUAL_CREATE")
                .planStatus((byte) 1)
                .totalItems(0)
                .completedItems(0)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .build());
    }

    private BizPurchasePlanTemplate saveTemplate(SysUser user, String name) {
        return templateRepository.save(BizPurchasePlanTemplate.builder()
                .user(user)
                .templateName(name)
                .itemCount(0)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .build());
    }

    private BizPurchasePlanItem savePlanItem(BizPurchasePlan parent, String name, byte status) {
        return planItemRepository.save(BizPurchasePlanItem.builder()
                .plan(parent)
                .itemName(name)
                .plannedNum(BigDecimal.ONE)
                .itemUnit(unit)
                .status(status)
                .storeInFridge(true)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .build());
    }

    private void saveTemplateItem(BizPurchasePlanTemplate parent, String name, int sortOrder) {
        templateItemRepository.save(BizPurchasePlanTemplateItem.builder()
                .template(parent)
                .itemName(name)
                .plannedNum(BigDecimal.ONE)
                .itemUnit(unit)
                .sortOrder(sortOrder)
                .storeInFridge(true)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .build());
    }
}
