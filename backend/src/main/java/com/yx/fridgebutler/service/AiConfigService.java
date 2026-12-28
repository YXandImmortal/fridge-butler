package com.yx.fridgebutler.service;

import com.yx.fridgebutler.dto.admin.AiConfigUpdateRequest;
import com.yx.fridgebutler.enums.AiScene;
import com.yx.fridgebutler.dto.ai.AiRuntimeConfig;
import com.yx.fridgebutler.vo.admin.AiConfigVO;
import com.yx.fridgebutler.vo.admin.AiProviderVO;

import java.util.List;

/**
 * AI 配置服务。
 * <p>按场景（对话、视觉识别）分别维护 AI 厂商、模型与 API 密钥；
 * 对话场景在数据库尚无配置时回退到历史 {@code deepseek.*} 配置，视觉识别场景回退到默认的通义千问视觉模型。</p>
 */
public interface AiConfigService {

    /**
     * 查询支持的 AI 厂商及预设模型列表。
     *
     * @return 厂商列表
     */
    List<AiProviderVO> listProviders();

    /**
     * 查询指定场景当前生效的 AI 配置（API 密钥仅返回是否可用及脱敏值）。
     *
     * @param scene 使用场景
     * @return 当前配置视图
     */
    AiConfigVO getConfig(AiScene scene);

    /**
     * 更新指定场景的 AI 配置。
     *
     * @param scene   使用场景
     * @param request 配置更新请求（厂商、模型、可选的新 API 密钥）
     * @return 更新后的配置视图
     */
    AiConfigVO updateConfig(AiScene scene, AiConfigUpdateRequest request);

    /**
     * 获取指定场景调用 AI 模型所需的运行时配置。
     * <p>对话场景优先读取数据库配置，缺少密文时按 DeepSeek 历史配置回退；
     * 视觉识别场景未配置时使用默认的通义千问视觉模型，并可复用同厂商的对话场景密钥。</p>
     *
     * @param scene 使用场景
     * @return 运行时配置（含明文 API 密钥，仅供服务端调用使用）
     */
    AiRuntimeConfig getRuntimeConfig(AiScene scene);
}
