package com.yx.fridgebutler.dto.admin;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SystemConfigUpdateRequestValidationTest {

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
    void shouldAcceptNullAndEmptyFields() {
        SystemConfigUpdateRequest request = new SystemConfigUpdateRequest();
        request.setAnnouncement(null);
        request.setSystemDescription(null);
        request.setAdminEmail(null);
        request.setRegisterOpen(null);

        assertThat(validator.validate(request)).isEmpty();

        request.setAdminEmail("");
        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void shouldAcceptValuesAtLengthBoundaries() {
        SystemConfigUpdateRequest request = new SystemConfigUpdateRequest();
        request.setAnnouncement("公".repeat(5000));
        request.setSystemDescription("简".repeat(2000));
        request.setAdminEmail("admin@example.com");
        request.setAiChatOpen(true);

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void shouldRejectOverlongTextFields() {
        SystemConfigUpdateRequest request = new SystemConfigUpdateRequest();
        request.setAnnouncement("公".repeat(5001));
        request.setSystemDescription("简".repeat(2001));

        Set<ConstraintViolation<SystemConfigUpdateRequest>> violations = validator.validate(request);

        assertThat(violations).hasSize(2);
        assertThat(violations).extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("announcement", "systemDescription");
    }

    @Test
    void shouldRejectInvalidAndOverlongAdminEmail() {
        SystemConfigUpdateRequest invalid = new SystemConfigUpdateRequest();
        invalid.setAdminEmail("admin@");

        Set<ConstraintViolation<SystemConfigUpdateRequest>> invalidViolations = validator.validate(invalid);
        assertThat(invalidViolations).hasSize(1);
        assertThat(invalidViolations.iterator().next().getMessage()).isEqualTo("邮箱格式不正确");

        SystemConfigUpdateRequest tooLong = new SystemConfigUpdateRequest();
        tooLong.setAdminEmail("a".repeat(101) + "@example.com");

        Set<ConstraintViolation<SystemConfigUpdateRequest>> longViolations = validator.validate(tooLong);
        assertThat(longViolations)
                .extracting(ConstraintViolation::getMessage)
                .contains("管理员邮箱长度不能超过100个字符");
    }
}
