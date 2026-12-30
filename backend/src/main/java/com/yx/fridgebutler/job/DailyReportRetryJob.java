package com.yx.fridgebutler.job;

import com.yx.fridgebutler.service.DailyReportService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 每日冰箱报告邮件补偿重试定时任务。
 * <p>默认每 30 分钟执行一次，只处理当天尚未成功、未达三次上限且非永久失败的记录。</p>
 */
@Slf4j
@Component
public class DailyReportRetryJob {

    /** 上海时区。 */
    private static final ZoneId ZONE_ID_SHANGHAI = ZoneId.of("Asia/Shanghai");

    @Autowired
    private DailyReportService dailyReportService;

    /**
     * 重试当天尚未成功的每日冰箱报告发送。
     */
    @Scheduled(cron = "${job.daily-report-retry-cron:0 */30 * * * ?}", zone = "Asia/Shanghai")
    public void retryDailyReports() {
        LocalDate reportDate = LocalDate.now(ZONE_ID_SHANGHAI);
        int sent = dailyReportService.retryDailyReports(reportDate);
        if (sent > 0) {
            log.info("定时任务完成：每日冰箱报告补偿重试，业务日期：{}，本次成功发送：{}", reportDate, sent);
        }
    }
}
