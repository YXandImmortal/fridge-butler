package com.yx.fridgebutler.dto.gamification;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 成就设置更新请求 DTO。
 * <p>支持仅更新部分字段，但至少需要提交一项设置。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AchievementSettingsUpdateRequest {

    /** 是否开启极简模式（用户中心仅保留个人信息卡片，隐藏成就相关内容） */
    private Boolean panelHidden;

    /** 是否自动使用冰鲜保护 */
    private Boolean autoStreakProtect;

    /** 保护使用是否通知 */
    private Boolean streakProtectNotify;

    /**
     * 校验至少提交一项设置。
     *
     * @return 三个设置字段中至少一个非 null 时返回 true
     */
    @JsonIgnore
    @AssertTrue(message = "至少需要设置一项成就设置")
    public boolean isAtLeastOneFieldPresent() {
        return panelHidden != null || autoStreakProtect != null || streakProtectNotify != null;
    }
}
