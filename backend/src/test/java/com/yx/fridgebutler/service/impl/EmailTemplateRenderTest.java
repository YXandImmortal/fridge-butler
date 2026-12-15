package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.enums.EmailTemplate;
import com.yx.fridgebutler.exception.BusinessException;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证码邮件 Thymeleaf 模板渲染测试。
 */
@ExtendWith(MockitoExtension.class)
class EmailTemplateRenderTest {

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
    void registerCaptchaUsesThymeleafTemplateWithCodeAndRandomRotateDeg() throws Exception {
        MimeMessage message = new MimeMessage((jakarta.mail.Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);
        when(templateEngine.process(eq("mail/register-captcha"), any(Context.class)))
                .thenReturn("<html>注册验证码 482916</html>");

        emailService.sendTemplateMailSync("to@example.com", EmailTemplate.REGISTER_CAPTCHA, "482916");

        assertThat(message.getSubject()).isEqualTo("邮箱验证码");
        assertThat(extractText(message)).isEqualTo("<html>注册验证码 482916</html>");
        Context context = captureTemplateContext("mail/register-captcha");
        assertThat(context.getVariable("code")).isEqualTo("482916");
        assertThat(context.getVariable("rotateDeg")).isInstanceOf(Integer.class);
        assertThat((Integer) context.getVariable("rotateDeg")).isBetween(-6, 6).isNotZero();
        verify(mailSender).send(message);
    }

    @Test
    void resetCaptchaUsesThymeleafTemplateWithCodeAndRandomRotateDeg() throws Exception {
        MimeMessage message = new MimeMessage((jakarta.mail.Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);
        when(templateEngine.process(eq("mail/reset-captcha"), any(Context.class)))
                .thenReturn("<html>密码重置验证码 735921</html>");

        emailService.sendTemplateMail("to@example.com", EmailTemplate.PASSWORD_RESET, "735921");

        assertThat(message.getSubject()).isEqualTo("密码重置验证码");
        assertThat(extractText(message)).isEqualTo("<html>密码重置验证码 735921</html>");
        Context context = captureTemplateContext("mail/reset-captcha");
        assertThat(context.getVariable("code")).isEqualTo("735921");
        assertThat((Integer) context.getVariable("rotateDeg")).isBetween(-6, 6).isNotZero();
        verify(mailSender).send(message);
    }

    @Test
    void syncTemplateRenderFailureMapsToServiceUnavailable() {
        when(templateEngine.process(eq("mail/register-captcha"), any(Context.class)))
                .thenThrow(new IllegalStateException("template broken"));

        assertThatThrownBy(() -> emailService.sendTemplateMailSync(
                "to@example.com", EmailTemplate.REGISTER_CAPTCHA, "123456"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.emailServiceUnavailable().getMessage());
        verifyNoInteractions(mailSender);
    }

    @Test
    void asyncTemplateRenderFailureIsSwallowed() {
        when(templateEngine.process(eq("mail/reset-captcha"), any(Context.class)))
                .thenThrow(new IllegalStateException("template broken"));

        assertThatCode(() -> emailService.sendTemplateMail(
                "to@example.com", EmailTemplate.PASSWORD_RESET, "123456"))
                .doesNotThrowAnyException();
        verifyNoInteractions(mailSender);
    }

    @Test
    void realRegisterTemplateRendersCodeAndRotateDeg() throws Exception {
        String html = renderRealTemplate(EmailTemplate.REGISTER_CAPTCHA, "482916");
        assertRenderedCaptchaHtml(html, "482916");
    }

    @Test
    void realResetTemplateRendersCodeAndRotateDeg() throws Exception {
        String html = renderRealTemplate(EmailTemplate.PASSWORD_RESET, "735921");
        assertRenderedCaptchaHtml(html, "735921");
    }

    private String renderRealTemplate(EmailTemplate template, String code) throws Exception {
        SpringTemplateEngine realEngine = new SpringTemplateEngine();
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        realEngine.setTemplateResolver(resolver);

        EmailServiceImpl service = new EmailServiceImpl();
        ReflectionTestUtils.setField(service, "mailHost", "smtp.example.com");
        ReflectionTestUtils.setField(service, "fromAddress", "sender@example.com");
        ReflectionTestUtils.setField(service, "mailSender", mailSender);
        ReflectionTestUtils.setField(service, "templateEngine", realEngine);

        MimeMessage message = new MimeMessage((jakarta.mail.Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);
        service.sendTemplateMailSync("to@example.com", template, code);
        return extractText(message);
    }

    private void assertRenderedCaptchaHtml(String html, String code) {
        String visible = html.replaceAll("(?s)<!--.*?-->", "");
        assertThat(visible).contains(code);
        assertThat(visible).doesNotContain("${code}", "${rotateDeg}", "th:text", "th:style");
        Matcher matcher = Pattern.compile(
                "transform:rotate\\((-?[1-6])deg\\); -webkit-transform:rotate\\((-?[1-6])deg\\);").matcher(visible);
        assertThat(matcher.find()).isTrue();
        assertThat(matcher.group(1)).isEqualTo(matcher.group(2));
        assertThat(matcher.group(1)).isNotEqualTo("0");
    }

    private Context captureTemplateContext(String expectedTemplatePath) {
        ArgumentCaptor<Context> captor = ArgumentCaptor.forClass(Context.class);
        verify(templateEngine).process(eq(expectedTemplatePath), captor.capture());
        return captor.getValue();
    }

    private String extractText(Part part) throws Exception {
        Object content = part.getContent();
        if (content instanceof String text) {
            return text;
        }
        if (content instanceof MimeMultipart multipart) {
            return extractText(multipart.getBodyPart(0));
        }
        return content.toString();
    }
}
