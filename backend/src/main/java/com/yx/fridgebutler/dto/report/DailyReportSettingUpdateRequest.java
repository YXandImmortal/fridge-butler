package com.yx.fridgebutler.dto.report;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 每日冰箱报告设置更新请求 DTO。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DailyReportSettingUpdateRequest {

    /** 是否开启每日冰箱报告邮件推送。 */
    @NotNull(message = "需要指定是否开启每日冰箱报告")
    private Boolean enabled;
}
