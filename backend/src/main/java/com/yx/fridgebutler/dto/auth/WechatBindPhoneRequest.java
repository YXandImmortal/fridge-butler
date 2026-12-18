package com.yx.fridgebutler.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 微信小程序手机号绑定请求 DTO。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WechatBindPhoneRequest {

    /** 登录接口返回的短期绑定票据 */
    @NotBlank(message = "绑定票据不能为空")
    @Size(max = 128, message = "绑定票据长度不能超过128")
    private String bindTicket;

    /** getPhoneNumber 返回的手机号临时凭证 code */
    @NotBlank(message = "手机号凭证不能为空")
    @Size(max = 128, message = "手机号凭证长度不能超过128")
    private String phoneCode;
}
