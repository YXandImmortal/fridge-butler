package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.AiRequestLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * AI 请求日志仓储接口。
 * <p>提供请求日志的累计统计、按起始时间统计及按上海时区自然日聚合的趋势查询。</p>
 */
@Repository
public interface AiRequestLogRepository extends JpaRepository<AiRequestLog, Long> {

    /**
     * 统计全部 AI 请求总数、成功数与失败数。
     * <p>返回单行 {@code Object[]}，列顺序为：总数、成功数、失败数。</p>
     *
     * @return 汇总结果行列表
     */
    @Query(value = """
            SELECT COUNT(*) AS total_count,
                   COALESCE(SUM(CASE WHEN status = 'SUCCESS' THEN 1 ELSE 0 END), 0) AS success_count,
                   COALESCE(SUM(CASE WHEN status = 'FAILURE' THEN 1 ELSE 0 END), 0) AS failure_count
            FROM ai_request_log
            """, nativeQuery = true)
    List<Object[]> summarizeAll();

    /**
     * 统计自指定起始时间以来的 AI 请求总数、成功数与失败数。
     * <p>返回单行 {@code Object[]}，列顺序为：总数、成功数、失败数。</p>
     *
     * @param startTime 统计起始时间（含）
     * @return 汇总结果行列表
     */
    @Query(value = """
            SELECT COUNT(*) AS total_count,
                   COALESCE(SUM(CASE WHEN status = 'SUCCESS' THEN 1 ELSE 0 END), 0) AS success_count,
                   COALESCE(SUM(CASE WHEN status = 'FAILURE' THEN 1 ELSE 0 END), 0) AS failure_count
            FROM ai_request_log
            WHERE create_time >= :startTime
            """, nativeQuery = true)
    List<Object[]> summarizeSince(@Param("startTime") Instant startTime);

    /**
     * 查询自指定起始时间以来的按日请求趋势。
     * <p>返回每行 {@code Object[]}，列顺序为：日期（按 {@code +08:00} 转换）、总数、成功数、失败数。</p>
     *
     * @param startTime 统计起始时间（含）
     * @return 按日期升序排列的趋势行列表
     */
    @Query(value = """
            SELECT DATE(CONVERT_TZ(create_time, '+00:00', '+08:00')) AS request_date,
                   COUNT(*) AS total_count,
                   COALESCE(SUM(CASE WHEN status = 'SUCCESS' THEN 1 ELSE 0 END), 0) AS success_count,
                   COALESCE(SUM(CASE WHEN status = 'FAILURE' THEN 1 ELSE 0 END), 0) AS failure_count
            FROM ai_request_log
            WHERE create_time >= :startTime
            GROUP BY DATE(CONVERT_TZ(create_time, '+00:00', '+08:00'))
            ORDER BY request_date
            """, nativeQuery = true)
    List<Object[]> findTrendSince(@Param("startTime") Instant startTime);
}
