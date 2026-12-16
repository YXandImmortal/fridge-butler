package com.yx.fridgebutler.dto.captcha;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 验证码校验请求 DTO。
 * <p>通过请求体提交验证码ID与用户输入的验证码内容，避免验证码出现在 URL 查询参数中。</p>
 */
@Data
public class CaptchaVerifyRequest {

    /** 验证码ID，由生成验证码接口通过响应头返回 */
    @NotBlank(message = "验证码ID不能为空")
    private String captchaId;

    /** 用户输入的验证码内容 */
    @NotBlank(message = "验证码不能为空")
    private String captcha;
}
