package com.yx.fridgebutler.dto.report;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 每日冰箱报告退订请求 DTO。
 * <p>邮件内的退订链接携带签名 token，用户在退订页确认后调用匿名接口关闭推送。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DailyReportUnsubscribeRequest {

    /** 退订凭证（HMAC 签名 token）。 */
    @NotBlank(message = "退订链接缺少凭证")
    private String token;
}
