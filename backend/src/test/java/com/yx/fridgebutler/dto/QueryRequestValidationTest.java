package com.yx.fridgebutler.dto;

import com.yx.fridgebutler.dto.admin.ActivationKeyQueryRequest;
import com.yx.fridgebutler.dto.admin.AdminLogQueryRequest;
import com.yx.fridgebutler.dto.admin.AdminUserQueryRequest;
import com.yx.fridgebutler.dto.admin.ImportantNoticeQueryRequest;
import com.yx.fridgebutler.dto.gamification.ExpLogQueryRequest;
import com.yx.fridgebutler.dto.notification.NotificationListQueryRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

import static org.assertj.core.api.Assertions.assertThat;

class QueryRequestValidationTest {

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
    void adminUserQueryShouldEnforcePaginationBounds() {
        assertPaginationRules(AdminUserQueryRequest::new,
                AdminUserQueryRequest::getPage, AdminUserQueryRequest::getSize,
                AdminUserQueryRequest::setPage, AdminUserQueryRequest::setSize, 10);
    }

    @Test
    void adminLogQueryShouldEnforcePaginationBounds() {
        assertPaginationRules(AdminLogQueryRequest::new,
                AdminLogQueryRequest::getPage, AdminLogQueryRequest::getSize,
                AdminLogQueryRequest::setPage, AdminLogQueryRequest::setSize, 20);
    }

    @Test
    void activationKeyQueryShouldEnforcePaginationBounds() {
        assertPaginationRules(ActivationKeyQueryRequest::new,
                ActivationKeyQueryRequest::getPage, ActivationKeyQueryRequest::getSize,
                ActivationKeyQueryRequest::setPage, ActivationKeyQueryRequest::setSize, 10);
    }

    @Test
    void importantNoticeQueryShouldEnforcePaginationBounds() {
        assertPaginationRules(ImportantNoticeQueryRequest::new,
                ImportantNoticeQueryRequest::getPage, ImportantNoticeQueryRequest::getSize,
                ImportantNoticeQueryRequest::setPage, ImportantNoticeQueryRequest::setSize, 10);
    }

    @Test
    void notificationListQueryShouldEnforcePaginationBounds() {
        assertPaginationRules(NotificationListQueryRequest::new,
                NotificationListQueryRequest::getPage, NotificationListQueryRequest::getSize,
                NotificationListQueryRequest::setPage, NotificationListQueryRequest::setSize, 20);
    }

    @Test
    void expLogQueryShouldEnforcePaginationBounds() {
        assertPaginationRules(ExpLogQueryRequest::new,
                ExpLogQueryRequest::getPage, ExpLogQueryRequest::getSize,
                ExpLogQueryRequest::setPage, ExpLogQueryRequest::setSize, 20);
    }

    private <T> void assertPaginationRules(Supplier<T> supplier,
                                           ToIntFunction<T> pageGetter,
                                           ToIntFunction<T> sizeGetter,
                                           BiConsumer<T, Integer> pageSetter,
                                           BiConsumer<T, Integer> sizeSetter,
                                           int defaultSize) {
        T request = supplier.get();
        assertThat(pageGetter.applyAsInt(request)).isEqualTo(1);
        assertThat(sizeGetter.applyAsInt(request)).isEqualTo(defaultSize);
        assertThat(validator.validate(request)).isEmpty();

        pageSetter.accept(request, 0);
        assertSingleViolation(request, "page");
        pageSetter.accept(request, null);
        assertSingleViolation(request, "page");
        pageSetter.accept(request, 1);

        sizeSetter.accept(request, 0);
        assertSingleViolation(request, "size");
        sizeSetter.accept(request, 101);
        assertSingleViolation(request, "size");
        sizeSetter.accept(request, null);
        assertSingleViolation(request, "size");
        sizeSetter.accept(request, 100);
        assertThat(validator.validate(request)).isEmpty();
    }

    private <T> void assertSingleViolation(T request, String property) {
        Set<ConstraintViolation<T>> violations = validator.validate(request);
        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getPropertyPath().toString()).isEqualTo(property);
    }
}
