package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

/**
 * BizUserAchievementSetting 实体。
 * <p>对应数据表 {@code biz_user_achievement_setting}，用户成就设置，保存用户个性化成就展示配置。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "biz_user_achievement_setting", uniqueConstraints = {@UniqueConstraint(name = "uk_biz_user_achievement_setting_user_id",
        columnNames = {"user_id"})})
public class BizUserAchievementSetting {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private SysUser user;

    /** 是否开启极简模式：1=仅保留个人信息卡片并隐藏成就相关内容，0=正常显示 */
    @ColumnDefault("0")
    @Column(name = "panel_hidden")
    private Byte panelHidden;

    @ColumnDefault("1")
    @Column(name = "auto_streak_protect")
    private Byte autoStreakProtect;

    @ColumnDefault("1")
    @Column(name = "streak_protect_notify")
    private Byte streakProtectNotify;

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
