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
 * AiChatSession 实体。
 * <p>对应数据表 {@code ai_chat_session}，AI 对话会话，记录会话归属用户、标题与最后活跃时间。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "ai_chat_session", indexes = {@Index(name = "idx_ai_chat_session_user_id_last_active_time",
        columnList = "user_id, last_active_time")}, uniqueConstraints = {@UniqueConstraint(name = "uk_ai_chat_session_session_id",
        columnNames = {"session_id"})})
public class AiChatSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Size(max = 32)
    @NotNull
    @Column(name = "session_id", nullable = false, length = 32)
    private String sessionId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private SysUser user;

    @Size(max = 100)
    @Column(name = "title", length = 100)
    private String title;

    @NotNull
    @Column(name = "last_active_time", nullable = false)
    private Instant lastActiveTime;

    @ColumnDefault("0")
    @Column(name = "is_deleted")
    private Byte isDeleted;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time")
    private Instant createTime;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;

    @OneToMany(mappedBy = "chatSession")
    private Set<AiChatMessage> aiChatMessages = new LinkedHashSet<>();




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
