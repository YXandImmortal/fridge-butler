package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.enums.EmailSendResult;
import com.yx.fridgebutler.enums.EmailTemplate;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.service.EmailService;
import jakarta.annotation.PostConstruct;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 邮件服务实现类。
 * <p>
 * 基于 Spring {@link JavaMailSender} 实现邮件发送，所有发送方法均为异步执行。
 * 支持纯文本、HTML 以及模板化邮件，并为未来的邮件提醒功能预留扩展点。
 * </p>
 */
@Slf4j
@Service
public class EmailServiceImpl implements EmailService {

    /**
     * 收件人相关错误关键字（不区分大小写），用于区分用户可修正的收件人问题与服务端问题。
     */
    private static final List<String> RECIPIENT_ERROR_KEYWORDS = List.of(
            "550", "recipient", "non-existent", "mailbox unavailable",
            "user unknown", "does not exist", "address rejected", "invalid address", "5.1.1");

    /**
     * 随机倾角范围（±1~±6 度）
     */
    private static final int MIN_ROTATE_DEG = 1;
    private static final int MAX_ROTATE_DEG = 6;

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Autowired
    private SpringTemplateEngine templateEngine;

    @Value("${spring.mail.username:}")
    private String fromAddress;

    @Value("${spring.mail.host:}")
    private String mailHost;

