package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizItemAddRecord;
import com.yx.fridgebutler.entity.BizItemChangeRecord;
import com.yx.fridgebutler.entity.BizItemTakeOutRecord;
import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_record_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class BizItemRecordRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-01T02:00:00Z");

    @Autowired
    private BizItemAddRecordRepository addRecordRepository;

    @Autowired
    private BizItemTakeOutRecordRepository takeOutRecordRepository;

    @Autowired
    private BizItemChangeRecordRepository changeRecordRepository;

    @Autowired
    private BizFridgeItemRepository itemRepository;

    @Autowired
    private BizFridgeRepository fridgeRepository;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    @Autowired
    private EntityManager entityManager;

    private SysUser operator;
    private SysUser otherOperator;
    private BizFridge firstFridge;
    private BizFridge secondFridge;
    private BizFridgeItem firstItem;
    private BizFridgeItem secondItem;

    @BeforeEach
    void setUp() {
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("普通用户")
                .roleCode("USER")
                .isDeleted(false)
                .build());
        operator = saveUser(role, "record-operator");
        otherOperator = saveUser(role, "other-record-operator");
        firstFridge = saveFridge("厨房冰箱");
        secondFridge = saveFridge("客厅冰箱");
        firstItem = saveItem(firstFridge, "牛奶");
        secondItem = saveItem(secondFridge, "鸡蛋");
    }

    @Test
    void shouldQueryAddRecordsByAssociationsAndDailyStatistics() {
        saveAddRecord(firstItem, firstFridge, operator, BASE_TIME);
        saveAddRecord(firstItem, firstFridge, operator, BASE_TIME.plusSeconds(3600));
        saveAddRecord(firstItem, firstFridge, operator, BASE_TIME.plusSeconds(86400));
        saveAddRecord(secondItem, secondFridge, operator, BASE_TIME.plusSeconds(86400));
        saveAddRecord(firstItem, firstFridge, operator, BASE_TIME.minusSeconds(86400));
        saveAddRecord(firstItem, firstFridge, otherOperator, BASE_TIME.plusSeconds(86400));
        entityManager.flush();

        assertThat(addRecordRepository.existsByFridge_IdAndCreateTimeAfter(
                firstFridge.getId(), BASE_TIME)).isTrue();
        assertThat(addRecordRepository.existsByFridge_IdAndCreateTimeAfter(
                firstFridge.getId(), BASE_TIME.plusSeconds(172800))).isFalse();
        assertThat(addRecordRepository.countByOperator_Id(operator.getId())).isEqualTo(5);
        assertThat(addRecordRepository.countByOperator_IdAndCreateTimeBetween(
                operator.getId(), BASE_TIME, BASE_TIME.plusSeconds(86400))).isEqualTo(4);
        assertThat(addRecordRepository.findByFridge_IdAndCreateTimeAfter(
                firstFridge.getId(), BASE_TIME))
                .hasSize(3)
                .allMatch(record -> record.getFridgeId().equals(firstFridge.getId()));

        List<Object[]> allFridgesDaily = addRecordRepository.countDailyByOperator_IdAndTimeRange(
                operator.getId(), null, BASE_TIME);
        assertDailyCounts(allFridgesDaily, new String[]{"2026-12-01", "2026-12-02"}, new long[]{2, 2});
        List<Object[]> firstFridgeDaily = addRecordRepository.countDailyByOperator_IdAndTimeRange(
                operator.getId(), firstFridge.getId(), BASE_TIME);
        assertDailyCounts(firstFridgeDaily, new String[]{"2026-12-01", "2026-12-02"}, new long[]{2, 1});
    }

    @Test
    void shouldQueryTakeOutRecordsByAssociationsAndDailyStatistics() {
        saveTakeOutRecord(firstItem, firstFridge, operator, BASE_TIME);
        saveTakeOutRecord(firstItem, firstFridge, operator, BASE_TIME.plusSeconds(86400));
        saveTakeOutRecord(secondItem, secondFridge, operator, BASE_TIME.plusSeconds(86400));
        saveTakeOutRecord(firstItem, firstFridge, operator, BASE_TIME.minusSeconds(86400));
        saveTakeOutRecord(firstItem, firstFridge, otherOperator, BASE_TIME.plusSeconds(86400));
        entityManager.flush();

        assertThat(takeOutRecordRepository.existsByFridge_IdAndCreateTimeAfter(
                firstFridge.getId(), BASE_TIME)).isTrue();
        assertThat(takeOutRecordRepository.existsByFridge_IdAndCreateTimeAfter(
                firstFridge.getId(), BASE_TIME.plusSeconds(172800))).isFalse();
        assertThat(takeOutRecordRepository.countByOperator_IdAndCreateTimeBetween(
                operator.getId(), BASE_TIME, BASE_TIME.plusSeconds(86400))).isEqualTo(3);
        assertThat(takeOutRecordRepository.findByFridge_IdAndCreateTimeAfter(
                firstFridge.getId(), BASE_TIME))
                .hasSize(2)
                .allMatch(record -> record.getFridgeId().equals(firstFridge.getId()));

        List<Object[]> allFridgesDaily = takeOutRecordRepository.countDailyByOperator_IdAndTimeRange(
                operator.getId(), null, BASE_TIME);
        assertDailyCounts(allFridgesDaily, new String[]{"2026-12-01", "2026-12-02"}, new long[]{1, 2});
        List<Object[]> firstFridgeDaily = takeOutRecordRepository.countDailyByOperator_IdAndTimeRange(
                operator.getId(), firstFridge.getId(), BASE_TIME);
        assertDailyCounts(firstFridgeDaily, new String[]{"2026-12-01", "2026-12-02"}, new long[]{1, 1});
    }

    @Test
    void shouldQueryChangeRecordsByFridgeTypeOperatorAndTime() {
        saveChangeRecord(firstItem, firstFridge, operator, "UPDATE_NUM", BASE_TIME);
        saveChangeRecord(firstItem, firstFridge, operator, "UPDATE_NUM", BASE_TIME.plusSeconds(86400));
        saveChangeRecord(firstItem, firstFridge, operator, "UPDATE_NAME", BASE_TIME.plusSeconds(86400));
        saveChangeRecord(firstItem, firstFridge, operator, "UPDATE_NUM", BASE_TIME.minusSeconds(86400));
        saveChangeRecord(firstItem, firstFridge, otherOperator, "UPDATE_NUM", BASE_TIME.plusSeconds(86400));
        entityManager.flush();

        assertThat(changeRecordRepository.existsByFridge_IdAndCreateTimeAfterAndChangeType(
                firstFridge.getId(), BASE_TIME, "UPDATE_NUM")).isTrue();
        assertThat(changeRecordRepository.existsByFridge_IdAndCreateTimeAfterAndChangeType(
                firstFridge.getId(), BASE_TIME, "UPDATE_NAME")).isTrue();
        assertThat(changeRecordRepository.existsByFridge_IdAndCreateTimeAfterAndChangeType(
                firstFridge.getId(), BASE_TIME.plusSeconds(172800), "UPDATE_NUM")).isFalse();
        assertThat(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(
                operator.getId(), BASE_TIME, BASE_TIME.plusSeconds(86400))).isEqualTo(3);
        assertThat(changeRecordRepository.countByOperator_IdAndCreateTimeBetween(
                otherOperator.getId(), BASE_TIME, BASE_TIME.plusSeconds(86400))).isEqualTo(1);
    }

    private void assertDailyCounts(List<Object[]> rows, String[] dates, long[] counts) {
        assertThat(rows).hasSize(dates.length);
        for (int i = 0; i < dates.length; i++) {
            assertThat(rows.get(i)[0].toString()).isEqualTo(dates[i]);
            assertThat(((Number) rows.get(i)[1]).longValue()).isEqualTo(counts[i]);
        }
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

    private BizFridge saveFridge(String name) {
        return fridgeRepository.save(BizFridge.builder()
                .fridgeName(name)
                .owner(operator)
                .isDefault(false)
                .createTime(BASE_TIME)
                .status(true)
                .isDeleted(false)
                .build());
    }

    private BizFridgeItem saveItem(BizFridge fridge, String name) {
        return itemRepository.save(BizFridgeItem.builder()
                .fridge(fridge)
                .itemName(name)
                .operator(operator)
                .itemNum(BigDecimal.TEN)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .isDeleted(false)
                .build());
    }

    private void saveAddRecord(BizFridgeItem item, BizFridge fridge, SysUser recordOperator,
                               Instant createTime) {
        addRecordRepository.save(BizItemAddRecord.builder()
                .item(item)
                .fridge(fridge)
                .itemName(item.getItemName())
                .addNum(BigDecimal.ONE)
                .remainingNum(BigDecimal.ONE)
                .operator(recordOperator)
                .createTime(createTime)
                .build());
    }

    private void saveTakeOutRecord(BizFridgeItem item, BizFridge fridge, SysUser recordOperator,
                                   Instant createTime) {
        takeOutRecordRepository.save(BizItemTakeOutRecord.builder()
                .item(item)
                .fridge(fridge)
                .itemName(item.getItemName())
                .takeOutNum(BigDecimal.ONE)
                .remainingNum(BigDecimal.ONE)
                .operator(recordOperator)
                .createTime(createTime)
                .build());
    }

    private void saveChangeRecord(BizFridgeItem item, BizFridge fridge, SysUser recordOperator,
                                  String changeType, Instant createTime) {
        changeRecordRepository.save(BizItemChangeRecord.builder()
                .item(item)
                .fridge(fridge)
                .changeType(changeType)
                .fieldName("itemNum")
                .oldValue("1")
                .newValue("2")
                .operator(recordOperator)
                .createTime(createTime)
                .build());
    }
}
