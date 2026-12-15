package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * BizMonthlyReport 实体。
 * <p>对应数据表 {@code biz_monthly_report}，月度报告，按用户与年月保存月度统计报告。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_monthly_report", uniqueConstraints = {@UniqueConstraint(name = "uk_biz_monthly_report_user_id_year_month",
        columnNames = {
                "user_id",
                "`year_month`"})})
public class BizMonthlyReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private SysUser user;

    @Size(max = 7)
    @NotNull
    @Column(name = "`year_month`", nullable = false, length = 7)
    private String yearMonth;

    @ColumnDefault("0")
    @Column(name = "avg_score")
    private Integer avgScore;

    @ColumnDefault("0")
    @Column(name = "max_score")
    private Integer maxScore;

    @ColumnDefault("0")
    @Column(name = "min_score")
    private Integer minScore;

    @ColumnDefault("0")
    @Column(name = "expired_count")
    private Integer expiredCount;

    @ColumnDefault("0")
    @Column(name = "expiring_count")
    private Integer expiringCount;

    @ColumnDefault("0.00")
    @Column(name = "wasted_amount", precision = 10, scale = 2)
    private BigDecimal wastedAmount;

    @ColumnDefault("0.00")
    @Column(name = "saved_kg", precision = 10, scale = 2)
    private BigDecimal savedKg;

    @ColumnDefault("0.00")
    @Column(name = "co2_saved", precision = 10, scale = 2)
    private BigDecimal co2Saved;

    @ColumnDefault("0.00")
    @Column(name = "water_saved", precision = 10, scale = 2)
    private BigDecimal waterSaved;

    @ColumnDefault("0")
    @Column(name = "items_added")
    private Integer itemsAdded;

    @ColumnDefault("0")
    @Column(name = "items_taken_out")
    private Integer itemsTakenOut;

    @ColumnDefault("0")
    @Column(name = "new_badges")
    private Integer newBadges;

    @ColumnDefault("1")
    @Column(name = "level_start")
    private Integer levelStart;

    @ColumnDefault("1")
    @Column(name = "level_end")
    private Integer levelEnd;

    @ColumnDefault("0")
    @Column(name = "streak_max")
    private Integer streakMax;

    @Column(name = "viewed_at")
    private Instant viewedAt;

    @ColumnDefault("CURRENT_TIMESTAMP(3)")
    @Column(name = "generated_at")
    private Instant generatedAt;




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
