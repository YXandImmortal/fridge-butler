package com.yx.fridgebutler.entity;

import com.yx.fridgebutler.enums.DailyTipType;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;
import java.time.LocalDate;

/**
 * SysDailyTip 实体。
 * <p>对应数据表 {@code sys_daily_tip}，每日小贴士，保存每日生成的贴士内容与日期。</p>
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "sys_daily_tip", uniqueConstraints = {@UniqueConstraint(name = "uk_sys_daily_tip_tip_date",
        columnNames = {"tip_date"})})
public class SysDailyTip {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @Column(name = "tip_type", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private DailyTipType tipType;

    @Size(max = 10)
    @NotNull
    @Column(name = "emoji", nullable = false, length = 10)
    private String emoji;

    @Size(max = 20)
    @NotNull
    @Column(name = "title", nullable = false, length = 20)
    private String title;

    @NotNull
    @Lob
    @Column(name = "content", nullable = false)
    private String content;

    @NotNull
    @Column(name = "tip_date", nullable = false)
    private LocalDate tipDate;

    @Lob
    @Column(name = "answer")
    private String answer;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "create_time")
    private Instant createTime;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "update_time")
    private Instant updateTime;


}
