package com.yx.fridgebutler.controller;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.yx.fridgebutler.dto.purchase.PurchasePlanCreateRequest;
import com.yx.fridgebutler.enums.PurchasePlanSource;
import com.yx.fridgebutler.service.PurchasePlanService;
import com.yx.fridgebutler.vo.Result;
import com.yx.fridgebutler.vo.purchase.PurchasePlanVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchasePlanControllerTest {

    @Mock
    private PurchasePlanService purchasePlanService;

    @InjectMocks
    private PurchasePlanController purchasePlanController;

    @Test
    void createPlanLogsFridgeIdLabelInsteadOfUserId() {
        PurchasePlanVO result = PurchasePlanVO.builder()
                .id(10L)
                .fridgeId(20L)
                .build();
        when(purchasePlanService.createPlan(
                any(PurchasePlanCreateRequest.class), eq(PurchasePlanSource.MANUAL_CREATE)))
                .thenReturn(result);
        Logger logger = (Logger) LoggerFactory.getLogger(PurchasePlanController.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            Result<PurchasePlanVO> response = purchasePlanController.createPlan(new PurchasePlanCreateRequest());

            assertThat(response.getCode()).isEqualTo(200);
            assertThat(response.getData()).isSameAs(result);
            assertThat(appender.list)
                    .extracting(ILoggingEvent::getFormattedMessage)
                    .anyMatch(message -> message.contains("方案ID：10") && message.contains("冰箱ID：20"))
                    .noneMatch(message -> message.contains("用户ID"));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
