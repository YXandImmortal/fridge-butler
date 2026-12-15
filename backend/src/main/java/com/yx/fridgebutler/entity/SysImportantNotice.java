package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

/**
 * SysImportantNotice 实体。
 * <p>对应数据表 {@code sys_important_notice}，重要通知，保存面向用户的系统公告信息。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "sys_important_notice", indexes = {@Index(name = "idx_sys_important_notice_create_time",
        columnList = "create_time")})
public class SysImportantNotice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Size(max = 100)
    @NotNull
    @Column(name = "title", nullable = false, length = 100)
    private String title;

    @Lob
    @Column(name = "content")
    private String content;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "priority", nullable = false)
    private Byte priority;

    @NotNull
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time", nullable = false)
    private Instant createTime;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "is_deleted", nullable = false)
    private Byte isDeleted;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "status", nullable = false)
    private Byte status;

    @Column(name = "broadcast_time")
    private Instant broadcastTime;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "broadcast_count", nullable = false)
    private Integer broadcastCount;


}
