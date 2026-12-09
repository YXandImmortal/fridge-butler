package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizPurchasePlan;
import com.yx.fridgebutler.entity.BizPurchasePlanTemplate;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_purchase_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class BizPurchasePlanRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private BizPurchasePlanRepository planRepository;

    @Autowired
    private BizPurchasePlanTemplateRepository templateRepository;

    @Autowired
    private BizFridgeRepository fridgeRepository;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    private SysUser user;
    private SysUser otherUser;
    private BizFridge fridge;

    @BeforeEach
    void setUp() {
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
        user = saveUser(role, "purchase-user");
        otherUser = saveUser(role, "other-purchase-user");
        fridge = fridgeRepository.save(BizFridge.builder()
                .fridgeName("厨房冰箱")
                .owner(user)
                .isDefault(true)
                .createTime(BASE_TIME)
                .status(true)
                .isDeleted(false)
                .build());
    }

    @Test
    void shouldQueryPurchasePlansByUserAssociation() {
        BizPurchasePlan pending = savePlan(user, "周末采购", (byte) 1,
                "MANUAL_CREATE", BASE_TIME);
        BizPurchasePlan completed = savePlan(user, "节日采购", (byte) 2,
                "AI_GENERATE", BASE_TIME.plusSeconds(60));
        savePlan(otherUser, "其他用户采购", (byte) 1, "MANUAL_CREATE", BASE_TIME);

        assertThat(planRepository.findByIdAndUser_Id(pending.getId(), user.getId())).isPresent();
        assertThat(planRepository.findByIdAndUser_Id(pending.getId(), otherUser.getId())).isEmpty();
        assertThat(planRepository.findByUser_Id(
                user.getId(), Sort.by(Sort.Direction.DESC, "createTime")))
                .extracting(BizPurchasePlan::getId)
                .containsExactly(completed.getId(), pending.getId());
        assertThat(planRepository.findByUser_IdAndPlanStatus(
                user.getId(), (byte) 1, Sort.unsorted()))
                .extracting(BizPurchasePlan::getId)
                .containsExactly(pending.getId());
        assertThat(planRepository.findByUser_IdAndSource(
                user.getId(), "AI_GENERATE", Sort.unsorted()))
                .extracting(BizPurchasePlan::getId)
                .containsExactly(completed.getId());
        assertThat(planRepository.countByUser_Id(user.getId())).isEqualTo(2);
    }

    @Test
    void shouldQueryPurchaseTemplatesByUserAssociation() {
        BizPurchasePlanTemplate weekly = saveTemplate(user, "每周采购", BASE_TIME);
        BizPurchasePlanTemplate party = saveTemplate(user, "聚会采购", BASE_TIME.plusSeconds(60));
        saveTemplate(otherUser, "每周采购", BASE_TIME);

        assertThat(templateRepository.findByIdAndUser_Id(weekly.getId(), user.getId())).isPresent();
        assertThat(templateRepository.findByIdAndUser_Id(weekly.getId(), otherUser.getId())).isEmpty();
        assertThat(templateRepository.findByUser_Id(
                user.getId(), Sort.by(Sort.Direction.DESC, "createTime")))
                .extracting(BizPurchasePlanTemplate::getId)
                .containsExactly(party.getId(), weekly.getId());
        assertThat(templateRepository.countByUser_Id(user.getId())).isEqualTo(2);
        assertThat(templateRepository.existsByUser_IdAndTemplateName(user.getId(), "每周采购")).isTrue();
        assertThat(templateRepository.existsByUser_IdAndTemplateName(user.getId(), "不存在")).isFalse();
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

    private BizPurchasePlan savePlan(SysUser planUser, String name, byte status,
                                     String source, Instant createTime) {
        return planRepository.save(BizPurchasePlan.builder()
                .user(planUser)
                .fridge(fridge)
                .planName(name)
                .source(source)
                .planStatus(status)
                .totalItems(0)
                .completedItems(0)
                .createTime(createTime)
                .updateTime(createTime)
                .build());
    }

    private BizPurchasePlanTemplate saveTemplate(SysUser templateUser, String name, Instant createTime) {
        return templateRepository.save(BizPurchasePlanTemplate.builder()
                .user(templateUser)
                .templateName(name)
                .itemCount(0)
                .createTime(createTime)
                .updateTime(createTime)
                .build());
    }
}
