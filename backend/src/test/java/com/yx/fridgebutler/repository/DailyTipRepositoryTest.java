package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.SysDailyTip;
import com.yx.fridgebutler.enums.DailyTipType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_daily_tip_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class DailyTipRepositoryTest {

    @Autowired
    private DailyTipRepository dailyTipRepository;

    @Test
    void shouldPersistEnumAndQueryTipByDate() {
        LocalDate tipDate = LocalDate.of(2026, 12, 9);
        SysDailyTip saved = dailyTipRepository.save(SysDailyTip.builder()
                .tipType(DailyTipType.FACT)
                .emoji("❄️")
                .title("冰箱冷知识")
                .content("测试内容")
                .tipDate(tipDate)
                .createTime(Instant.parse("2026-12-09T00:00:00Z"))
                .build());

        assertThat(dailyTipRepository.findByTipDate(tipDate))
                .isPresent()
                .get()
                .satisfies(tip -> {
                    assertThat(tip.getId()).isEqualTo(saved.getId());
                    assertThat(tip.getTipType()).isEqualTo(DailyTipType.FACT);
                });
        assertThat(dailyTipRepository.existsByTipDate(tipDate)).isTrue();
        assertThat(dailyTipRepository.existsByTipDate(tipDate.plusDays(1))).isFalse();
    }
}
