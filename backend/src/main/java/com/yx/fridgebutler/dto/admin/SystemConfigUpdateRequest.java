package com.yx.fridgebutler.dto.admin;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 系统配置更新请求 DTO
 * <p>所有字段均为可选项，仅更新请求中非 null 的配置项；字段长度与邮箱格式由 Bean Validation 校验。</p>
 */
@Data
public class SystemConfigUpdateRequest {

    /**
     * 系统公告内容（支持富文本/Markdown），最大长度 5000
     */
    @Size(max = 5000, message = "系统公告长度不能超过5000个字符")
    private String announcement;

    /**
     * 系统简介（关于页面展示），最大长度 2000
     */
    @Size(max = 2000, message = "系统简介长度不能超过2000个字符")
    private String systemDescription;

    /**
     * 是否开放注册：true=开放，false=关闭
     */
    private Boolean registerOpen;

    /**
     * AI 聊天功能开关：true=开启，false=关闭
     */
    private Boolean aiChatOpen;

    /**
     * 是否需要激活密钥：true=开启，false=关闭
     */
    private Boolean requireActivationKey;

    /**
     * 管理员联系邮箱（用于用户联系管理员），最大长度 100，允许为空
     */
    @Email(message = "邮箱格式不正确")
    @Size(max = 100, message = "管理员邮箱长度不能超过100个字符")
    private String adminEmail;
}
