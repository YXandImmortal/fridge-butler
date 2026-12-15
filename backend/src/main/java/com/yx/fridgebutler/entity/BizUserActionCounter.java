package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;
import java.time.LocalDate;

/**
 * BizUserActionCounter 实体。
 * <p>对应数据表 {@code biz_user_action_counter}，用户行为计数器，按用户、行为类型与日期累计次数。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_user_action_counter", uniqueConstraints = {@UniqueConstraint(name = "uk_biz_user_action_counter_user_id_counter_type_count_date",
        columnNames = {
                "user_id",
                "counter_type",
                "count_date"})})
public class BizUserActionCounter {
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
    @Column(name = "counter_type", nullable = false, length = 50)
    private String counterType;

    @ColumnDefault("0")
    @Column(name = "count_value")
    private Integer countValue;

    @Column(name = "count_date")
    private LocalDate countDate;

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
