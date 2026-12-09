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
@Table(name = "biz_item_add_record", indexes = {
        @Index(name = "idx_biz_item_add_record_item_id",
                columnList = "item_id"),
        @Index(name = "idx_biz_item_add_record_fridge_id",
                columnList = "fridge_id"),
        @Index(name = "idx_biz_item_add_record_operator_id",
                columnList = "operator_id"),
        @Index(name = "idx_biz_item_add_record_create_time",
                columnList = "create_time"),
        @Index(name = "idx_biz_item_add_record_item_unit_id",
                columnList = "item_unit_id")})
public class BizItemAddRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private BizFridgeItem item;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fridge_id", nullable = false)
    private BizFridge fridge;

    @Size(max = 50)
    @NotNull
    @Column(name = "item_name", nullable = false, length = 50)
    private String itemName;

    @NotNull
    @Column(name = "add_num", nullable = false, precision = 10, scale = 2)
    private BigDecimal addNum;

    @NotNull
    @Column(name = "remaining_num", nullable = false, precision = 10, scale = 2)
    private BigDecimal remainingNum;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operator_id", nullable = false)
    private SysUser operator;

    @Size(max = 255)
    @ColumnDefault("''")
    @Column(name = "remark")
    private String remark;

    @NotNull
    @ColumnDefault("CURRENT_TIMESTAMP(6)")
    @Column(name = "create_time", nullable = false)
    private Instant createTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JoinColumn(name = "item_unit_id")
    private BizItemUnit itemUnit;

    @Size(max = 20)
    @Column(name = "unit_name", length = 20)
    private String unitName;




    @Transient
    public Long getItemId() {
        return item != null ? item.getId() : null;
    }

    @Transient
    public void setItemId(Long itemId) {
        if (itemId == null) {
            this.item = null;
        } else {
            BizFridgeItem reference = new BizFridgeItem();
            reference.setId(itemId);
            this.item = reference;
        }
    }


    @Transient
    public Long getFridgeId() {
        return fridge != null ? fridge.getId() : null;
    }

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


    @Transient
    public Long getOperatorId() {
        return operator != null ? operator.getId() : null;
    }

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
