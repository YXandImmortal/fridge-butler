package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * BizPurchasePlan 实体。
 * <p>对应数据表 {@code biz_purchase_plan}，采购方案，记录方案名称、状态、来源与完成进度。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_purchase_plan", indexes = {
        @Index(name = "idx_biz_purchase_plan_user_id",
                columnList = "user_id"),
        @Index(name = "idx_biz_purchase_plan_fridge_id",
                columnList = "fridge_id"),
        @Index(name = "idx_biz_purchase_plan_plan_status",
                columnList = "plan_status")})
public class BizPurchasePlan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private SysUser user;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fridge_id", nullable = false)
    private BizFridge fridge;

    @Size(max = 100)
    @NotNull
    @Column(name = "plan_name", nullable = false, length = 100)
    private String planName;

    @Size(max = 50)
    @NotNull
    @ColumnDefault("'MANUAL_CREATE'")
    @Column(name = "source", nullable = false, length = 50)
    private String source;

    @NotNull
    @ColumnDefault("1")
    @Column(name = "plan_status", nullable = false)
    private Byte planStatus;

    @Size(max = 255)
    @Column(name = "scene_desc")
    private String sceneDesc;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "total_items", nullable = false)
    private Integer totalItems;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "completed_items", nullable = false)
    private Integer completedItems;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time")
    private Instant createTime;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;

    @OneToMany(mappedBy = "plan")
    private Set<BizPurchasePlanItem> bizPurchasePlanItems = new LinkedHashSet<>();




    /** 获取关联 {@code user} 的 ID；关联对象为空时返回 {@code null}。 */
    @Transient
    public Long getUserId() {
        return user != null ? user.getId() : null;
    }

    /** 按 ID 设置关联 {@code user} 的引用；ID 为 {@code null} 时清空关联对象。 */
    @Transient
    public void setUserId(Long userId) {
        if (userId == null) {
            this.user = null;
        } else {
            SysUser reference = new SysUser();
            reference.setId(userId);
            this.user = reference;
        }
    }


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
