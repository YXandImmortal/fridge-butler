package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

/**
 * SysActivationKey 实体。
 * <p>对应数据表 {@code sys_activation_key}，系统激活密钥，记录激活码、绑定用户与使用状态。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "sys_activation_key", indexes = {
        @Index(name = "idx_sys_activation_key_status",
                columnList = "status"),
        @Index(name = "idx_sys_activation_key_bound_user_id",
                columnList = "bound_user_id")}, uniqueConstraints = {@UniqueConstraint(name = "uk_sys_activation_key_key_code",
        columnNames = {"key_code"})})
public class SysActivationKey {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Size(max = 16)
    @NotNull
    @Column(name = "key_code", nullable = false, length = 16)
    private String keyCode;

    @Size(max = 16)
    @NotNull
    @ColumnDefault("'UNUSED'")
    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bound_user_id")
    private SysUser boundUser;

    @Column(name = "bound_time")
    private Instant boundTime;

    @Size(max = 255)
    @Column(name = "remark")
    private String remark;

    @NotNull
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time", nullable = false)
    private Instant createTime;

    @NotNull
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time", nullable = false)
    private Instant updateTime;




    /** 获取关联 {@code boundUser} 的 ID；关联对象为空时返回 {@code null}。 */
    @Transient
    public Long getBoundUserId() {
        return boundUser != null ? boundUser.getId() : null;
    }

    /** 按 ID 设置关联 {@code boundUser} 的引用；ID 为 {@code null} 时清空关联对象。 */
    @Transient
    public void setBoundUserId(Long boundUserId) {
        if (boundUserId == null) {
            this.boundUser = null;
        } else {
            SysUser reference = new SysUser();
            reference.setId(boundUserId);
            this.boundUser = reference;
        }
    }
}
