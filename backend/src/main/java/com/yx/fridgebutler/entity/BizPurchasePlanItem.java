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
import java.time.LocalDate;

/**
 * BizPurchasePlanItem 实体。
 * <p>对应数据表 {@code biz_purchase_plan_item}，采购方案物品，记录方案中单个物品的计划数量与结算信息。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_purchase_plan_item", indexes = {
        @Index(name = "idx_biz_purchase_plan_item_plan_id",
                columnList = "plan_id"),
        @Index(name = "idx_biz_purchase_plan_item_category_id",
                columnList = "category_id"),
        @Index(name = "idx_biz_purchase_plan_item_item_unit_id",
                columnList = "item_unit_id"),
        @Index(name = "idx_biz_purchase_plan_item_status",
                columnList = "status")})
public class BizPurchasePlanItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @JoinColumn(name = "plan_id", nullable = false)
    private BizPurchasePlan plan;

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

    @Column(name = "actual_num", precision = 10, scale = 2)
    private BigDecimal actualNum;

    @Column(name = "production_date")
    private LocalDate productionDate;

    @Column(name = "shelf_life_days")
    private Integer shelfLifeDays;

    @Size(max = 100)
    @Column(name = "storage_location", length = 100)
    private String storageLocation;

    @NotNull
    @ColumnDefault("1")
    @Column(name = "status", nullable = false)
    private Byte status;

    @Size(max = 255)
    @Column(name = "remark")
    private String remark;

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




    /** 获取关联 {@code plan} 的 ID；关联对象为空时返回 {@code null}。 */
    @Transient
    public Long getPlanId() {
        return plan != null ? plan.getId() : null;
    }

    /** 按 ID 设置关联 {@code plan} 的引用；ID 为 {@code null} 时清空关联对象。 */
    @Transient
    public void setPlanId(Long planId) {
        if (planId == null) {
            this.plan = null;
        } else {
            BizPurchasePlan reference = new BizPurchasePlan();
            reference.setId(planId);
            this.plan = reference;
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
