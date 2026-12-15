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
 * SysRole 实体。
 * <p>对应数据表 {@code sys_role}，系统角色，定义角色编码、名称与权限标识。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "sys_role", uniqueConstraints = {@UniqueConstraint(name = "uk_sys_role_role_code",
        columnNames = {"role_code"})})
public class SysRole {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Size(max = 20)
    @NotNull
    @Column(name = "role_name", nullable = false, length = 20)
    private String roleName;

    @Size(max = 20)
    @NotNull
    @Column(name = "role_code", nullable = false, length = 20)
    private String roleCode;

    @Size(max = 255)
    @ColumnDefault("''")
    @Column(name = "remark")
    private String remark;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;

    @ColumnDefault("0")
    @Column(name = "is_deleted")
    private Boolean isDeleted;

    @OneToMany(mappedBy = "role")
    private Set<SysUser> sysUsers = new LinkedHashSet<>();


}
