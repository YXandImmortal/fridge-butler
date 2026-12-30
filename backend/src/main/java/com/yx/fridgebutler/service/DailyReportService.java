package com.yx.fridgebutler.service;

import com.yx.fridgebutler.entity.SysUser;

import java.time.LocalDate;

/**
 * 每日冰箱报告服务接口。
 * <p>负责筛选候选用户、组装报告内容、渲染模板并发送邮件，同时通过发送记录保证
 * 每个用户每天最多尝试三次发送。</p>
 */
public interface DailyReportService {

    /**
     * 为所有符合条件的用户发送指定业务日期的报告。
     *
     * @param reportDate 业务日期（Asia/Shanghai）
     * @return 成功发送的用户数
     */
    int dispatchDailyReports(LocalDate reportDate);

    /**
     * 重试指定业务日期尚未成功且未达上限的发送记录。
     *
     * @param reportDate 业务日期（Asia/Shanghai）
     * @return 本次重试成功发送的用户数
     */
    int retryDailyReports(LocalDate reportDate);

    /**
     * 尝试为单个用户发送指定业务日期的报告。
     * <p>筛选不通过（无邮箱、已关闭、缺少昨日快照、无有效食材）时直接跳过且不占用尝试次数；
     * 占用尝试次数后发送失败会记入发送记录，由补偿任务继续重试。</p>
     *
     * @param user       用户
     * @param reportDate 业务日期
     * @return 是否发送成功
     */
    boolean trySendDailyReport(SysUser user, LocalDate reportDate);
}
