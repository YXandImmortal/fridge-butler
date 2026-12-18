package com.yx.fridgebutler.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 微信小程序登录请求 DTO。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WechatLoginRequest {

    /** wx.login 返回的临时登录凭证 code */
    @NotBlank(message = "微信登录凭证不能为空")
    @Size(max = 128, message = "微信登录凭证长度不能超过128")
    private String code;
}
