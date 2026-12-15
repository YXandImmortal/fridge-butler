package com.yx.fridgebutler.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

/**
 * SysConfig 实体。
 * <p>对应数据表 {@code sys_config}，系统配置，以键值形式保存系统级配置项。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "sys_config", uniqueConstraints = {@UniqueConstraint(name = "uk_sys_config_config_key",
        columnNames = {"config_key"})})
public class SysConfig {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Size(max = 64)
    @NotNull
    @Column(name = "config_key", nullable = false, length = 64)
    private String configKey;

    @Lob
    @Column(name = "config_value")
    private String configValue;

    @Size(max = 255)
    @Column(name = "description")
    private String description;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;


}
