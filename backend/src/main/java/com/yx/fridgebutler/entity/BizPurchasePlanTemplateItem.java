package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * BizPurchasePlanTemplateItem 实体。
 * <p>对应数据表 {@code biz_purchase_plan_template_item}，采购计划模板物品，记录模板中包含的物品项。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_purchase_plan_template_item", indexes = {
        @Index(name = "idx_biz_purchase_plan_template_item_template_id",
                columnList = "template_id"),
        @Index(name = "idx_biz_purchase_plan_template_item_category_id",
                columnList = "category_id"),
        @Index(name = "idx_biz_purchase_plan_template_item_item_unit_id",
                columnList = "item_unit_id")})
public class BizPurchasePlanTemplateItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @JoinColumn(name = "template_id", nullable = false)
    private BizPurchasePlanTemplate template;

    @Size(max = 100)
    @NotNull
    @Column(name = "item_name", nullable = false, length = 100)
    private String itemName;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JoinColumn(name = "category_id")
    private BizItemCategory category;

    @NotNull
    @Column(name = "planned_num", nullable = false, precision = 10, scale = 2)
    private BigDecimal plannedNum;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_unit_id", nullable = false)
    private BizItemUnit itemUnit;

    @ColumnDefault("0")
    @Column(name = "sort_order")
    private Integer sortOrder;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time")
    private Instant createTime;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;

    @NotNull
    @ColumnDefault("1")
    @Column(name = "store_in_fridge", nullable = false)
    private Boolean storeInFridge;




    /** 获取关联 {@code template} 的 ID；关联对象为空时返回 {@code null}。 */
    @Transient
    public Long getTemplateId() {
        return template != null ? template.getId() : null;
    }

    /** 按 ID 设置关联 {@code template} 的引用；ID 为 {@code null} 时清空关联对象。 */
    @Transient
    public void setTemplateId(Long templateId) {
        if (templateId == null) {
            this.template = null;
        } else {
            BizPurchasePlanTemplate reference = new BizPurchasePlanTemplate();
            reference.setId(templateId);
            this.template = reference;
        }
    }


    /** 获取关联 {@code category} 的 ID；关联对象为空时返回 {@code null}。 */
    @Transient
    public Long getCategoryId() {
        return category != null ? category.getId() : null;
    }

    /** 按 ID 设置关联 {@code category} 的引用；ID 为 {@code null} 时清空关联对象。 */
    @Transient
    public void setCategoryId(Long categoryId) {
        if (categoryId == null) {
            this.category = null;
        } else {
            BizItemCategory reference = new BizItemCategory();
            reference.setId(categoryId);
            this.category = reference;
        }
    }


    /** 获取关联 {@code itemUnit} 的 ID；关联对象为空时返回 {@code null}。 */
    @Transient
    public Long getItemUnitId() {
        return itemUnit != null ? itemUnit.getId() : null;
    }

    /** 按 ID 设置关联 {@code itemUnit} 的引用；ID 为 {@code null} 时清空关联对象。 */
    @Transient
    public void setItemUnitId(Long itemUnitId) {
        if (itemUnitId == null) {
            this.itemUnit = null;
        } else {
            BizItemUnit reference = new BizItemUnit();
            reference.setId(itemUnitId);
            this.itemUnit = reference;
        }
    }
}
