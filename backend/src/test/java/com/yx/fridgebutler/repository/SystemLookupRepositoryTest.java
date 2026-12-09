package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.SysConfig;
import com.yx.fridgebutler.entity.SysRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_lookup_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class SystemLookupRepositoryTest {

    @Autowired
    private SysConfigRepository configRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    @Test
    void shouldQueryConfigurationAndRoleByUniqueKeys() {
        SysConfig config = configRepository.save(SysConfig.builder()
                .configKey("site.name")
                .configValue("智鲜·引擎")
                .description("站点名称")
                .build());
        SysRole role = roleRepository.save(SysRole.builder()
                .roleName("管理员")
                .roleCode("ADMIN")
                .isDeleted(false)
                .build());

        assertThat(configRepository.findByConfigKey("site.name"))
                .isPresent()
                .get()
                .extracting(SysConfig::getId)
                .isEqualTo(config.getId());
        assertThat(configRepository.findByConfigKey("missing")).isEmpty();
        assertThat(roleRepository.findByRoleCode("ADMIN"))
                .isPresent()
                .get()
                .extracting(SysRole::getId)
                .isEqualTo(role.getId());
        assertThat(roleRepository.findByRoleCode("MISSING")).isEmpty();
    }
}
