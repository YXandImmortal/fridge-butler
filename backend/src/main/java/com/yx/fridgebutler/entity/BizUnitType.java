package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_unit_type", indexes = {@Index(name = "idx_biz_unit_type_owner_id",
        columnList = "owner_id")})
public class BizUnitType {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Size(max = 20)
    @NotNull
    @Column(name = "unit_type_name", nullable = false, length = 20)
    private String unitTypeName;

    @NotNull
    @ColumnDefault("1")
    @Column(name = "is_system_default", nullable = false)
    private Boolean isSystemDefault;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private SysUser owner;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time")
    private Instant createTime;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;

    @ColumnDefault("0")
    @Column(name = "is_deleted")
    private Boolean isDeleted;

    @OneToMany(mappedBy = "unitType")
    private Set<BizItemUnit> bizItemUnits = new LinkedHashSet<>();




    @Transient
    public Long getOwnerId() {
        return owner != null ? owner.getId() : null;
    }

    @Transient
    public void setOwnerId(Long ownerId) {
        if (ownerId == null) {
            this.owner = null;
        } else {
            SysUser reference = new SysUser();
            reference.setId(ownerId);
            this.owner = reference;
        }
    }
}
