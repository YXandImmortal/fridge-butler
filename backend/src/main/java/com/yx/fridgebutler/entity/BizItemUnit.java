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
@Table(name = "biz_item_unit", indexes = {
        @Index(name = "idx_biz_item_unit_unit_type_id",
                columnList = "unit_type_id"),
        @Index(name = "idx_biz_item_unit_owner_id",
                columnList = "owner_id")})
public class BizItemUnit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Size(max = 20)
    @NotNull
    @Column(name = "unit_name", nullable = false, length = 20)
    private String unitName;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_type_id", nullable = false)
    private BizUnitType unitType;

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

    @OneToMany(mappedBy = "itemUnit")
    private Set<BizFridgeItem> bizFridgeItems = new LinkedHashSet<>();

    @OneToMany(mappedBy = "itemUnit")
    private Set<BizItemAddRecord> bizItemAddRecords = new LinkedHashSet<>();

    @OneToMany(mappedBy = "itemUnit")
    private Set<BizItemTakeOutRecord> bizItemTakeOutRecords = new LinkedHashSet<>();

    @OneToMany(mappedBy = "itemUnit")
    private Set<BizPurchasePlanItem> bizPurchasePlanItems = new LinkedHashSet<>();

    @OneToMany(mappedBy = "itemUnit")
    private Set<BizPurchasePlanTemplateItem> bizPurchasePlanTemplateItems = new LinkedHashSet<>();




    @Transient
    public Long getUnitTypeId() {
        return unitType != null ? unitType.getId() : null;
    }

    @Transient
    public void setUnitTypeId(Long unitTypeId) {
        if (unitTypeId == null) {
            this.unitType = null;
        } else {
            BizUnitType reference = new BizUnitType();
            reference.setId(unitTypeId);
            this.unitType = reference;
        }
    }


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
