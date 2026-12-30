package com.yx.fridgebutler.dto.report;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 每日冰箱报告邮件模板上下文。
 * <p>用于向 Thymeleaf 模板 {@code mail/daily-report} 传递渲染邮件正文所需的数据。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DailyReportEmailContext {

    /** 报告日期文本，例如 12月31日。 */
    private String reportDateText;

    /** 星期文本，例如 星期四。 */
    private String weekdayText;

    /** 保鲜评分。 */
    private Integer score;

    /** 涨跌描述文本。 */
    private String scoreDeltaText;

    /** 已过期物品（最多若干条）。 */
    private List<ItemRow> expiredItems;

    /** 已过期物品总数。 */
    private int expiredTotal;

    /** 1 天内到期物品。 */
    private List<ItemRow> expiring1dItems;

    /** 1 天内到期物品总数。 */
    private int expiring1dTotal;

    /** 3 天内到期物品。 */
    private List<ItemRow> expiring3dItems;

    /** 3 天内到期物品总数。 */
    private int expiring3dTotal;

    /** 已过期物品中未展示的条数。 */
    private int expiredMore;

    /** 1 天内到期物品中未展示的条数。 */
    private int expiring1dMore;

    /** 3 天内到期物品中未展示的条数。 */
    private int expiring3dMore;

    /** 冰箱数量。 */
    private int fridgeCount;

    /** 物品总数。 */
    private int itemCount;

    /** 平均容量占用率文本，例如 62%。 */
    private String capacityRateText;

    /** 7 天内到期物品数量。 */
    private int expiring7dCount;

    /** 物品管理入口链接。 */
    private String itemManageUrl;

    /** 采购助手入口链接。 */
    private String purchaseUrl;

    /** 数据中心入口链接。 */
    private String dataCenterUrl;

    /** 设置页链接。 */
    private String settingUrl;

    /** 退订链接。 */
    private String unsubscribeUrl;

    /** 数据截止说明。 */
    private String dataCutoffText;

    /** 统计口径说明。 */
    private String scopeNoteText;

    /**
     * 邮件中的物品项。
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ItemRow {

        /** 物品名称（超长已截断）。 */
        private String itemName;

        /** 数量文本，例如 2 个。 */
        private String quantityText;

        /** 所属冰箱名称。 */
        private String fridgeName;

        /** 剩余天数文本。 */
        private String daysText;
    }

}
