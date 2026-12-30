package com.yx.fridgebutler.enums;

/**
 * 邮件发送结果枚举。
 * <p>用于需要判定发送成败的场景（例如每日冰箱报告的有限次重试），把发送结果归为三类，
 * 便于调用方决定是否重试以及是否视为永久失败。</p>
 */
public enum EmailSendResult {

    /** 发送成功。 */
    SUCCESS,

    /** 收件人无效（邮箱不存在、被退信等），重试无意义，视为永久失败。 */
    RECIPIENT_INVALID,

    /** 服务端异常（认证失败、连接超时、构建消息失败等），可稍后重试。 */
    SERVICE_ERROR
}
