package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;
import java.time.LocalDate;

/**
 * BizUserStreak 实体。
 * <p>对应数据表 {@code biz_user_streak}，用户连续使用记录，保存连续使用天数等数据。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_user_streak", uniqueConstraints = {@UniqueConstraint(name = "uk_biz_user_streak_user_id",
        columnNames = {"user_id"})})
public class BizUserStreak {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private SysUser user;

    @ColumnDefault("0")
    @Column(name = "current_streak")
    private Integer currentStreak;

    @ColumnDefault("0")
    @Column(name = "max_streak")
    private Integer maxStreak;

    @ColumnDefault("2")
    @Column(name = "protect_count_remaining")
    private Integer protectCountRemaining;

    @ColumnDefault("2")
    @Column(name = "protect_count_total")
    private Integer protectCountTotal;

    @ColumnDefault("0")
    @Column(name = "protect_count_used")
    private Integer protectCountUsed;

    @Size(max = 7)
    @ColumnDefault("''")
    @Column(name = "protect_reset_month", length = 7)
    private String protectResetMonth;

    @ColumnDefault("1")
    @Column(name = "auto_protect_enabled")
    private Byte autoProtectEnabled;

    @ColumnDefault("1")
    @Column(name = "protect_notify_enabled")
    private Byte protectNotifyEnabled;

    @Column(name = "last_check_date")
    private LocalDate lastCheckDate;

    @ColumnDefault("0")
    @Column(name = "last_check_result")
    private Byte lastCheckResult;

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
