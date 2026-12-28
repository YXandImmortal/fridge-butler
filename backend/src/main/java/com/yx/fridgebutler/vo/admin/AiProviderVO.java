package com.yx.fridgebutler.vo.admin;

import com.yx.fridgebutler.enums.AiProvider;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * AI 厂商信息视图。
 * <p>包含厂商标识、展示名称、默认 API 基础地址及预设模型列表。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiProviderVO {
    /** AI 厂商 */
    private AiProvider provider;
    /** 厂商展示名称 */
    private String providerName;
    /** 默认 API 基础地址 */
    private String baseUrl;
    /** 预设模型列表 */
    private List<String> models;
    /** 是否提供支持图片输入的模型 */
    private boolean visionCapable;
}
