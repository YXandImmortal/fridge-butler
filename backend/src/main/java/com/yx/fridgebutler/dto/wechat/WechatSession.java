package com.yx.fridgebutler.dto.wechat;

/**
 * 微信登录临时会话信息。
 * <p>仅包含业务登录所需 openid/unionid，不包含也不持久化 session_key。</p>
 *
 * @param openid  微信 openid
 * @param unionid 微信 unionid，可为 null
 */
public record WechatSession(String openid, String unionid) {
}
