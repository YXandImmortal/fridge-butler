package com.yx.fridgebutler.vo.report;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 每日冰箱报告设置 VO。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DailyReportSettingVO {

    /** 是否开启每日冰箱报告邮件推送。 */
    private Boolean enabled;
}
