package com.yx.fridgebutler.service;

import com.yx.fridgebutler.dto.wechat.WechatSession;

/**
 * 微信小程序服务端接口客户端。
 */
public interface WechatMiniProgramClient {

    /**
     * 使用 wx.login code 换取微信会话身份信息。
     *
     * @param code wx.login 返回的临时登录凭证
     * @return 含 openid/unionid 的会话信息
     */
    WechatSession code2Session(String code);

    /**
     * 使用 getPhoneNumber code 获取纯手机号。
     *
     * @param phoneCode getPhoneNumber 返回的临时凭证
     * @return 手机号（purePhoneNumber）
     */
    String getPhoneNumber(String phoneCode);
}
