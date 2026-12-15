package com.yx.fridgebutler.service;

import com.yx.fridgebutler.dto.admin.AiConfigUpdateRequest;
import com.yx.fridgebutler.dto.ai.AiRuntimeConfig;
import com.yx.fridgebutler.vo.admin.AiConfigVO;
import com.yx.fridgebutler.vo.admin.AiProviderVO;

import java.util.List;

/**
 * AI 全局配置服务。
 * <p>维护 AI 厂商、模型与 API 密钥的全局配置；数据库尚无全局配置时回退到历史 {@code deepseek.*} 配置。</p>
 */
public interface AiConfigService {

    /**
     * 查询支持的 AI 厂商及预设模型列表。
     *
     * @return 厂商列表
     */
    List<AiProviderVO> listProviders();

    /**
     * 查询当前全局 AI 配置（API 密钥仅返回是否已配置及脱敏值）。
     *
     * @return 当前配置视图
     */
    AiConfigVO getConfig();

    /**
     * 更新全局 AI 配置。
     *
     * @param request 配置更新请求（厂商、模型、可选的新 API 密钥）
     * @return 更新后的配置视图
     */
    AiConfigVO updateConfig(AiConfigUpdateRequest request);

    /**
     * 获取调用 AI 模型所需的运行时配置。
     * <p>优先读取数据库中的全局配置，缺少密文时按 DeepSeek 历史配置回退。</p>
     *
     * @return 运行时配置（含明文 API 密钥，仅供服务端调用使用）
     */
    AiRuntimeConfig getRuntimeConfig();
}
