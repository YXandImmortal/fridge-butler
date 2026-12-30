package com.yx.fridgebutler.enums;

/**
 * 每日冰箱报告邮件发送状态枚举。
 * <p>对应 {@code sys_daily_report_log.status} 字段。</p>
 */
public enum DailyReportSendStatus {

    /** 已占位但尚未得到发送结果。 */
    PENDING,

    /** 发送成功。 */
    SUCCESS,

    /** 发送失败，是否可重试取决于 {@code permanent_failure}。 */
    FAILED
}
