package com.yx.fridgebutler.vo.user;

import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.gamification.ExpActionResultVO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 绑定邮箱结果 VO。
 * <p>在通用 EXP 结果上追加合并信息：发生账号合并时返回目标账号的登录信息，客户端应替换本地会话。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class BindEmailResultVO extends ExpActionResultVO {

    /** 是否发生了账号合并（当前账号数据已并入邮箱所属账号）。 */
    private boolean merged;

    /** 合并后目标账号的登录信息；仅 merged 为 true 时有值。 */
    private LoginVO login;
}
