package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizFridgeType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_fridge_type_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class BizFridgeTypeRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Autowired
    private BizFridgeTypeRepository fridgeTypeRepository;

    @Test
    void shouldQueryOnlyActiveFridgeTypesInIdOrder() {
        BizFridgeType first = saveType("家用冰箱", false);
        BizFridgeType second = saveType("车载冰箱", false);
        BizFridgeType deleted = saveType("已删除冰箱", true);

        assertThat(fridgeTypeRepository.findByIdAndIsDeletedFalse(first.getId())).isPresent();
        assertThat(fridgeTypeRepository.findByIdAndIsDeletedFalse(deleted.getId())).isEmpty();
        assertThat(fridgeTypeRepository.findAllByIsDeletedFalse())
                .extracting(BizFridgeType::getId)
                .containsExactly(first.getId(), second.getId());
    }

    private BizFridgeType saveType(String name, boolean deleted) {
        return fridgeTypeRepository.save(BizFridgeType.builder()
                .typeName(name)
                .createTime(BASE_TIME)
                .isDeleted(deleted)
                .build());
    }
}
