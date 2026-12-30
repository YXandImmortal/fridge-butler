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
 * SysUser 实体。
 * <p>对应数据表 {@code sys_user}，系统用户，保存账号、密码、角色、邮箱及激活状态等信息。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "sys_user", indexes = {@Index(name = "idx_sys_user_role_id",
        columnList = "role_id")}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_sys_user_username",
                columnNames = {"username"}),
        @UniqueConstraint(name = "uk_sys_user_mobile",
                columnNames = {"mobile"}),
        @UniqueConstraint(name = "uk_sys_user_email",
                columnNames = {"email"})})
public class SysUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Size(max = 50)
    @NotNull
    @Column(name = "username", nullable = false, length = 50)
    private String username;

    @Size(max = 60)
    @NotNull
    @Column(name = "password", nullable = false, length = 60)
    private String password;

    @Size(max = 11)
    @Column(name = "mobile", length = 11)
    private String mobile;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id", nullable = false)
    private SysRole role;

    @Size(max = 20)
    @NotNull
    @ColumnDefault("'bot'")
    @Column(name = "avatar", nullable = false, length = 20)
    private String avatar;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "guide_completed", nullable = false)
    private Boolean guideCompleted;

    @NotNull
    @ColumnDefault("1")
    @Column(name = "is_activated", nullable = false)
    private Boolean isActivated;

    @NotNull
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time", nullable = false)
    private Instant createTime;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;

    @ColumnDefault("0")
    @Column(name = "is_deleted")
    private Boolean isDeleted;

    @Column(name = "last_login_time")
    private Instant lastLoginTime;

    @Column(name = "password_updated_at")
    private Instant passwordUpdatedAt;

    @Size(max = 100)
    @Column(name = "email", length = 100)
    private String email;

    @OneToMany(mappedBy = "user")
    private Set<AiChatSession> aiChatSessions = new LinkedHashSet<>();

    @OneToMany(mappedBy = "user")
    private Set<BizDailyFreshnessSnapshot> bizDailyFreshnessSnapshots = new LinkedHashSet<>();

    @OneToMany(mappedBy = "owner")
    private Set<BizFridge> bizFridges = new LinkedHashSet<>();

    @OneToMany(mappedBy = "operator")
    private Set<BizFridgeItem> bizFridgeItems = new LinkedHashSet<>();

    @OneToMany(mappedBy = "operator")
    private Set<BizItemAddRecord> bizItemAddRecords = new LinkedHashSet<>();

    @OneToMany(mappedBy = "owner")
    private Set<BizItemCategory> bizItemCategories = new LinkedHashSet<>();

    @OneToMany(mappedBy = "operator")
    private Set<BizItemChangeRecord> bizItemChangeRecords = new LinkedHashSet<>();

    @OneToMany(mappedBy = "operator")
    private Set<BizItemTakeOutRecord> bizItemTakeOutRecords = new LinkedHashSet<>();

    @OneToMany(mappedBy = "owner")
    private Set<BizItemUnit> bizItemUnits = new LinkedHashSet<>();

    @OneToMany(mappedBy = "user")
    private Set<BizMonthlyReport> bizMonthlyReports = new LinkedHashSet<>();

    @OneToMany(mappedBy = "user")
    private Set<BizPurchasePlan> bizPurchasePlans = new LinkedHashSet<>();

    @OneToMany(mappedBy = "user")
    private Set<BizPurchasePlanTemplate> bizPurchasePlanTemplates = new LinkedHashSet<>();

    @OneToMany(mappedBy = "owner")
    private Set<BizUnitType> bizUnitTypes = new LinkedHashSet<>();

    @OneToOne(mappedBy = "user")
    private BizUserAchievementSetting bizUserAchievementSetting;

    @OneToMany(mappedBy = "user")
    private Set<BizUserActionCounter> bizUserActionCounters = new LinkedHashSet<>();

    @OneToMany(mappedBy = "user")
    private Set<BizUserBadge> bizUserBadges = new LinkedHashSet<>();

    @OneToOne(mappedBy = "user")
    private BizUserExp bizUserExp;

    @OneToMany(mappedBy = "user")
    private Set<BizUserExpLog> bizUserExpLogs = new LinkedHashSet<>();

    @OneToOne(mappedBy = "user")
    private BizUserStreak bizUserStreak;

    @OneToMany(mappedBy = "boundUser")
    private Set<SysActivationKey> sysActivationKeys = new LinkedHashSet<>();

    @OneToMany(mappedBy = "user")
    private Set<SysNotification> sysNotifications = new LinkedHashSet<>();

    @OneToMany(mappedBy = "user")
    private Set<SysOperLog> sysOperLogs = new LinkedHashSet<>();

    @OneToMany(mappedBy = "user")
    private Set<SysUserWechat> sysUserWechats = new LinkedHashSet<>();

    @OneToOne(mappedBy = "user")
    private BizDailyReportSetting bizDailyReportSetting;

    @OneToMany(mappedBy = "user")
    private Set<SysDailyReportLog> sysDailyReportLogs = new LinkedHashSet<>();




    /** 获取关联 {@code role} 的 ID；关联对象为空时返回 {@code null}。 */
    @Transient
    public Long getRoleId() {
        return role != null ? role.getId() : null;
    }

    /** 按 ID 设置关联 {@code role} 的引用；ID 为 {@code null} 时清空关联对象。 */
    @Transient
    public void setRoleId(Long roleId) {
        if (roleId == null) {
            this.role = null;
        } else {
            SysRole reference = new SysRole();
            reference.setId(roleId);
            this.role = reference;
        }
    }
}
