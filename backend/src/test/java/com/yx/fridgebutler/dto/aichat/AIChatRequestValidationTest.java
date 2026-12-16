package com.yx.fridgebutler.dto.aichat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class AIChatRequestValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidatorFactory() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    @Test
    void shouldAcceptBoundaryValues() {
        AIChatRequest request = AIChatRequest.builder()
                .message("a".repeat(2000))
                .history(history(20))
                .attachments(attachments(10))
                .build();

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void shouldAllowEmptyMessageWhenAttachmentsPresent() {
        AIChatRequest request = AIChatRequest.builder()
                .message("")
                .attachments(attachments(1))
                .build();

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void shouldRejectNullMessage() {
        AIChatRequest request = AIChatRequest.builder().message(null).build();

        Set<ConstraintViolation<AIChatRequest>> violations = validator.validate(request);

        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .contains("消息内容不能为 null");
    }

    @Test
    void shouldRejectOverlongMessage() {
        AIChatRequest request = AIChatRequest.builder()
                .message("a".repeat(2001))
                .build();

        Set<ConstraintViolation<AIChatRequest>> violations = validator.validate(request);

        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage())
                .isEqualTo("消息内容长度不能超过2000个字符");
    }

    @Test
    void shouldRejectOverLimitHistoryAndAttachments() {
        AIChatRequest request = AIChatRequest.builder()
                .message("你好")
                .history(history(21))
                .attachments(attachments(11))
                .build();

        Set<ConstraintViolation<AIChatRequest>> violations = validator.validate(request);

        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .containsExactlyInAnyOrder("历史消息不能超过20条", "附件数量不能超过10个");
    }

    private List<AIChatHistoryMessage> history(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> AIChatHistoryMessage.builder()
                        .role("user")
                        .content("history-" + i)
                        .build())
                .toList();
    }

    private List<AIChatAttachment> attachments(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> AIChatAttachment.builder()
                        .type("fridge")
                        .id((long) i)
                        .name("冰箱" + i)
                        .build())
                .toList();
    }
}
