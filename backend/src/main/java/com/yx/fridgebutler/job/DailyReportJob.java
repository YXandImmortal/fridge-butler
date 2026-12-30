package com.yx.fridgebutler.job;

import com.yx.fridgebutler.service.DailyReportService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 每日冰箱报告邮件发送定时任务。
 * <p>默认每天 10:00（Asia/Shanghai）执行，只读取已生成的保鲜快照，不触发评分计算。</p>
 */
@Slf4j
@Component
public class DailyReportJob {

    /** 上海时区。 */
    private static final ZoneId ZONE_ID_SHANGHAI = ZoneId.of("Asia/Shanghai");

    @Autowired
    private DailyReportService dailyReportService;

    /**
     * 每天 10:00（Asia/Shanghai）为符合条件的用户发送当日冰箱报告。
     */
    @Scheduled(cron = "${job.daily-report-cron:0 0 10 * * ?}", zone = "Asia/Shanghai")
    public void sendDailyReports() {
        long startTime = System.currentTimeMillis();
        LocalDate reportDate = LocalDate.now(ZONE_ID_SHANGHAI);
        log.info("定时任务开始：每日冰箱报告邮件发送，业务日期：{}", reportDate);
        int sent = dailyReportService.dispatchDailyReports(reportDate);
        log.info("定时任务完成：每日冰箱报告邮件发送，业务日期：{}，成功发送：{}，耗时{}ms",
                reportDate, sent, System.currentTimeMillis() - startTime);
    }
}
