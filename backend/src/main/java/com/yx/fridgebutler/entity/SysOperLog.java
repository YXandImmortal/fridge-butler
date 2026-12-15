package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

/**
 * SysOperLog 实体。
 * <p>对应数据表 {@code sys_oper_log}，系统操作日志，记录后台操作及请求信息。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "sys_oper_log", indexes = {@Index(name = "idx_sys_oper_log_user_id",
        columnList = "user_id")})
public class SysOperLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Size(max = 64)
    @Column(name = "trace_id", length = 64)
    private String traceId;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JoinColumn(name = "user_id")
    private SysUser user;

    @Size(max = 64)
    @Column(name = "username", length = 64)
    private String username;

    @Size(max = 10)
    @Column(name = "method", length = 10)
    private String method;

    @Size(max = 512)
    @Column(name = "uri", length = 512)
    private String uri;

    @Size(max = 128)
    @Column(name = "ip", length = 128)
    private String ip;

    @Lob
    @Column(name = "params")
    private String params;

    @Column(name = "status_code")
    private Integer statusCode;

    @Column(name = "duration_ms")
    private Integer durationMs;

    @Lob
    @Column(name = "error_msg")
    private String errorMsg;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time")
    private Instant createTime;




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
