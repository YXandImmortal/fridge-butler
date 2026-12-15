package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * BizFridge 实体。
 * <p>对应数据表 {@code biz_fridge}，冰箱，记录用户冰箱的名称、类型与容量等基础信息。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_fridge", indexes = {
        @Index(name = "idx_biz_fridge_owner_id",
                columnList = "owner_id"),
        @Index(name = "idx_biz_fridge_fridge_type_id",
                columnList = "fridge_type_id")})
public class BizFridge {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Size(max = 30)
    @NotNull
    @Column(name = "fridge_name", nullable = false, length = 30)
    private String fridgeName;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private SysUser owner;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JoinColumn(name = "fridge_type_id")
    private BizFridgeType fridgeType;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "is_default", nullable = false)
    private Boolean isDefault;

    @Size(max = 255)
    @Column(name = "fridge_address")
    private String fridgeAddress;

    @Column(name = "total_capacity")
    private Integer totalCapacity;

    @Size(max = 255)
    @Column(name = "remark")
    private String remark;

    @NotNull
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time", nullable = false)
    private Instant createTime;

    @ColumnDefault("1")
    @Column(name = "status")
    private Boolean status;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;

    @ColumnDefault("0")
    @Column(name = "is_deleted")
    private Boolean isDeleted;

    @OneToOne(mappedBy = "fridge")
    private BizFridgeCapacityRate bizFridgeCapacityRate;

    @OneToMany(mappedBy = "fridge")
    private Set<BizFridgeItem> bizFridgeItems = new LinkedHashSet<>();

    @OneToMany(mappedBy = "fridge")
    private Set<BizItemAddRecord> bizItemAddRecords = new LinkedHashSet<>();

    @OneToMany(mappedBy = "fridge")
    private Set<BizItemChangeRecord> bizItemChangeRecords = new LinkedHashSet<>();

    @OneToMany(mappedBy = "fridge")
    private Set<BizItemTakeOutRecord> bizItemTakeOutRecords = new LinkedHashSet<>();

    @OneToMany(mappedBy = "fridge")
    private Set<BizPurchasePlan> bizPurchasePlans = new LinkedHashSet<>();

    @OneToMany(mappedBy = "fridge")
    private Set<SysNotification> sysNotifications = new LinkedHashSet<>();




    /** 获取关联 {@code owner} 的 ID；关联对象为空时返回 {@code null}。 */
    @Transient
    public Long getOwnerId() {
        return owner != null ? owner.getId() : null;
    }

    /** 按 ID 设置关联 {@code owner} 的引用；ID 为 {@code null} 时清空关联对象。 */
    @Transient
    public void setOwnerId(Long ownerId) {
        if (ownerId == null) {
            this.owner = null;
        } else {
            SysUser reference = new SysUser();
            reference.setId(ownerId);
            this.owner = reference;
        }
    }


    /** 获取关联 {@code fridgeType} 的 ID；关联对象为空时返回 {@code null}。 */
    @Transient
    public Long getFridgeTypeId() {
        return fridgeType != null ? fridgeType.getId() : null;
    }

    /** 按 ID 设置关联 {@code fridgeType} 的引用；ID 为 {@code null} 时清空关联对象。 */
    @Transient
    public void setFridgeTypeId(Long fridgeTypeId) {
        if (fridgeTypeId == null) {
            this.fridgeType = null;
        } else {
            BizFridgeType reference = new BizFridgeType();
            reference.setId(fridgeTypeId);
            this.fridgeType = reference;
        }
    }
}
