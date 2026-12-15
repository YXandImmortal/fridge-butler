package com.yx.fridgebutler.service;

import com.yx.fridgebutler.enums.AiProvider;
import com.yx.fridgebutler.enums.AiRequestStatus;
import com.yx.fridgebutler.vo.admin.AiUsageStatsVO;

import java.time.Instant;

/**
 * AI 请求统计服务。
 * <p>记录 AI 模型调用结果，并汇总指定时间窗口内的调用用量统计。</p>
 */
public interface AiRequestStatsService {

    /**
     * 记录一次 AI 请求的结果。
     *
     * @param provider    模型厂商
     * @param model       模型名称
     * @param status      请求结果状态
     * @param requestTime 请求发起时间
     */
    void record(AiProvider provider, String model, AiRequestStatus status, Instant requestTime);

    /**
     * 查询最近若干天内的 AI 调用用量统计。
     *
     * @param days 统计天数窗口（支持 7 或 30）
     * @return 用量统计视图
     */
    AiUsageStatsVO getUsage(Integer days);
}
