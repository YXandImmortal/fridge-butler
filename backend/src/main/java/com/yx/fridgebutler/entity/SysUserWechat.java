package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.time.Instant;

/**
 * SysUserWechat 实体。
 * <p>对应数据表 {@code sys_user_wechat}，保存系统用户与微信小程序 openid 的绑定关系。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "sys_user_wechat", uniqueConstraints = {
        @UniqueConstraint(name = "uk_sys_user_wechat_app_id_openid", columnNames = {"app_id", "openid"}),
        @UniqueConstraint(name = "uk_sys_user_wechat_app_id_user_id", columnNames = {"app_id", "user_id"})
}, indexes = {
        @Index(name = "idx_sys_user_wechat_user_id", columnList = "user_id"),
        @Index(name = "idx_sys_user_wechat_unionid", columnList = "unionid")
})
public class SysUserWechat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private SysUser user;

    @Size(max = 64)
    @NotNull
    @Column(name = "app_id", nullable = false, length = 64)
    private String appId;

    @Size(max = 64)
    @NotNull
    @Column(name = "openid", nullable = false, length = 64)
    private String openid;

    @Size(max = 64)
    @Column(name = "unionid", length = 64)
    private String unionid;

    @Size(max = 64)
    @Column(name = "nickname", length = 64)
    private String nickname;

    @Size(max = 512)
    @Column(name = "avatar_url", length = 512)
    private String avatarUrl;

    @NotNull
    @Column(name = "create_time", nullable = false)
    private Instant createTime;

    @Column(name = "update_time")
    private Instant updateTime;

    @Column(name = "last_login_time")
    private Instant lastLoginTime;

    /** 获取关联 user 的 ID；关联对象为空时返回 null。 */
    @Transient
    public Long getUserId() {
        return user != null ? user.getId() : null;
    }

    /** 按 ID 设置关联 user 引用。 */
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
