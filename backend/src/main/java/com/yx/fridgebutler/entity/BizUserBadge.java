package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

/**
 * BizUserBadge 实体。
 * <p>对应数据表 {@code biz_user_badge}，用户徽章，记录用户已解锁的徽章及解锁时间。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_user_badge", uniqueConstraints = {@UniqueConstraint(name = "uk_biz_user_badge_user_id_badge_code",
        columnNames = {
                "user_id",
                "badge_code"})})
public class BizUserBadge {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private SysUser user;

    @Size(max = 50)
    @NotNull
    @Column(name = "badge_code", nullable = false, length = 50)
    private String badgeCode;

    @ColumnDefault("CURRENT_TIMESTAMP(3)")
    @Column(name = "unlocked_at")
    private Instant unlockedAt;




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