    /**
     * 初始化时检查邮件配置
     */
    @PostConstruct
    public void init() {
        if (isEmailEnabled()) {
            log.info("邮件服务已启用，发件人：{}", fromAddress);
        } else {
            log.warn("邮件服务未启用：未检测到 spring.mail.host 和 spring.mail.username 配置");
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isEmailEnabled() {
        return mailHost != null && !mailHost.isBlank()
                && fromAddress != null && !fromAddress.isBlank();
    }

    /**
     * {@inheritDoc}
     */
    @Async("mailExecutor")
    @Override
    public void sendTextMail(String to, String subject, String content) {
        if (!isEmailEnabled()) {
            log.warn("邮件服务未启用，跳过发送文本邮件到：{}", to);
            return;
        }
        sendMailInternal(to, subject, content, false);
    }

    /**
     * {@inheritDoc}
     */
    @Async("mailExecutor")
    @Override
    public void sendHtmlMail(String to, String subject, String html) {
        if (!isEmailEnabled()) {
            log.warn("邮件服务未启用，跳过发送 HTML 邮件到：{}", to);
            return;
        }
        sendMailInternal(to, subject, html, true);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public EmailSendResult sendHtmlMailSync(String to, String subject, String html) {
        if (!isEmailEnabled()) {
            log.warn("邮件服务未启用，跳过同步发送 HTML 邮件到：{}", to);
            return EmailSendResult.SERVICE_ERROR;
        }
        return sendMailInternalWithResult(to, subject, html, true);
    }

    /**
     * {@inheritDoc}
     */
    @Async("mailExecutor")
    @Override
    public void sendTemplateMail(String to, EmailTemplate template, Object... args) {
        if (template == null) {
            log.error("模板邮件的模板为空，跳过发送，收件人：{}", to);
            return;
        }
        if (!isEmailEnabled()) {
            log.warn("邮件服务未启用，跳过发送模板邮件到：{}", to);
            return;
        }
        String htmlContent;
        try {
            htmlContent = renderTemplateContent(template, args);
        } catch (Exception e) {
            log.error("渲染模板邮件失败，模板：{}，收件人：{}", template, to, e);
            return;
        }
        sendMailInternal(to, template.getSubject(), htmlContent, true);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void sendTemplateMailSync(String to, EmailTemplate template, Object... args) {
        if (template == null) {
            log.error("模板邮件的模板为空，无法发送，收件人：{}", to);
            throw BusinessException.emailServiceUnavailable();
        }
        if (!isEmailEnabled()) {
            log.error("邮件服务未启用，无法发送模板邮件到：{}", to);
            throw BusinessException.emailServiceUnavailable();
        }
        String htmlContent;
        try {
            htmlContent = renderTemplateContent(template, args);
        } catch (Exception e) {
            log.error("渲染模板邮件失败，模板：{}，收件人：{}", template, to, e);
            throw BusinessException.emailServiceUnavailable();
        }
        sendMailInternalSync(to, template.getSubject(), htmlContent);
    }

    /**
     * 渲染邮件内容：文件模板使用 Thymeleaf，内联模板替换 {0} 占位符并将换行转为 br 标签。
     */
    private String renderTemplateContent(EmailTemplate template, Object... args) {
        if (template.getTemplatePath() == null) {
            return template.formatContent(args).replace("\n", "<br>");
        }
        Context context = new Context();
        context.setVariable("code", args != null && args.length > 0 && args[0] != null
                ? String.valueOf(args[0]) : "");
        context.setVariable("rotateDeg", randomRotateDeg());
        return templateEngine.process(template.getTemplatePath(), context);
    }

    /**
     * 生成非零随机倾角（±1~±6 度），用于验证码邮件的票据倾斜效果。
     */
    private int randomRotateDeg() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int magnitude = random.nextInt(MIN_ROTATE_DEG, MAX_ROTATE_DEG + 1);
        return random.nextBoolean() ? magnitude : -magnitude;
    }

    /**
     * 内部邮件发送逻辑（同步版）
     * <p>发送失败时抛出 {@link BusinessException}，便于调用方立即感知。</p>
     *
     * @param to      收件人
     * @param subject 主题
     * @param content 内容
     */
    private void sendMailInternalSync(String to, String subject, String content) {
        EmailSendResult result = sendMailInternalWithResult(to, subject, content, true);
        if (result == EmailSendResult.SUCCESS) {
            return;
        }
        // SMTP 550 等收件人相关错误（邮箱不存在、被退信）→ 400，用户可修正
        if (result == EmailSendResult.RECIPIENT_INVALID) {
            throw BusinessException.emailSendFailed();
        }
        // 其他邮件异常（认证失败、连接超时等）→ 503，服务端问题
        throw BusinessException.emailServiceUnavailable();
    }

    /**
     * 内部邮件发送逻辑，返回分类后的发送结果且不抛异常。
     * <p>同步与异步两条路径共用这段逻辑：同步路径据此抛业务异常或返回结果，
     * 异步路径只记录日志。</p>
     *
     * @param to      收件人
     * @param subject 主题
     * @param content 正文
     * @param isHtml  是否为 HTML 格式
     * @return 发送结果
     */
    private EmailSendResult sendMailInternalWithResult(String to, String subject, String content, boolean isHtml) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(content, isHtml);

            mailSender.send(message);
            log.info("邮件发送成功，收件人：{}，主题：{}", to, subject);
            return EmailSendResult.SUCCESS;
        } catch (MailException e) {
            String msg = e.getMessage();
            if (isRecipientError(e)) {
                log.error("邮件被拒收，收件人：{}，主题：{}，原因：{}", to, subject, msg);
                return EmailSendResult.RECIPIENT_INVALID;
            }
            log.error("邮件发送失败，收件人：{}，主题：{}，原因：{}", to, subject, msg, e);
            return EmailSendResult.SERVICE_ERROR;
        } catch (MessagingException e) {
            log.error("构建邮件消息失败，收件人：{}，主题：{}，原因：{}", to, subject, e.getMessage(), e);
            return EmailSendResult.SERVICE_ERROR;
        }
    }

    /**
     * 判断是否为收件人相关错误（邮箱不存在、被退信、地址无效等）。
     * <p>关键字匹配不区分大小写，并同时检查异常自身与最具体根因的消息。</p>
     *
     * @param e 邮件异常
     * @return true 表示属于用户可修正的收件人问题
     */
    private boolean isRecipientError(MailException e) {
        if (matchesRecipientKeyword(e.getMessage())) {
            return true;
        }
        // getMostSpecificCause() 不会返回 null，无 cause 时返回异常自身
        Throwable cause = e.getMostSpecificCause();
        return cause != e && matchesRecipientKeyword(cause.getMessage());
    }

    /**
     * 判断消息中是否包含收件人相关错误关键字（不区分大小写）。
     */
    private boolean matchesRecipientKeyword(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String lower = message.toLowerCase(Locale.ROOT);
        return RECIPIENT_ERROR_KEYWORDS.stream().anyMatch(lower::contains);
    }

    /**
     * 内部邮件发送逻辑（异步版）
     *
     * @param to      收件人
     * @param subject 主题
     * @param content 内容
     * @param isHtml  是否为 HTML 格式
     */
    private void sendMailInternal(String to, String subject, String content, boolean isHtml) {
        sendMailInternalWithResult(to, subject, content, isHtml);
    }
}
