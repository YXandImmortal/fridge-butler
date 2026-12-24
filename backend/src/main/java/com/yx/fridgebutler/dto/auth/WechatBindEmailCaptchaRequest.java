package com.yx.fridgebutler.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 微信小程序绑定邮箱验证码请求 DTO。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WechatBindEmailCaptchaRequest {

    /** 登录接口返回的短期绑定票据 */
    @NotBlank(message = "绑定票据不能为空")
    @Size(max = 128, message = "绑定票据长度不能超过128")
    private String bindTicket;

    /** 目标邮箱 */
    @NotBlank(message = "邮箱不能为空")
    @Email(message = "邮箱格式不正确")
    @Size(max = 100, message = "邮箱长度不能超过100")
    private String email;
}
