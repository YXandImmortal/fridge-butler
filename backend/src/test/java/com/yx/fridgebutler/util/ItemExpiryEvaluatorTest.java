package com.yx.fridgebutler.util;

import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.enums.NotificationType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 物品保质期判定工具测试。
 */
class ItemExpiryEvaluatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 31);

    @Test
    void shouldDetermineTypeByBoundaryDays() {
        assertThat(ItemExpiryEvaluator.determineType(-1)).isEqualTo(NotificationType.EXPIRED);
        assertThat(ItemExpiryEvaluator.determineType(0)).isEqualTo(NotificationType.EXPIRING_CRITICAL);
        assertThat(ItemExpiryEvaluator.determineType(1)).isEqualTo(NotificationType.EXPIRING_CRITICAL);
        assertThat(ItemExpiryEvaluator.determineType(2)).isEqualTo(NotificationType.EXPIRING_WARNING);
        assertThat(ItemExpiryEvaluator.determineType(3)).isEqualTo(NotificationType.EXPIRING_WARNING);
        assertThat(ItemExpiryEvaluator.determineType(4)).isEqualTo(NotificationType.EXPIRING_NOTICE);
        assertThat(ItemExpiryEvaluator.determineType(7)).isEqualTo(NotificationType.EXPIRING_NOTICE);
        assertThat(ItemExpiryEvaluator.determineType(8)).isNull();
    }

    @Test
    void shouldSkipItemsWithoutProductionDateOrShelfLife() {
        BizFridgeItem noDate = BizFridgeItem.builder().shelfLifeDays(5).build();
        BizFridgeItem noShelfLife = BizFridgeItem.builder().productionDate(TODAY).build();

        assertThat(ItemExpiryEvaluator.isEvaluable(noDate)).isFalse();
        assertThat(ItemExpiryEvaluator.isEvaluable(noShelfLife)).isFalse();
        assertThat(ItemExpiryEvaluator.isEvaluable(null)).isFalse();
        assertThat(ItemExpiryEvaluator.resolveExpireDate(noDate)).isNull();
        assertThat(ItemExpiryEvaluator.resolveDaysUntilExpire(noShelfLife, TODAY)).isNull();
    }

    @Test
    void shouldResolveExpireDateAndDays() {
        BizFridgeItem item = BizFridgeItem.builder()
                .productionDate(TODAY.minusDays(2))
                .shelfLifeDays(5)
                .build();

        assertThat(ItemExpiryEvaluator.isEvaluable(item)).isTrue();
        assertThat(ItemExpiryEvaluator.resolveExpireDate(item)).isEqualTo(TODAY.plusDays(3));
        assertThat(ItemExpiryEvaluator.resolveDaysUntilExpire(item, TODAY)).isEqualTo(3L);
        assertThat(ItemExpiryEvaluator.resolveDaysUntilExpire(item, TODAY.plusDays(4))).isEqualTo(-1L);
    }
}
