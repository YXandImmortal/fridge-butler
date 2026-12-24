package com.yx.fridgebutler.vo.auth;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 微信小程序登录响应 VO。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WechatLoginVO {

    /** 是否需要绑定账号（未绑定 openid 时为 true） */
    private Boolean needBindAccount;

    /** 短期绑定票据，仅 needBindAccount=true 时返回 */
    private String bindTicket;

    /** 绑定票据过期时间戳（毫秒） */
    private Long bindTicketExpireTime;

    /** 登录信息，仅 needBindAccount=false 时返回 */
    private LoginVO login;
}
