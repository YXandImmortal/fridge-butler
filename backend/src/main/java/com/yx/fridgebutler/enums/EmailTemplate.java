package com.yx.fridgebutler.enums;

import lombok.Getter;

/**
 * 邮件模板枚举
 * <p>
 * 定义系统中所有邮件通知的模板类型，统一管理和维护邮件主题、内容模板，
 * 支持内联文本模板与 Thymeleaf 模板文件。
 * </p>
 */
@Getter
public enum EmailTemplate {

    /**
     * 通用邮箱验证码邮件（内联 HTML 模板，用于绑定邮箱等场景）
     */
    EMAIL_VERIFICATION(
            "邮箱验证码",
            "您的验证码为：<b>{0}</b>，有效期 5 分钟。\n" +
                    "如非本人操作，请忽略此邮件。",
            null
    ),

    /**
     * 绑定邮箱验证码邮件（Thymeleaf 模板 mail/bind-captcha.html，变量：code、rotateDeg）
     * <p>用于已登录账号绑定一个尚未被任何账号占用的邮箱。</p>
     */
    EMAIL_BIND_CAPTCHA(
            "绑定邮箱验证码",
            null,
            "mail/bind-captcha"
    ),

    /**
     * 账号合并验证码邮件（Thymeleaf 模板 mail/merge-captcha.html，变量：code、rotateDeg）
     * <p>微信账号绑定一个已属于其他账号的邮箱时使用，提醒继续绑定会合并两个账号的数据。</p>
     */
    EMAIL_MERGE_CAPTCHA(
            "账号合并验证码",
            null,
            "mail/merge-captcha"
    ),

    /**
     * 注册验证码邮件（Thymeleaf 模板 mail/register-captcha.html，变量：code、rotateDeg）
     */
    REGISTER_CAPTCHA(
            "邮箱验证码",
            null,
            "mail/register-captcha"
    ),

    /**
     * 密码重置验证码邮件（Thymeleaf 模板 mail/reset-captcha.html，变量：code、rotateDeg）
     */
    PASSWORD_RESET(
            "密码重置验证码",
            null,
            "mail/reset-captcha"
    ),

    /**
     * 绑定微信账号验证码邮件（内联 HTML 模板）
     */
    WECHAT_BIND_CAPTCHA(
            "绑定微信账号验证码",
            "您的验证码为：<b>{0}</b>，用于绑定微信小程序账号，有效期 5 分钟。\n" +
                    "如非本人操作，请忽略此邮件。",
            null
    ),

    /**
     * 未来扩展：系统通知邮件
     */
    SYSTEM_NOTIFICATION(
            "系统通知",
            "{0}",
            null
    ),

    /**
     * 未来扩展：食材临期提醒邮件
     */
    ITEM_EXPIRING_REMINDER(
            "食材临期提醒",
            "您冰箱中的以下食材即将过期，请及时处理：\n{0}",
            null
    );

    /**
     * 邮件主题
     */
    private final String subject;

    /**
     * 内联邮件内容模板，使用 {0}、{1} 等占位符；文件模板时为 null
     */
    private final String template;

    /**
     * Thymeleaf 模板路径（不含 .html 后缀）；内联模板时为 null
     */
    private final String templatePath;

    EmailTemplate(String subject, String template, String templatePath) {
        this.subject = subject;
        this.template = template;
        this.templatePath = templatePath;
    }

    /**
     * 是否使用 Thymeleaf 模板文件
     */
    public boolean isFileTemplate() {
        return templatePath != null;
    }

    /**
     * 使用参数填充内联模板内容（仅用于内联模板）
     *
     * @param args 替换占位符的参数
     * @return 填充后的邮件内容
     */
    public String formatContent(Object... args) {
        if (args == null || args.length == 0) {
            return this.template;
        }
        String content = this.template;
        for (int i = 0; i < args.length; i++) {
            content = content.replace("{" + i + "}", String.valueOf(args[i]));
        }
        return content;
    }
}
