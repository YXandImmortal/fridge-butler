package com.yx.fridgebutler.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PromptTemplateLoader 外部目录覆盖与刷新行为测试。
 */
class PromptTemplateLoaderTest {

    @TempDir
    Path tempDir;

    @Test
    void loadsBuiltInClasspathPromptsWhenExternalDirIsBlank() {
        PromptTemplateLoader loader = createLoader("");
        loader.init();

        assertThat(loader.getPrompt("intent-recognition", "fallback"))
                .isNotBlank().isNotEqualTo("fallback");
        assertThat(loader.getPrompt("general-chat", "fallback"))
                .isNotBlank().isNotEqualTo("fallback");
        assertThat(loader.getPrompt("missing-key", "fallback")).isEqualTo("fallback");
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

        assertThat(loader.getPrompt("intent-recognition", "fallback")).isEqualTo("外部覆盖版本");
        assertThat(loader.getPrompt("custom-only", "fallback")).isEqualTo("外部新增模板");
        assertThat(loader.getPrompt("nested", "fallback")).isEqualTo("fallback");
        assertThat(loader.getPrompt("ignored", "fallback")).isEqualTo("fallback");
        assertThat(loader.getPrompt("general-chat", "fallback"))
                .isNotBlank().isNotEqualTo("fallback");
    }

    @Test
    void refreshPicksUpExternalChangesAndDeletionFallsBackToBuiltIn() throws IOException {
        PromptTemplateLoader baseline = createLoader("");
        baseline.init();
        String builtInPrompt = baseline.getPrompt("intent-recognition", null);
        assertThat(builtInPrompt).isNotBlank();

        Path file = tempDir.resolve("intent-recognition.md");
        writePrompt(tempDir, "intent-recognition.md", "第一版外部内容");
        PromptTemplateLoader loader = createLoader(tempDir.toString());
        loader.refresh();
        assertThat(loader.getPrompt("intent-recognition", "fallback")).isEqualTo("第一版外部内容");

        writePrompt(tempDir, "intent-recognition.md", "第二版外部内容");
        loader.refresh();
        assertThat(loader.getPrompt("intent-recognition", "fallback")).isEqualTo("第二版外部内容");

        Files.delete(file);
        loader.refresh();
        assertThat(loader.getPrompt("intent-recognition", "fallback")).isEqualTo(builtInPrompt);
    }

    @Test
    void blankExternalFileDoesNotOverrideBuiltInOrCreateNewKey() throws IOException {
        writePrompt(tempDir, "intent-recognition.md", "   \n");
        writePrompt(tempDir, "blank-only.md", " \t ");

        PromptTemplateLoader loader = createLoader(tempDir.toString());
        loader.refresh();

        assertThat(loader.getPrompt("intent-recognition", "fallback"))
                .isNotBlank().isNotEqualTo("fallback");
        assertThat(loader.getPrompt("blank-only", "fallback")).isEqualTo("fallback");
    }

    @Test
    void missingOrNonDirectoryExternalPathKeepsBuiltInPrompts() throws IOException {
        PromptTemplateLoader missingDir = createLoader(tempDir.resolve("not-exists").toString());
        missingDir.refresh();
        assertThat(missingDir.getPrompt("intent-recognition", "fallback"))
                .isNotBlank().isNotEqualTo("fallback");

        Path fileAsDir = tempDir.resolve("file.txt");
        Files.writeString(fileAsDir, "x", StandardCharsets.UTF_8);
        PromptTemplateLoader nonDir = createLoader(fileAsDir.toString());
        nonDir.refresh();
        assertThat(nonDir.getPrompt("intent-recognition", "fallback"))
                .isNotBlank().isNotEqualTo("fallback");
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
