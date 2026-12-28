package com.yx.fridgebutler.vo.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 配置总览视图。
 * <p>返回对话与视觉识别两个场景各自生效的配置，API 密钥仅返回是否可用与脱敏值。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiConfigOverviewVO {

    /** 对话场景配置 */
    private AiConfigVO chat;

    /** 视觉识别场景配置 */
    private AiConfigVO vision;

}
