package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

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




    @Transient
    public Long getBoundUserId() {
        return boundUser != null ? boundUser.getId() : null;
    }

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
