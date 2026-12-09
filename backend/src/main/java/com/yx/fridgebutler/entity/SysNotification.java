package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "sys_notification", indexes = {
        @Index(name = "idx_sys_notification_user_id_item_id_type_status_is_deleted",
                columnList = "user_id, item_id, type, status, is_deleted"),
        @Index(name = "idx_sys_notification_user_id_type_status_is_deleted",
                columnList = "user_id, type, status, is_deleted"),
        @Index(name = "idx_sys_notification_user_id_status_is_deleted",
                columnList = "user_id, status, is_deleted"),
        @Index(name = "idx_sys_notification_user_id_is_deleted_create_time",
                columnList = "user_id, is_deleted, create_time"),
        @Index(name = "idx_sys_notification_fridge_id_type_status_is_deleted",
                columnList = "fridge_id, type, status, is_deleted"),
        @Index(name = "idx_sys_notification_item_id",
                columnList = "item_id")})
public class SysNotification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private SysUser user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fridge_id")
    private BizFridge fridge;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id")
    private BizFridgeItem item;

    @Size(max = 100)
    @NotNull
    @Column(name = "title", nullable = false, length = 100)
    private String title;

    @Lob
    @Column(name = "content")
    private String content;

    @Size(max = 30)
    @NotNull
    @Column(name = "type", nullable = false, length = 30)
    private String type;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "priority", nullable = false)
    private Byte priority;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "status", nullable = false)
    private Byte status;

    @Size(max = 30)
    @Column(name = "action_type", length = 30)
    private String actionType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "action_payload")
    private Map<String, Object> actionPayload;

    @NotNull
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time", nullable = false)
    private Instant createTime;

    @Column(name = "read_time")
    private Instant readTime;

    @NotNull
    @ColumnDefault("0")
    @Column(name = "is_deleted", nullable = false)
    private Byte isDeleted;




    @Transient
    public Long getUserId() {
        return user != null ? user.getId() : null;
    }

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


    @Transient
    public Long getFridgeId() {
        return fridge != null ? fridge.getId() : null;
    }

    @Transient
    public void setFridgeId(Long fridgeId) {
        if (fridgeId == null) {
            this.fridge = null;
        } else {
            BizFridge reference = new BizFridge();
            reference.setId(fridgeId);
            this.fridge = reference;
        }
    }


    @Transient
    public Long getItemId() {
        return item != null ? item.getId() : null;
    }

    @Transient
    public void setItemId(Long itemId) {
        if (itemId == null) {
            this.item = null;
        } else {
            BizFridgeItem reference = new BizFridgeItem();
            reference.setId(itemId);
            this.item = reference;
        }
    }
}
