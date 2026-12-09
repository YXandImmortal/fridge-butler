package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_item_change_record", indexes = {
        @Index(name = "idx_biz_item_change_record_item_id",
                columnList = "item_id"),
        @Index(name = "idx_biz_item_change_record_fridge_id",
                columnList = "fridge_id"),
        @Index(name = "idx_biz_item_change_record_change_type",
                columnList = "change_type"),
        @Index(name = "idx_biz_item_change_record_operator_id",
                columnList = "operator_id"),
        @Index(name = "idx_biz_item_change_record_create_time",
                columnList = "create_time")})
public class BizItemChangeRecord {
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
    @Column(name = "change_type", nullable = false, length = 50)
    private String changeType;

    @Size(max = 50)
    @NotNull
    @Column(name = "field_name", nullable = false, length = 50)
    private String fieldName;

    @Size(max = 255)
    @Column(name = "old_value")
    private String oldValue;

    @Size(max = 255)
    @Column(name = "new_value")
    private String newValue;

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
}
