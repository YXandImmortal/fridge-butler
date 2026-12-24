package com.yx.fridgebutler.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 微信小程序新建账号请求 DTO。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WechatRegisterRequest {

    /** 登录接口返回的短期绑定票据 */
    @NotBlank(message = "绑定票据不能为空")
    @Size(max = 128, message = "绑定票据长度不能超过128")
    private String bindTicket;

    /** 用户名 */
    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = "^\\S{2,20}$", message = "用户名需为2-20位且不能包含空格")
    private String username;
}
