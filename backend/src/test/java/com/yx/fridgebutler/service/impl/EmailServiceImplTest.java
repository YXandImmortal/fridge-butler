package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.enums.EmailTemplate;
import com.yx.fridgebutler.exception.BusinessException;
import jakarta.mail.Message;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailServiceImplTest {

    @Mock
    private JavaMailSender mailSender;

    @InjectMocks
    private EmailServiceImpl emailService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(emailService, "mailHost", "smtp.example.com");
        ReflectionTestUtils.setField(emailService, "fromAddress", "sender@example.com");
    }

    @Test
    void shouldSkipAsyncMailAndRejectSyncMailWhenDisabled() {
        ReflectionTestUtils.setField(emailService, "mailHost", "");
        ReflectionTestUtils.setField(emailService, "fromAddress", "");

        emailService.sendTextMail("to@example.com", "主题", "内容");
        emailService.sendHtmlMail("to@example.com", "主题", "<b>内容</b>");
        emailService.sendTemplateMail("to@example.com", EmailTemplate.EMAIL_VERIFICATION, "123456");

        assertThatThrownBy(() -> emailService.sendTemplateMailSync(
                "to@example.com", EmailTemplate.EMAIL_VERIFICATION, "123456"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailServiceUnavailable().getMessage());
        verifyNoInteractions(mailSender);
    }

    @Test
    void shouldSendPlainTextMailWithExpectedMessage() throws Exception {
        MimeMessage message = new MimeMessage((jakarta.mail.Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);

        emailService.sendTextMail("to@example.com", "测试主题", "纯文本内容");

        assertThat(message.getRecipients(Message.RecipientType.TO)[0].toString()).isEqualTo("to@example.com");
        assertThat(message.getFrom()[0].toString()).isEqualTo("sender@example.com");
        assertThat(message.getSubject()).isEqualTo("测试主题");
        assertThat(extractText(message)).isEqualTo("纯文本内容");
        assertThat(message.getContentType()).startsWith("text/plain");
        verify(mailSender).send(message);
    }

    @Test
    void shouldSendTemplateMailSynchronouslyWithHtmlLineBreaks() throws Exception {
        MimeMessage message = new MimeMessage((jakarta.mail.Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);

        emailService.sendTemplateMailSync("to@example.com", EmailTemplate.EMAIL_VERIFICATION, "123456");

        assertThat(message.getSubject()).isEqualTo("邮箱验证码");
        String content = extractText(message);
        assertThat(content).contains("<b>123456</b>").contains("<br>");
        verify(mailSender).send(message);
    }

    @Test
    void shouldMapRecipientFailureAndServiceFailure() {
        MimeMessage message = new MimeMessage((jakarta.mail.Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);
        org.mockito.Mockito.doThrow(new MailException("550 recipient non-existent") {})
                .when(mailSender).send(message);

        assertThatThrownBy(() -> emailService.sendTemplateMailSync(
                "to@example.com", EmailTemplate.EMAIL_VERIFICATION, "123456"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailSendFailed().getMessage());

        org.mockito.Mockito.doThrow(new MailException("connection timeout") {})
                .when(mailSender).send(message);
        assertThatThrownBy(() -> emailService.sendTemplateMailSync(
                "to@example.com", EmailTemplate.EMAIL_VERIFICATION, "123456"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailServiceUnavailable().getMessage());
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
