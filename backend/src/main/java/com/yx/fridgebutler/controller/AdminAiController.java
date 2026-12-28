package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.dto.admin.AiConfigUpdateRequest;
import com.yx.fridgebutler.enums.AiScene;
import com.yx.fridgebutler.service.AiConfigService;
import com.yx.fridgebutler.service.AiRequestStatsService;
import com.yx.fridgebutler.vo.Result;
import com.yx.fridgebutler.vo.admin.AiConfigOverviewVO;
import com.yx.fridgebutler.vo.admin.AiConfigVO;
import com.yx.fridgebutler.vo.admin.AiProviderVO;
import com.yx.fridgebutler.vo.admin.AiUsageStatsVO;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 超级管理员 AI 配置与用量统计接口。
 * <p>提供 AI 厂商列表、对话与视觉识别两个场景的 AI 配置读取与更新、模型调用用量统计查询接口。</p>
 */
@Slf4j
@RestController
@RequestMapping("/admin/ai")
@Tag(name = "admin-ai", description = "管理端 AI 配置与用量")
public class AdminAiController {

    /** AI 全局配置服务 */
    @Autowired
    private AiConfigService aiConfigService;

    /** AI 请求统计服务 */
    @Autowired
    private AiRequestStatsService requestStatsService;

    /**
     * 查询支持的 AI 厂商及预设模型列表。
     *
     * @return 厂商及其可用模型列表
     */
    @GetMapping("/providers")
    public Result<List<AiProviderVO>> listProviders() {
        return Result.success(aiConfigService.listProviders());
    }

    /**
     * 查询对话与视觉识别两个场景当前生效的 AI 配置（API 密钥仅返回脱敏信息）。
     *
     * @return 两个场景的 AI 配置
     */
    @GetMapping("/config")
    public Result<AiConfigOverviewVO> getConfig() {
        return Result.success(AiConfigOverviewVO.builder()
                .chat(aiConfigService.getConfig(AiScene.CHAT))
                .vision(aiConfigService.getConfig(AiScene.VISION))
                .build());
    }

    /**
     * 更新对话场景的 AI 配置（厂商、模型与可选的新 API 密钥）。
     *
     * @param request 配置更新请求
     * @return 更新后的对话场景配置
     */
    @PutMapping("/config/chat")
    public Result<AiConfigVO> updateChatConfig(@Valid @RequestBody AiConfigUpdateRequest request) {
        log.info("管理员更新对话场景 AI 配置，厂商：{}，模型：{}", request.getProvider(), request.getModel());
        return Result.success(aiConfigService.updateConfig(AiScene.CHAT, request));
    }

    /**
     * 更新视觉识别场景的 AI 配置（厂商、模型与可选的新 API 密钥）。
     *
     * @param request 配置更新请求
     * @return 更新后的视觉识别场景配置
     */
    @PutMapping("/config/vision")
    public Result<AiConfigVO> updateVisionConfig(@Valid @RequestBody AiConfigUpdateRequest request) {
        log.info("管理员更新视觉识别场景 AI 配置，厂商：{}，模型：{}", request.getProvider(), request.getModel());
        return Result.success(aiConfigService.updateConfig(AiScene.VISION, request));
    }

    /**
     * 查询最近若干天内的 AI 调用用量统计。
     *
     * @param days 统计天数窗口，默认 7 天
     * @return 用量统计结果
     */
    @GetMapping("/usage")
    public Result<AiUsageStatsVO> getUsage(@RequestParam(defaultValue = "7") Integer days) {
        return Result.success(requestStatsService.getUsage(days));
    }
}
