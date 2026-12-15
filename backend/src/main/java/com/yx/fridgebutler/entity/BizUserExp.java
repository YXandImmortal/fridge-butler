package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;
import java.time.LocalDate;

/**
 * BizUserExp 实体。
 * <p>对应数据表 {@code biz_user_exp}，用户经验值，保存用户当前等级与累计经验值。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_user_exp", uniqueConstraints = {@UniqueConstraint(name = "uk_biz_user_exp_user_id",
        columnNames = {"user_id"})})
public class BizUserExp {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private SysUser user;

    @ColumnDefault("0")
    @Column(name = "current_exp")
    private Integer currentExp;

    @ColumnDefault("0")
    @Column(name = "total_exp")
    private Integer totalExp;

    @ColumnDefault("1")
    @Column(name = "current_level")
    private Integer currentLevel;

    @ColumnDefault("0")
    @Column(name = "daily_exp_today")
    private Integer dailyExpToday;

    @Column(name = "daily_exp_date")
    private LocalDate dailyExpDate;

    @Size(max = 50)
    @Column(name = "title_custom", length = 50)
    private String titleCustom;

    @ColumnDefault("CURRENT_TIMESTAMP(3)")
    @Column(name = "created_at")
    private Instant createdAt;

    @ColumnDefault("CURRENT_TIMESTAMP(3)")
    @Column(name = "updated_at")
    private Instant updatedAt;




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
