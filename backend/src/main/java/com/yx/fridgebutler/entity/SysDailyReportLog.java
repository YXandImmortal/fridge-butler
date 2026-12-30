package com.yx.fridgebutler.entity;

import com.yx.fridgebutler.enums.DailyReportSendStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;
import java.time.LocalDate;

/**
 * SysDailyReportLog 实体。
 * <p>对应数据表 {@code sys_daily_report_log}，记录每日冰箱报告邮件的发送尝试次数与结果，
 * 用于保证每个用户每天最多尝试三次发送，并避免主任务与补偿任务重复发送。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "sys_daily_report_log",
        uniqueConstraints = {@UniqueConstraint(
                name = "uk_sys_daily_report_log_user_id_report_date",
                columnNames = {"user_id", "report_date"})},
        indexes = {@Index(
                name = "idx_sys_daily_report_log_report_date_status",
                columnList = "report_date, status")})
public class SysDailyReportLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private SysUser user;

    /** 报告业务日期（Asia/Shanghai）。 */
    @NotNull
    @Column(name = "report_date", nullable = false)
    private LocalDate reportDate;

    /** 当日已尝试发送次数，上限 3。 */
    @NotNull
    @ColumnDefault("0")
    @Column(name = "attempt_count", nullable = false)
    private Byte attemptCount;

    @NotNull
    @Enumerated(EnumType.STRING)
    @ColumnDefault("'PENDING'")
    @Column(name = "status", nullable = false, length = 16)
    private DailyReportSendStatus status;

    /** 是否为不可重试的失败（收件人无效）：1=是，0=否。 */
    @NotNull
    @ColumnDefault("0")
    @Column(name = "permanent_failure", nullable = false)
    private Byte permanentFailure;

    @Size(max = 255)
    @Column(name = "last_error")
    private String lastError;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @NotNull
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time", nullable = false)
    private Instant createTime;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;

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
