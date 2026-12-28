package com.yx.fridgebutler.vo.item;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 图片识别出的单个物品响应 VO。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ItemImageRecognitionItemVO {

    /**
     * 标准化后的物品名称。
     */
    private String itemName;

    /**
     * 分类 ID，无合适分类时为 null。
     */
    private Long categoryId;

    /**
     * 分类名称，无合适分类时为 null。
     */
    private String categoryName;

    /**
     * 单位 ID，无合适单位时为 null。
     */
    private Long unitId;

    /**
     * 单位名称，无合适单位时为 null。
     */
    private String unitName;

    /**
     * 单位类型名称，无合适单位时为 null。
     */
    private String unitTypeName;

    /**
     * 数量，读不出时为 1。
     */
    private BigDecimal itemNum;

    /**
     * 生产日期，图片中看不清时为 null。
     */
    private LocalDate productionDate;

    /**
     * 保质期天数，图片中看不清时为 null。
     */
    private Integer shelfLifeDays;

    /**
     * 入库日期，固定为识别当天。
     */
    private LocalDate storedDate;

    /**
     * 推荐存储位置，无推荐时为 null。
     */
    private String storageLocation;

    /**
     * 备注，无备注时为 null。
     */
    private String remark;

}
