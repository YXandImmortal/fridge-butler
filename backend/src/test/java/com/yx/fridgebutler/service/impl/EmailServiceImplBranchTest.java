package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.enums.EmailTemplate;
import com.yx.fridgebutler.exception.BusinessException;
import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * EmailServiceImpl 分支与异常路径补充测试。
 */
@ExtendWith(MockitoExtension.class)
class EmailServiceImplBranchTest {

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private SpringTemplateEngine templateEngine;

    @InjectMocks
    private EmailServiceImpl emailService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(emailService, "mailHost", "smtp.example.com");
        ReflectionTestUtils.setField(emailService, "fromAddress", "sender@example.com");
    }

    @Test
    void initLogsEnabledWhenMailConfigured() {
        emailService.init();

        assertThat(emailService.isEmailEnabled()).isTrue();
    }

    @Test
    void initLogsDisabledWhenMailNotConfigured() {
        ReflectionTestUtils.setField(emailService, "mailHost", "");
        ReflectionTestUtils.setField(emailService, "fromAddress", "");

        emailService.init();

        assertThat(emailService.isEmailEnabled()).isFalse();
    }

    @Test
    void isEmailEnabledCoversNullAndBlankBranches() {
        ReflectionTestUtils.setField(emailService, "mailHost", null);
        assertThat(emailService.isEmailEnabled()).isFalse();

        ReflectionTestUtils.setField(emailService, "mailHost", "   ");
        ReflectionTestUtils.setField(emailService, "fromAddress", "sender@example.com");
        assertThat(emailService.isEmailEnabled()).isFalse();

        ReflectionTestUtils.setField(emailService, "mailHost", "smtp.example.com");
        ReflectionTestUtils.setField(emailService, "fromAddress", null);
        assertThat(emailService.isEmailEnabled()).isFalse();

        ReflectionTestUtils.setField(emailService, "fromAddress", "   ");
        assertThat(emailService.isEmailEnabled()).isFalse();

        ReflectionTestUtils.setField(emailService, "fromAddress", "sender@example.com");
        assertThat(emailService.isEmailEnabled()).isTrue();
    }

    @Test
    void disabledConfigSkipsAsyncSendsAndRejectsSync() {
        ReflectionTestUtils.setField(emailService, "mailHost", "");
        ReflectionTestUtils.setField(emailService, "fromAddress", "");

        assertThatCode(() -> {
            emailService.sendTextMail("to@example.com", "主题", "内容");
            emailService.sendHtmlMail("to@example.com", "主题", "<b>内容</b>");
            emailService.sendTemplateMail("to@example.com", EmailTemplate.EMAIL_VERIFICATION, "123456");
        }).doesNotThrowAnyException();

        assertThatThrownBy(() -> emailService.sendTemplateMailSync(
                "to@example.com", EmailTemplate.EMAIL_VERIFICATION, "123456"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailServiceUnavailable().getMessage());
        verifyNoInteractions(mailSender);
    }

    @Test
    void sendHtmlMailSendsHtmlWhenEnabled() throws Exception {
        MimeMessage message = new MimeMessage((jakarta.mail.Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);

        emailService.sendHtmlMail("to@example.com", "HTML主题", "<b>你好</b>");

        assertThat(message.getRecipients(Message.RecipientType.TO)[0].toString()).isEqualTo("to@example.com");
        assertThat(message.getFrom()[0].toString()).isEqualTo("sender@example.com");
        assertThat(message.getSubject()).isEqualTo("HTML主题");
        assertThat(extractText(message)).isEqualTo("<b>你好</b>");
        verify(mailSender).send(message);
    }

    @Test
    void sendTemplateMailSendsRenderedHtmlWhenEnabled() throws Exception {
        MimeMessage message = new MimeMessage((jakarta.mail.Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);
        when(templateEngine.process(eq("mail/reset-captcha"), any(Context.class)))
                .thenReturn("<html>重置验证码 654321</html>");

        emailService.sendTemplateMail("to@example.com", EmailTemplate.PASSWORD_RESET, "654321");

        assertThat(message.getSubject()).isEqualTo("密码重置验证码");
        assertThat(extractText(message)).isEqualTo("<html>重置验证码 654321</html>");
        verify(mailSender).send(message);
    }

    @Test
    void sendTextMailAsyncSwallowsMailException() {
        MimeMessage message = new MimeMessage((jakarta.mail.Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);
        doThrow(new MailException("smtp server error") {}).when(mailSender).send(message);

        assertThatCode(() -> emailService.sendTextMail("to@example.com", "主题", "内容"))
                .doesNotThrowAnyException();
        verify(mailSender).send(message);
    }

    @Test
    void sendHtmlMailAsyncSwallowsMessagingException() {
        MimeMessage message = failingMimeMessage();
        when(mailSender.createMimeMessage()).thenReturn(message);

        assertThatCode(() -> emailService.sendHtmlMail("to@example.com", "主题", "<b>内容</b>"))
                .doesNotThrowAnyException();
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void sendTemplateMailSyncSendsRenderedHtmlWhenEnabled() throws Exception {
        MimeMessage message = new MimeMessage((jakarta.mail.Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);

        emailService.sendTemplateMailSync("to@example.com", EmailTemplate.ITEM_EXPIRING_REMINDER, "牛奶");

        assertThat(message.getSubject()).isEqualTo("食材临期提醒");
        assertThat(extractText(message)).contains("牛奶").contains("<br>");
        verify(mailSender).send(message);
    }

    @Test
    void sendTemplateMailSyncMapsMessagingExceptionToServiceUnavailable() {
        MimeMessage message = failingMimeMessage();
        when(mailSender.createMimeMessage()).thenReturn(message);

        assertThatThrownBy(() -> emailService.sendTemplateMailSync(
                "to@example.com", EmailTemplate.EMAIL_VERIFICATION, "123456"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailServiceUnavailable().getMessage());
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void sendTemplateMailSyncMapsNullMessageMailExceptionToServiceUnavailable() {
        assertSyncFailureMappedTo(new MailException((String) null) {},
                BusinessException.emailServiceUnavailable());
    }

    @Test
    void sendTemplateMailSyncMaps550MailExceptionToEmailSendFailed() {
        assertSyncFailureMappedTo(new MailException("550 5.1.1 mailbox unavailable") {},
                BusinessException.emailSendFailed());
    }

    @Test
    void sendTemplateMailSyncMapsRecipientMailExceptionToEmailSendFailed() {
        assertSyncFailureMappedTo(new MailException("Invalid recipient address") {},
                BusinessException.emailSendFailed());
    }

    @Test
    void sendTemplateMailSyncMapsNonExistentMailExceptionToEmailSendFailed() {
        assertSyncFailureMappedTo(new MailException("non-existent mailbox") {},
                BusinessException.emailSendFailed());
    }

    @Test
    void sendTemplateMailSyncMapsOtherMailExceptionToServiceUnavailable() {
        assertSyncFailureMappedTo(new MailException("authentication failed") {},
                BusinessException.emailServiceUnavailable());
    }

    @Test
    void sendTemplateMailSyncMapsUppercaseRecipientMailExceptionToEmailSendFailed() {
        assertSyncFailureMappedTo(new MailException("RECIPIENT NOT FOUND") {},
                BusinessException.emailSendFailed());
    }

    @Test
    void sendTemplateMailSyncMapsMixedCaseNonExistentMailExceptionToEmailSendFailed() {
        assertSyncFailureMappedTo(new MailException("Non-Existent Mailbox") {},
                BusinessException.emailSendFailed());
    }

    @Test
    void sendTemplateMailSyncMapsUserUnknownMailExceptionToEmailSendFailed() {
        assertSyncFailureMappedTo(new MailException("User unknown in virtual mailbox table") {},
                BusinessException.emailSendFailed());
    }

    @Test
    void sendTemplateMailSyncMapsAddressRejectedMailExceptionToEmailSendFailed() {
        assertSyncFailureMappedTo(new MailException("550 5.1.1 Address rejected") {},
                BusinessException.emailSendFailed());
    }

    @Test
    void sendTemplateMailSyncMapsRecipientErrorFromCauseToEmailSendFailed() {
        assertSyncFailureMappedTo(new MailException("send failed",
                new IllegalStateException("550 5.1.1 User unknown")) {},
                BusinessException.emailSendFailed());
    }

    @Test
    void sendTemplateMailSyncMapsBlankMessageMailExceptionToServiceUnavailable() {
        assertSyncFailureMappedTo(new MailException("   ") {},
                BusinessException.emailServiceUnavailable());
    }

    @Test
    void sendTemplateMailSyncMapsNonRecipientCauseToServiceUnavailable() {
        assertSyncFailureMappedTo(new MailException("send failed",
                new IllegalStateException("connection reset")) {},
                BusinessException.emailServiceUnavailable());
    }

    /**
     * 模板为 null 时异步发送直接跳过，不抛异常、不触达邮件发送器。
     */
    @Test
    void sendTemplateMailSkipsWhenTemplateIsNull() {
        assertThatCode(() -> emailService.sendTemplateMail("to@example.com", null, "123456"))
                .doesNotThrowAnyException();

        verifyNoInteractions(mailSender);
    }

    /**
     * 模板为 null 时同步发送抛业务异常，不触达邮件发送器。
     */
    @Test
    void sendTemplateMailSyncRejectsNullTemplate() {
        assertThatThrownBy(() -> emailService.sendTemplateMailSync("to@example.com", null, "123456"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailServiceUnavailable().getMessage());

        verifyNoInteractions(mailSender);
    }

    private void assertSyncFailureMappedTo(MailException exception, BusinessException expected) {
        MimeMessage message = new MimeMessage((jakarta.mail.Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);
        doThrow(exception).when(mailSender).send(message);

        assertThatThrownBy(() -> emailService.sendTemplateMailSync(
                "to@example.com", EmailTemplate.EMAIL_VERIFICATION, "123456"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(expected.getMessage());
        verify(mailSender).send(message);
    }

    /**
     * 构造在设置发件人时抛出 MessagingException 的 MimeMessage，用于覆盖消息构建失败分支。
     */
    private MimeMessage failingMimeMessage() {
        return new MimeMessage((jakarta.mail.Session) null) {
            @Override
            public void setFrom(Address address) throws MessagingException {
                throw new MessagingException("模拟构建邮件失败");
            }

            @Override
            public void addFrom(Address[] addresses) throws MessagingException {
                throw new MessagingException("模拟构建邮件失败");
            }

            @Override
            public void setRecipients(Message.RecipientType type, Address[] addresses) throws MessagingException {
                throw new MessagingException("模拟构建邮件失败");
            }

            @Override
            public void setRecipients(Message.RecipientType type, String addresses) throws MessagingException {
                throw new MessagingException("模拟构建邮件失败");
            }

            @Override
            public void setSubject(String subject) throws MessagingException {
                throw new MessagingException("模拟构建邮件失败");
            }

            @Override
            public void setSubject(String subject, String charset) throws MessagingException {
                throw new MessagingException("模拟构建邮件失败");
            }

            @Override
            public void setText(String text) throws MessagingException {
                throw new MessagingException("模拟构建邮件失败");
            }

            @Override
            public void setText(String text, String charset) throws MessagingException {
                throw new MessagingException("模拟构建邮件失败");
            }
        };
    }

    private String extractText(jakarta.mail.Part part) throws Exception {
        Object content = part.getContent();
        if (content instanceof String text) {
            return text;
        }
        if (content instanceof jakarta.mail.internet.MimeMultipart multipart) {
            return extractText(multipart.getBodyPart(0));
        }
        return content.toString();
    }
}
