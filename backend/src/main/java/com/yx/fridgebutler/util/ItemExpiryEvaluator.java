package com.yx.fridgebutler.util;

import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.enums.NotificationType;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * 物品保质期判定工具。
 * <p>站内信提醒与每日冰箱报告共用同一套口径，避免两处判定漂移：</p>
 * <ol>
 *   <li>只有同时填写了生产日期与保质期天数的物品才参与计算；</li>
 *   <li>过期日期 = 生产日期 + 保质期天数；</li>
 *   <li>剩余天数 = 过期日期 - 今天，负数表示已过期；</li>
 *   <li>分档：已过期 / 1 天内 / 3 天内 / 7 天内，其余不提醒。</li>
 * </ol>
 */
public final class ItemExpiryEvaluator {

    /** 1 天内过期（含今天到期与明天到期）。 */
    public static final int CRITICAL_DAYS = 1;

    /** 3 天内过期。 */
    public static final int WARNING_DAYS = 3;

    /** 7 天内过期。 */
    public static final int NOTICE_DAYS = 7;

    private ItemExpiryEvaluator() {
    }

    /**
     * 判断物品是否参与保质期计算。
     *
     * @param item 物品
     * @return 同时有生产日期与保质期天数时返回 true
     */
    public static boolean isEvaluable(BizFridgeItem item) {
        return item != null && item.getProductionDate() != null && item.getShelfLifeDays() != null;
    }

    /**
     * 计算过期日期。
     *
     * @param item 物品
     * @return 过期日期，物品不参与计算时返回 null
     */
    public static LocalDate resolveExpireDate(BizFridgeItem item) {
        if (!isEvaluable(item)) {
            return null;
        }
        return item.getProductionDate().plusDays(item.getShelfLifeDays());
    }

    /**
     * 计算距离过期的剩余天数。
     *
     * @param item  物品
     * @param today 业务日期
     * @return 剩余天数（负数表示已过期），物品不参与计算时返回 null
     */
    public static Long resolveDaysUntilExpire(BizFridgeItem item, LocalDate today) {
        LocalDate expireDate = resolveExpireDate(item);
        if (expireDate == null) {
            return null;
        }
        return ChronoUnit.DAYS.between(today, expireDate);
    }

    /**
     * 根据剩余天数判断提醒类型。
     *
     * @param daysUntilExpire 距离过期的剩余天数
     * @return 对应的通知类型，无需提醒时返回 null
     */
    public static NotificationType determineType(long daysUntilExpire) {
        if (daysUntilExpire < 0) {
            return NotificationType.EXPIRED;
        }
        if (daysUntilExpire <= CRITICAL_DAYS) {
            return NotificationType.EXPIRING_CRITICAL;
        }
        if (daysUntilExpire <= WARNING_DAYS) {
            return NotificationType.EXPIRING_WARNING;
        }
        if (daysUntilExpire <= NOTICE_DAYS) {
            return NotificationType.EXPIRING_NOTICE;
        }
        return null;
    }
}
