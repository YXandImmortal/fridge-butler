package com.yx.fridgebutler.entity;

import com.yx.fridgebutler.enums.AiProvider;
import com.yx.fridgebutler.enums.AiRequestStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.time.Instant;

/**
 * AiRequestLog 实体。
 * <p>对应数据表 {@code ai_request_log}，AI 请求日志，记录每次模型调用的厂商、模型、状态与时间。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "ai_request_log", indexes = {
        @Index(name = "idx_ai_request_log_status_create_time",
                columnList = "status, create_time"),
        @Index(name = "idx_ai_request_log_create_time",
                columnList = "create_time")})
public class AiRequestLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @Column(name = "provider", nullable = false, length = 32)
    @Enumerated(EnumType.STRING)
    private AiProvider provider;

    @Size(max = 128)
    @NotNull
    @Column(name = "model", nullable = false, length = 128)
    private String model;

    @NotNull
    @Column(name = "status", nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private AiRequestStatus status;

    @NotNull
    @Column(name = "create_time", nullable = false)
    private Instant createTime;


}
