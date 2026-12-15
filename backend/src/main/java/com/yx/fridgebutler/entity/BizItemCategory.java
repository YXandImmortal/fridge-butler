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
 * BizItemCategory 实体。
 * <p>对应数据表 {@code biz_item_category}，物品分类，支持系统默认分类与用户自定义分类。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_item_category", indexes = {@Index(name = "idx_biz_item_category_owner_id",
        columnList = "owner_id")})
public class BizItemCategory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Size(max = 30)
    @NotNull
    @Column(name = "category_name", nullable = false, length = 30)
    private String categoryName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private SysUser owner;

    @ColumnDefault("1")
    @Column(name = "is_system_default")
    private Boolean isSystemDefault;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time")
    private Instant createTime;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;

    @ColumnDefault("0")
    @Column(name = "is_deleted")
    private Boolean isDeleted;

    @OneToMany(mappedBy = "category")
    private Set<BizFridgeItem> bizFridgeItems = new LinkedHashSet<>();

    @OneToMany(mappedBy = "category")
    private Set<BizPurchasePlanItem> bizPurchasePlanItems = new LinkedHashSet<>();

    @OneToMany(mappedBy = "category")
    private Set<BizPurchasePlanTemplateItem> bizPurchasePlanTemplateItems = new LinkedHashSet<>();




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
}
