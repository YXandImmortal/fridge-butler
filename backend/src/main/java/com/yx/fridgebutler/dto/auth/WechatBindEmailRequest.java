package com.yx.fridgebutler.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 微信小程序绑定邮箱账号请求 DTO。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WechatBindEmailRequest {

    /** 登录接口返回的短期绑定票据 */
    @NotBlank(message = "绑定票据不能为空")
    @Size(max = 128, message = "绑定票据长度不能超过128")
    private String bindTicket;

    /** 已注册账号的邮箱 */
    @NotBlank(message = "邮箱不能为空")
    @Email(message = "邮箱格式不正确")
    @Size(max = 100, message = "邮箱长度不能超过100")
    private String email;

    /** 邮箱验证码 */
    @NotBlank(message = "验证码不能为空")
    @Pattern(regexp = "^\\d{6}$", message = "邮箱验证码必须为 6 位数字")
    private String captcha;
}
