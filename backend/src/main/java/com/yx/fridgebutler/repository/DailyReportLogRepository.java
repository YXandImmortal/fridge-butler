package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.SysDailyReportLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * 每日冰箱报告发送记录数据访问层。
 * <p>发送占位与结果回写都使用条件更新，保证主任务与补偿任务并发时不会重复发送。</p>
 */
@Repository
public interface DailyReportLogRepository extends JpaRepository<SysDailyReportLog, Long> {

    /**
     * 判断指定用户与业务日期是否已有发送记录。
     *
     * @param userId     用户ID
     * @param reportDate 业务日期
     * @return true 表示已存在
     */
    boolean existsByUser_IdAndReportDate(Long userId, LocalDate reportDate);

    /**
     * 占用一次发送尝试：仅当未成功、未达上限且非永久失败时把尝试次数加一。
     *
     * @param userId      用户ID
     * @param reportDate  业务日期
     * @param maxAttempts 当日尝试次数上限
     * @return 受影响行数，0 表示本次不应发送
     */
    @Modifying
    @Transactional
    @Query(value = "UPDATE sys_daily_report_log SET attempt_count = attempt_count + 1, "
            + "last_attempt_at = CURRENT_TIMESTAMP, update_time = CURRENT_TIMESTAMP "
            + "WHERE user_id = :userId AND report_date = :reportDate "
            + "AND attempt_count < :maxAttempts AND status <> 'SUCCESS' AND permanent_failure = 0",
            nativeQuery = true)
    int claimAttempt(@Param("userId") Long userId,
                     @Param("reportDate") LocalDate reportDate,
                     @Param("maxAttempts") int maxAttempts);

    /**
     * 标记发送成功。
     *
     * @param userId     用户ID
     * @param reportDate 业务日期
     */
    @Modifying
    @Transactional
    @Query(value = "UPDATE sys_daily_report_log SET status = 'SUCCESS', last_error = NULL, "
            + "update_time = CURRENT_TIMESTAMP WHERE user_id = :userId AND report_date = :reportDate",
            nativeQuery = true)
    void markSuccess(@Param("userId") Long userId, @Param("reportDate") LocalDate reportDate);

    /**
     * 标记为不可重试的失败（收件人无效），当天不再重试。
     *
     * @param userId     用户ID
     * @param reportDate 业务日期
     * @param lastError  失败原因摘要
     */
    @Modifying
    @Transactional
    @Query(value = "UPDATE sys_daily_report_log SET status = 'FAILED', permanent_failure = 1, "
            + "last_error = :lastError, update_time = CURRENT_TIMESTAMP "
            + "WHERE user_id = :userId AND report_date = :reportDate",
            nativeQuery = true)
    void markPermanentFailure(@Param("userId") Long userId,
                              @Param("reportDate") LocalDate reportDate,
                              @Param("lastError") String lastError);

    /**
     * 标记为可重试的失败，留待补偿任务继续尝试。
     *
     * @param userId     用户ID
     * @param reportDate 业务日期
     * @param lastError  失败原因摘要
     */
    @Modifying
    @Transactional
    @Query(value = "UPDATE sys_daily_report_log SET status = 'FAILED', last_error = :lastError, "
            + "update_time = CURRENT_TIMESTAMP WHERE user_id = :userId AND report_date = :reportDate",
            nativeQuery = true)
    void markFailure(@Param("userId") Long userId,
                     @Param("reportDate") LocalDate reportDate,
                     @Param("lastError") String lastError);

    /**
     * 查询指定业务日期可继续重试的发送记录。
     *
     * @param reportDate  业务日期
     * @param maxAttempts 当日尝试次数上限
     * @return 可重试的记录列表
     */
    @Query(value = "SELECT * FROM sys_daily_report_log WHERE report_date = :reportDate "
            + "AND status <> 'SUCCESS' AND attempt_count < :maxAttempts AND permanent_failure = 0",
            nativeQuery = true)
    List<SysDailyReportLog> findRetryCandidates(@Param("reportDate") LocalDate reportDate,
                                                @Param("maxAttempts") int maxAttempts);

    /**
     * 统计指定用户在日期区间内出现收件人无效失败的天数。
     *
     * @param userId    用户ID
     * @param startDate 起始日期（含）
     * @param endDate   结束日期（含）
     * @return 失败天数
     */
    @Query(value = "SELECT COUNT(DISTINCT report_date) FROM sys_daily_report_log "
            + "WHERE user_id = :userId AND permanent_failure = 1 "
            + "AND report_date BETWEEN :startDate AND :endDate",
            nativeQuery = true)
    long countPermanentFailureDays(@Param("userId") Long userId,
                                   @Param("startDate") LocalDate startDate,
                                   @Param("endDate") LocalDate endDate);
}
