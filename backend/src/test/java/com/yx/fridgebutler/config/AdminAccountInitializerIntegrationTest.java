package com.yx.fridgebutler.config;

import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 管理员账号初始化、凭证文件与失败回滚集成测试。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:admin_account_initializer;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
        "jwt.expiration=3600000",
        "jwt.remember-me-expiration=2592000000",
        "spring.mail.host=localhost",
        "spring.mail.port=2525",
        "spring.mail.username=test",
        "spring.mail.password=test",
        "spring.mail.properties.mail.smtp.auth=false",
        "spring.mail.properties.mail.smtp.starttls.enable=false",
        "system.admin.auto-init.enabled=true",
        "system.admin.auto-init.accounts[0].username=",
        "system.admin.auto-init.accounts[0].role-code=SUPER_ADMIN",
        "system.data.init.enabled=false",
        "system.role.init.enabled=true",
        "system.badge.retrofit.enabled=false",
        "springdoc.api-docs.enabled=false",
        "springdoc.swagger-ui.enabled=false",
        "logging.level.com.yx.fridgebutler=WARN"
})
class AdminAccountInitializerIntegrationTest {

    @TempDir
    static Path tempDir;

    @DynamicPropertySource
    static void registerCredentialOutputDirectory(DynamicPropertyRegistry registry) {
        registry.add("system.admin.auto-init.output-dir", () -> tempDir.resolve("startup").toString());
    }

    @Autowired
    private AdminAccountInitializer initializer;

    @Autowired
    private AdminAutoInitProperties properties;

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        AdminAutoInitProperties.Account account = new AdminAutoInitProperties.Account();
        account.setUsername("admin");
        account.setRoleCode("SUPER_ADMIN");
        properties.setAccounts(List.of(account));
        properties.setFileName("admin-credentials.txt");
    }

    @AfterEach
    void tearDown() {
        userRepository.deleteAll();
    }

    @Test
    void shouldCreateAdminAndWriteMatchingCredentials() throws Exception {
        Path outputDir = tempDir.resolve("success");
        properties.setOutputDir(outputDir.toString());

        runInitializer();

        SysUser admin = userRepository.findByUsername("admin").orElseThrow();
        assertThat(admin.getIsActivated()).isTrue();
        assertThat(admin.getIsDeleted()).isFalse();
        assertThat(admin.getPasswordUpdatedAt()).isNull();
        assertThat(roleRepository.findById(admin.getRoleId()).orElseThrow().getRoleCode())
                .isEqualTo("SUPER_ADMIN");

        Path credentialsFile = outputDir.resolve("admin-credentials.txt");
        assertThat(credentialsFile).exists();
        String plainPassword = Files.readAllLines(credentialsFile).stream()
                .filter(line -> line.startsWith("密码: "))
                .map(line -> line.substring("密码: ".length()))
                .findFirst()
                .orElseThrow();
        assertThat(plainPassword).hasSize(16);
        assertThat(passwordEncoder.matches(plainPassword, admin.getPassword())).isTrue();
    }

    @Test
    void shouldRejectInvalidOutputDirectoryBeforeCreatingAdmin() throws Exception {
        Path outputFile = tempDir.resolve("not-a-directory");
        Files.writeString(outputFile, "invalid");
        properties.setOutputDir(outputFile.toString());

        assertThatThrownBy(this::runInitializer)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("管理员凭证输出目录不可用");

        assertThat(userRepository.count()).isZero();
    }

    @Test
    void shouldRollBackAdminWhenCredentialWriteFails() {
        Path outputDir = tempDir.resolve("rollback");
        properties.setOutputDir(outputDir.toString());
        properties.setFileName("missing/admin-credentials.txt");

        assertThatThrownBy(this::runInitializer)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("管理员凭证文件写入失败");

        assertThat(userRepository.count()).isZero();
        assertThat(userRepository.findByUsername("admin")).isEmpty();
    }

    @Test
    void shouldSkipInitializationWhenSuperAdminAlreadyExists() throws Exception {
        Path outputDir = tempDir.resolve("existing");
        properties.setOutputDir(outputDir.toString());
        runInitializer();
        String credentials = Files.readString(outputDir.resolve("admin-credentials.txt"));

        properties.setFileName("replacement-credentials.txt");
        runInitializer();

        assertThat(userRepository.count()).isOne();
        assertThat(outputDir.resolve("replacement-credentials.txt")).doesNotExist();
        assertThat(outputDir.resolve("admin-credentials.txt")).hasContent(credentials);
    }

    private void runInitializer() {
        initializer.run(new DefaultApplicationArguments());
    }
}
