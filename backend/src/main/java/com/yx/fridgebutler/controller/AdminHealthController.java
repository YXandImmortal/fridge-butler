package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.health.HealthOverviewService;
import com.yx.fridgebutler.vo.Result;
import com.yx.fridgebutler.vo.admin.SystemHealthOverviewVO;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员系统健康控制器
 * <p>
 * 提供系统健康概览聚合接口，仅管理员角色可访问；底层探活由 Actuator 端点负责。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/admin/health")
@Tag(name = "admin-health", description = "管理端系统健康")
public class AdminHealthController {

    /** 系统健康概览聚合服务 */
    private final HealthOverviewService healthOverviewService;

    public AdminHealthController(HealthOverviewService healthOverviewService) {
        this.healthOverviewService = healthOverviewService;
    }

    /**
     * 获取系统健康概览
     *
     * @return 整体状态、评分、组件明细与系统信息
     */
    @GetMapping("/overview")
    public Result<SystemHealthOverviewVO> getOverview() {
        log.debug("管理员请求系统健康概览");
        return Result.success(healthOverviewService.getOverview());
    }
}
