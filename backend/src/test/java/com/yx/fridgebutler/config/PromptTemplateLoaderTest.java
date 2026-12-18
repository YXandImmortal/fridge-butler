package com.yx.fridgebutler.config;

import com.yx.fridgebutler.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * PromptTemplateLoader 外部目录覆盖、刷新行为与必需模板自检测试。
 */
class PromptTemplateLoaderTest {

    @TempDir
    Path tempDir;

    @Test
    void loadsBuiltInClasspathPromptsWhenExternalDirIsBlank() {
        PromptTemplateLoader loader = createLoader("");
        loader.init();

        assertThat(loader.getPrompt("intent-recognition")).isNotBlank();
        assertThat(loader.getPrompt("general-chat")).isNotBlank();
        assertThat(loader.getPrompt("missing-key")).isNull();
    }

    @Test
    void builtInPromptsContainAllRequiredKeys() {
        PromptTemplateLoader loader = createLoader("");
        loader.init();

        assertThat(PromptTemplateLoader.requiredKeys())
                .hasSize(14)
                .allSatisfy(key -> assertThat(loader.getPrompt(key))
                        .as("内置提示词 %s", key)
                        .isNotBlank());
    }

    @Test
    void getRequiredPromptThrowsWhenKeyMissingOrBlank() {
        PromptTemplateLoader loader = createLoader("");
        loader.init();

        assertThatThrownBy(() -> loader.getRequiredPrompt("missing-key"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("missing-key");

        ReflectionTestUtils.setField(loader, "prompts", Map.of("blank-key", "   "));
        assertThat(loader.getPrompt("blank-key")).isNull();
        assertThatThrownBy(() -> loader.getRequiredPrompt("blank-key"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("blank-key");
    }

    @Test
    void externalDirOverridesSameKeyAndAddsNewKey() throws IOException {
        writePrompt(tempDir, "intent-recognition.md", "外部覆盖版本");
        writePrompt(tempDir, "custom-only.md", "外部新增模板");
        writePrompt(tempDir, "ignored.txt", "非 md 文件不加载");
        Path subDir = Files.createDirectory(tempDir.resolve("sub"));
        writePrompt(subDir, "nested.md", "子目录不加载");

        PromptTemplateLoader loader = createLoader(tempDir.toString());
        loader.init();

        assertThat(loader.getPrompt("intent-recognition")).isEqualTo("外部覆盖版本");
        assertThat(loader.getPrompt("custom-only")).isEqualTo("外部新增模板");
        assertThat(loader.getPrompt("nested")).isNull();
        assertThat(loader.getPrompt("ignored")).isNull();
        assertThat(loader.getPrompt("general-chat")).isNotBlank();
    }

    @Test
    void refreshPicksUpExternalChangesAndDeletionFallsBackToBuiltIn() throws IOException {
        PromptTemplateLoader baseline = createLoader("");
        baseline.init();
        String builtInPrompt = baseline.getPrompt("intent-recognition");
        assertThat(builtInPrompt).isNotBlank();

        Path file = tempDir.resolve("intent-recognition.md");
        writePrompt(tempDir, "intent-recognition.md", "第一版外部内容");
        PromptTemplateLoader loader = createLoader(tempDir.toString());
        loader.refresh();
        assertThat(loader.getPrompt("intent-recognition")).isEqualTo("第一版外部内容");

        writePrompt(tempDir, "intent-recognition.md", "第二版外部内容");
        loader.refresh();
        assertThat(loader.getPrompt("intent-recognition")).isEqualTo("第二版外部内容");

        Files.delete(file);
        loader.refresh();
        assertThat(loader.getPrompt("intent-recognition")).isEqualTo(builtInPrompt);
    }

    @Test
    void blankExternalFileDoesNotOverrideBuiltInOrCreateNewKey() throws IOException {
        writePrompt(tempDir, "intent-recognition.md", "   \n");
        writePrompt(tempDir, "blank-only.md", " \t ");

        PromptTemplateLoader loader = createLoader(tempDir.toString());
        loader.refresh();

        assertThat(loader.getPrompt("intent-recognition")).isNotBlank();
        assertThat(loader.getPrompt("blank-only")).isNull();
    }

    @Test
    void missingOrNonDirectoryExternalPathKeepsBuiltInPrompts() throws IOException {
        PromptTemplateLoader missingDir = createLoader(tempDir.resolve("not-exists").toString());
        missingDir.refresh();
        assertThat(missingDir.getPrompt("intent-recognition")).isNotBlank();

        Path fileAsDir = tempDir.resolve("file.txt");
        Files.writeString(fileAsDir, "x", StandardCharsets.UTF_8);
        PromptTemplateLoader nonDir = createLoader(fileAsDir.toString());
        nonDir.refresh();
        assertThat(nonDir.getPrompt("intent-recognition")).isNotBlank();
    }

    private PromptTemplateLoader createLoader(String externalDir) {
        PromptTemplateLoader loader = new PromptTemplateLoader();
        ReflectionTestUtils.setField(loader, "externalDir", externalDir);
        return loader;
    }

    private void writePrompt(Path dir, String filename, String content) throws IOException {
        Files.writeString(dir.resolve(filename), content, StandardCharsets.UTF_8);
    }
}
