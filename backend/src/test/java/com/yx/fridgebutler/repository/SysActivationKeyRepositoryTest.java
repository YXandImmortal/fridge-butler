package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.SysActivationKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_activation_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class SysActivationKeyRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private SysActivationKeyRepository activationKeyRepository;

    @Test
    void shouldQueryKeysByCodeKeywordAndStatus() {
        SysActivationKey unused = saveKey("KEY-UNUSED-0001", "UNUSED", "Alpha批次");
        SysActivationKey used = saveKey("KEY-USED-00001", "USED", "Beta批次");

        assertThat(activationKeyRepository.findByKeyCode(unused.getKeyCode()))
                .isPresent()
                .get()
                .extracting(SysActivationKey::getId)
                .isEqualTo(unused.getId());
        assertThat(activationKeyRepository.findByKeyCode("MISSING")).isEmpty();
        assertThat(activationKeyRepository.existsByKeyCode(used.getKeyCode())).isTrue();
        assertThat(activationKeyRepository.existsByKeyCode("MISSING")).isFalse();
        assertThat(activationKeyRepository.findByKeywordAndStatus(
                "Alpha", "UNUSED", PageRequest.of(0, 10)).getContent())
                .extracting(SysActivationKey::getId)
                .containsExactly(unused.getId());
        assertThat(activationKeyRepository.findByKeywordAndStatus(
                null, "USED", PageRequest.of(0, 10)).getContent())
                .extracting(SysActivationKey::getId)
                .containsExactly(used.getId());
        assertThat(activationKeyRepository.findByKeywordAndStatus(
                null, null, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);
        assertThat(activationKeyRepository.findByKeywordAndStatus(
                "不存在", null, PageRequest.of(0, 10)).getContent()).isEmpty();
    }

    private SysActivationKey saveKey(String keyCode, String status, String remark) {
        return activationKeyRepository.save(SysActivationKey.builder()
                .keyCode(keyCode)
                .status(status)
                .remark(remark)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .build());
    }
}
