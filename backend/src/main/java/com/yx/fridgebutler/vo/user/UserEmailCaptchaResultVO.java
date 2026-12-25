package com.yx.fridgebutler.vo.user;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 绑定邮箱验证码发送结果 VO。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserEmailCaptchaResultVO {

    /**
     * 目标邮箱是否已绑定其他账号。
     * <p>为 true 时继续绑定会把当前账号的数据合并到该邮箱所属账号，客户端需要先向用户确认。</p>
     */
    private boolean willMerge;
}
