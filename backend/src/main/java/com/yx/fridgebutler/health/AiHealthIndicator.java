package com.yx.fridgebutler.health;

import com.yx.fridgebutler.enums.AiScene;
import com.yx.fridgebutler.repository.AiRequestLogRepository;
import com.yx.fridgebutler.service.AdminSystemService;
import com.yx.fridgebutler.service.AiConfigService;
import com.yx.fridgebutler.vo.admin.AiConfigVO;
import com.yx.fridgebutler.vo.admin.SystemConfigVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 服务健康检查。
 * <p>仅检查功能开关、配置完整性以及近期 AI 请求日志成功率，不主动调用外部模型。</p>
 */
@Slf4j
@Component("aiHealthIndicator")
public class AiHealthIndicator implements HealthIndicator {

    private final AdminSystemService adminSystemService;
    private final AiConfigService aiConfigService;
    private final AiRequestLogRepository aiRequestLogRepository;
    private final long windowHours;
    private final long minimumSamples;
    private final double successRateWarnPercent;
    private final double successRateCriticalPercent;

    public AiHealthIndicator(AdminSystemService adminSystemService,
                             AiConfigService aiConfigService,
                             AiRequestLogRepository aiRequestLogRepository,
                             @Value("${health.ai.window-hours:24}") long windowHours,
                             @Value("${health.ai.minimum-samples:5}") long minimumSamples,
                             @Value("${health.ai.success-rate-warn-percent:90}") double successRateWarnPercent,
                             @Value("${health.ai.success-rate-critical-percent:70}") double successRateCriticalPercent) {
        this.adminSystemService = adminSystemService;
        this.aiConfigService = aiConfigService;
        this.aiRequestLogRepository = aiRequestLogRepository;
        this.windowHours = windowHours;
        this.minimumSamples = minimumSamples;
        this.successRateWarnPercent = successRateWarnPercent;
        this.successRateCriticalPercent = successRateCriticalPercent;
    }

    @Override
    public Health health() {
        try {
            SystemConfigVO systemConfig = adminSystemService.getSystemConfig();
            if (systemConfig == null || !Boolean.TRUE.equals(systemConfig.getAiChatOpen())) {
                return HealthCheckSupport.up(HealthCheckSupport.DISABLED, "AI 助手功能已关闭",
                        Map.of("configured", false));
            }
            AiConfigVO aiConfig = aiConfigService.getConfig(AiScene.CHAT);
            boolean configured = aiConfig != null && aiConfig.isHasApiKey()
                    && aiConfig.getModel() != null && !aiConfig.getModel().isBlank();
            if (!configured) {
                return HealthCheckSupport.up(HealthCheckSupport.DISABLED, "AI 服务尚未配置可用模型或密钥",
                        Map.of("configured", false));
            }

            Instant start = Instant.now().minus(windowHours, ChronoUnit.HOURS);
            List<Object[]> rows = aiRequestLogRepository.summarizeSince(start);
            long total = 0L;
            long success = 0L;
            long failure = 0L;
            if (rows != null && !rows.isEmpty() && rows.getFirst() != null) {
                Object[] row = rows.getFirst();
                total = toLong(row.length > 0 ? row[0] : null);
                success = toLong(row.length > 1 ? row[1] : null);
                failure = toLong(row.length > 2 ? row[2] : null);
            }
            double successRate = total > 0L ? HealthCheckSupport.round1(success * 100.0 / total) : 0.0;
            Map<String, Object> metrics = new LinkedHashMap<>();
            metrics.put("configured", true);
            metrics.put("provider", aiConfig.getProvider() != null ? aiConfig.getProvider().name() : "");
            metrics.put("model", aiConfig.getModel() != null ? aiConfig.getModel() : "");
            metrics.put("sampleCount", total);
            metrics.put("successCount", success);
            metrics.put("failureCount", failure);
            metrics.put("successRatePercent", successRate);
            metrics.put("windowHours", windowHours);
            if (total < minimumSamples) {
                return HealthCheckSupport.up(HealthCheckSupport.UNKNOWN, "近期 AI 调用样本不足", metrics);
            }
            if (successRate < successRateCriticalPercent) {
                return HealthCheckSupport.down(HealthCheckSupport.DOWN,
                        "近期 AI 调用成功率过低（" + successRate + "%）", metrics);
            }
            if (successRate < successRateWarnPercent) {
                return HealthCheckSupport.up(HealthCheckSupport.WARN,
                        "近期 AI 调用成功率偏低（" + successRate + "%）", metrics);
            }
            return HealthCheckSupport.up(HealthCheckSupport.OK, "AI 服务近期调用正常", metrics);
        } catch (Exception e) {
            log.warn("AI 健康检查失败：{}", e.getClass().getSimpleName());
            return HealthCheckSupport.down(HealthCheckSupport.DOWN, "AI 健康检查异常", Map.of());
        }
    }

    private long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }
}
