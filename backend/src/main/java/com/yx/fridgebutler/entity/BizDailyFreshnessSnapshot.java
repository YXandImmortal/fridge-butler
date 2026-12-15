package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * BizDailyFreshnessSnapshot 实体。
 * <p>对应数据表 {@code biz_daily_freshness_snapshot}，每日食材新鲜度快照，按用户与日期保存新鲜度汇总数据。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_daily_freshness_snapshot", uniqueConstraints = {@UniqueConstraint(name = "uk_biz_daily_freshness_snapshot_user_id_snapshot_date",
        columnNames = {
                "user_id",
                "snapshot_date"})})
public class BizDailyFreshnessSnapshot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private SysUser user;

    @NotNull
    @Column(name = "snapshot_date", nullable = false)
    private LocalDate snapshotDate;

    @Column(name = "freshness_score")
    private Integer freshnessScore;

    @Size(max = 1)
    @Column(name = "score_grade", length = 1)
    private String scoreGrade;

    @ColumnDefault("0")
    @Column(name = "has_expired")
    private Byte hasExpired;

    @ColumnDefault("0")
    @Column(name = "item_count")
    private Integer itemCount;

    @ColumnDefault("0")
    @Column(name = "expired_count")
    private Integer expiredCount;

    @ColumnDefault("0")
    @Column(name = "expiring_3d_count")
    private Integer expiring3dCount;

    @ColumnDefault("0")
    @Column(name = "fridge_count")
    private Integer fridgeCount;

    @Column(name = "capacity_rate_avg", precision = 5, scale = 2)
    private BigDecimal capacityRateAvg;

    @ColumnDefault("CURRENT_TIMESTAMP(3)")
    @Column(name = "created_at")
    private Instant createdAt;

    @NotNull
    @ColumnDefault("0.00")
    @Column(name = "freshness_score_freshness", nullable = false, precision = 5, scale = 2)
    private BigDecimal freshnessScoreFreshness;

    @NotNull
    @ColumnDefault("0.00")
    @Column(name = "freshness_score_turnover", nullable = false, precision = 5, scale = 2)
    private BigDecimal freshnessScoreTurnover;

    @NotNull
    @ColumnDefault("0.00")
    @Column(name = "freshness_score_expired", nullable = false, precision = 5, scale = 2)
    private BigDecimal freshnessScoreExpired;

    @NotNull
    @ColumnDefault("0.00")
    @Column(name = "freshness_score_capacity", nullable = false, precision = 5, scale = 2)
    private BigDecimal freshnessScoreCapacity;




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
