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




    @Transient
    public Long getTemplateId() {
        return template != null ? template.getId() : null;
    }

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


    @Transient
    public Long getCategoryId() {
        return category != null ? category.getId() : null;
    }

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


    @Transient
    public Long getItemUnitId() {
        return itemUnit != null ? itemUnit.getId() : null;
    }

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
