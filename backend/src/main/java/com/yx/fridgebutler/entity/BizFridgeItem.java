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
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * BizFridgeItem 实体。
 * <p>对应数据表 {@code biz_fridge_item}，冰箱物品，记录物品的分类、单位、存放位置与保质期信息。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_fridge_item", indexes = {
        @Index(name = "idx_biz_fridge_item_fridge_id",
                columnList = "fridge_id"),
        @Index(name = "idx_biz_fridge_item_item_name",
                columnList = "item_name"),
        @Index(name = "idx_biz_fridge_item_item_unit_id",
                columnList = "item_unit_id"),
        @Index(name = "idx_biz_fridge_item_operator_id",
                columnList = "operator_id"),
        @Index(name = "idx_biz_fridge_item_category_id",
                columnList = "category_id")})
public class BizFridgeItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fridge_id", nullable = false)
    private BizFridge fridge;

    @Size(max = 50)
    @NotNull
    @Column(name = "item_name", nullable = false, length = 50)
    private String itemName;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JoinColumn(name = "item_unit_id")
    private BizItemUnit itemUnit;

    @Column(name = "stored_date")
    private LocalDate storedDate;

    @Column(name = "production_date")
    private LocalDate productionDate;

    @Column(name = "shelf_life_days")
    private Integer shelfLifeDays;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operator_id", nullable = false)
    private SysUser operator;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JoinColumn(name = "category_id")
    private BizItemCategory category;

    @NotNull
    @ColumnDefault("0.00")
    @Column(name = "item_num", nullable = false, precision = 10, scale = 2)
    private BigDecimal itemNum;

    @Size(max = 255)
    @ColumnDefault("''")
    @Column(name = "remark")
    private String remark;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time")
    private Instant createTime;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;

    @ColumnDefault("0")
    @Column(name = "is_deleted")
    private Boolean isDeleted;

    @Size(max = 50)
    @Column(name = "storage_location", length = 50)
    private String storageLocation;

    @OneToMany(mappedBy = "item")
    private Set<BizItemAddRecord> bizItemAddRecords = new LinkedHashSet<>();

    @OneToMany(mappedBy = "item")
    private Set<BizItemChangeRecord> bizItemChangeRecords = new LinkedHashSet<>();

    @OneToMany(mappedBy = "item")
    private Set<BizItemTakeOutRecord> bizItemTakeOutRecords = new LinkedHashSet<>();

    @OneToMany(mappedBy = "item")
    private Set<SysNotification> sysNotifications = new LinkedHashSet<>();




    /** 获取关联 {@code fridge} 的 ID；关联对象为空时返回 {@code null}。 */
    @Transient
    public Long getFridgeId() {
        return fridge != null ? fridge.getId() : null;
    }

    /** 按 ID 设置关联 {@code fridge} 的引用；ID 为 {@code null} 时清空关联对象。 */
    @Transient
    public void setFridgeId(Long fridgeId) {
        if (fridgeId == null) {
            this.fridge = null;
        } else {
            BizFridge reference = new BizFridge();
            reference.setId(fridgeId);
            this.fridge = reference;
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


    /** 获取关联 {@code operator} 的 ID；关联对象为空时返回 {@code null}。 */
    @Transient
    public Long getOperatorId() {
        return operator != null ? operator.getId() : null;
    }

    /** 按 ID 设置关联 {@code operator} 的引用；ID 为 {@code null} 时清空关联对象。 */
    @Transient
    public void setOperatorId(Long operatorId) {
        if (operatorId == null) {
            this.operator = null;
        } else {
            SysUser reference = new SysUser();
            reference.setId(operatorId);
            this.operator = reference;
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
}
