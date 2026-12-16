package com.yx.fridgebutler.dto.gamification;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AchievementSettingsUpdateRequestValidationTest {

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
    void shouldRejectRequestWithoutAnySetting() {
        AchievementSettingsUpdateRequest request = new AchievementSettingsUpdateRequest();

        Set<ConstraintViolation<AchievementSettingsUpdateRequest>> violations = validator.validate(request);

        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getMessage()).isEqualTo("至少需要设置一项成就设置");
    }

    @Test
    void shouldAcceptRequestWithAnySingleSetting() {
        AchievementSettingsUpdateRequest panelHidden = AchievementSettingsUpdateRequest.builder()
                .panelHidden(false)
                .build();
        AchievementSettingsUpdateRequest autoProtect = AchievementSettingsUpdateRequest.builder()
                .autoStreakProtect(true)
                .build();
        AchievementSettingsUpdateRequest notify = AchievementSettingsUpdateRequest.builder()
                .streakProtectNotify(false)
                .build();

        assertThat(validator.validate(panelHidden)).isEmpty();
        assertThat(validator.validate(autoProtect)).isEmpty();
        assertThat(validator.validate(notify)).isEmpty();
    }
}
