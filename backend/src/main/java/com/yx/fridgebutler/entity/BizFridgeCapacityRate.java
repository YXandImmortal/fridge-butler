package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

/**
 * BizFridgeCapacityRate 实体。
 * <p>对应数据表 {@code biz_fridge_capacity_rate}，冰箱容量利用率，保存单个冰箱的容量占用统计结果。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_fridge_capacity_rate", indexes = {@Index(name = "idx_biz_fridge_capacity_rate_last_calculate_time",
        columnList = "last_calculate_time")}, uniqueConstraints = {@UniqueConstraint(name = "uk_biz_fridge_capacity_rate_fridge_id",
        columnNames = {"fridge_id"})})
public class BizFridgeCapacityRate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @JoinColumn(name = "fridge_id", nullable = false)
    private BizFridge fridge;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "rate", nullable = false)
    private Integer rate;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "item_count", nullable = false)
    private Integer itemCount;

    @Column(name = "total_capacity")
    private Integer totalCapacity;

    @Column(name = "fridge_type_id")
    private Long fridgeTypeId;

    @NotNull
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "last_calculate_time", nullable = false)
    private Instant lastCalculateTime;

    @NotNull
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time", nullable = false)
    private Instant createTime;

    @NotNull
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time", nullable = false)
    private Instant updateTime;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "is_deleted", nullable = false)
    private Byte isDeleted;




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
}
