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
 * BizPurchasePlanTemplate 实体。
 * <p>对应数据表 {@code biz_purchase_plan_template}，采购计划模板，保存用户可复用的采购计划模板。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_purchase_plan_template", indexes = {@Index(name = "idx_biz_purchase_plan_template_user_id",
        columnList = "user_id")})
public class BizPurchasePlanTemplate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private SysUser user;

    @Size(max = 100)
    @NotNull
    @Column(name = "template_name", nullable = false, length = 100)
    private String templateName;

    @Size(max = 255)
    @Column(name = "scene_desc")
    private String sceneDesc;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "item_count", nullable = false)
    private Integer itemCount;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time")
    private Instant createTime;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;

    @OneToMany(mappedBy = "template")
    private Set<BizPurchasePlanTemplateItem> bizPurchasePlanTemplateItems = new LinkedHashSet<>();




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
}
