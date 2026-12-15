package com.yx.fridgebutler.config;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * AI 提示词模板加载器。
 * <p>内置模板从 {@code classpath:prompts/*.md} 加载；若配置了外部目录
 * {@code ai.prompts.external-dir}（环境变量 {@code AI_PROMPTS_DIR}），
 * 则额外加载该目录下的 {@code *.md} 文件并覆盖同名内置模板，未覆盖的 key 继续使用内置版本。</p>
 * <p>使用方式：将 {@code .md} 文件放入 {@code src/main/resources/prompts/} 目录作为内置模板，
 * 或放入外部覆盖目录；文件名（不含扩展名）即为模板 key。修改文件后最多 60 秒自动生效，无需重启服务。</p>
 */
@Slf4j
@Component
public class PromptTemplateLoader {

    /**
     * 内置提示词模板文件通配路径
     */
    private static final String PROMPTS_PATH = "classpath:prompts/*.md";

    /**
     * 外部提示词模板覆盖目录，为空时仅使用内置模板
     */
    @Value("${ai.prompts.external-dir:}")
    private String externalDir;

    /**
     * 已加载的提示词模板快照，key 为文件名（不含扩展名），value 为模板内容
     */
    private volatile Map<String, String> prompts = Map.of();

    /**
     * 资源路径解析器
     */
    private final PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();

    /**
     * 组件初始化：应用启动时立即加载提示词模板。
     */
    @PostConstruct
    public void init() {
        refresh();
    }

    /**
     * 定时刷新提示词模板，每 60 秒执行一次。
     * <p>先加载 classpath 内置模板，再加载外部目录中的同名覆盖模板；
     * 外部目录未配置、不存在或单个文件读取失败时继续使用内置/旧内容，不会清空已有缓存。</p>
     */
    @Scheduled(fixedRate = 60_000)
    public void refresh() {
        Map<String, String> builtIn;
        try {
            builtIn = loadClasspathTemplates();
        } catch (IOException e) {
            log.error("加载内置提示词模板失败，保留上次加载结果", e);
            return;
        }

        Map<String, String> merged = new LinkedHashMap<>(builtIn);
        int externalCount = 0;
        if (externalDir != null && !externalDir.isBlank()) {
            Path dir = Paths.get(externalDir.trim());
            if (Files.isDirectory(dir)) {
                Map<String, String> external;
                try {
                    external = loadExternalTemplates(dir);
                } catch (IOException e) {
                    log.error("加载外部提示词模板失败，保留上次加载结果：{}", dir, e);
                    return;
                }
                merged.putAll(external);
                externalCount = external.size();
            } else {
                log.debug("外部提示词目录不存在或不是目录，跳过外部覆盖：{}", dir);
            }
        }

        Map<String, String> snapshot = Map.copyOf(merged);
        Map<String, String> previous = this.prompts;
        if (!previous.equals(snapshot)) {
            this.prompts = snapshot;
            log.info("提示词模板刷新完成：共 {} 个（内置 {} 个，外部 {} 个），外部目录：{}",
                    snapshot.size(), builtIn.size(), externalCount,
                    externalDir != null && !externalDir.isBlank() ? externalDir : "未配置");
        } else {
            log.debug("提示词模板刷新完成，内容无变化，共 {} 个", snapshot.size());
        }
    }

    /**
     * 获取指定 key 的提示词模板。
     *
     * @param key      模板文件名（不含 .md 后缀），如 "intent-recognition"
     * @param fallback 当模板不存在或为空时的兜底默认值
     * @return 模板内容；若模板不存在则返回 fallback，保证服务可用性
     */
    public String getPrompt(String key, String fallback) {
        String prompt = prompts.get(key);
        return (prompt != null && !prompt.isBlank()) ? prompt : fallback;
    }

    /**
     * 加载 classpath 下的内置提示词模板。
     */
    private Map<String, String> loadClasspathTemplates() throws IOException {
        Resource[] resources = resolver.getResources(PROMPTS_PATH);
        if (resources.length == 0) {
            log.debug("未找到 prompts 目录下的 .md 文件");
            return Map.of();
        }
        Map<String, String> loaded = new LinkedHashMap<>();
        for (Resource resource : resources) {
            if (!resource.isReadable()) {
                continue;
            }
            String key = extractKey(resource.getFilename());
            if (key.isBlank()) {
                continue;
            }
            String content = readContent(resource);
            if (!content.isBlank()) {
                loaded.putIfAbsent(key, content);
            }
        }
        return loaded;
    }

    /**
     * 加载外部覆盖目录下的 *.md 模板（不递归子目录，忽略空白文件和空白内容）。
     */
    private Map<String, String> loadExternalTemplates(Path dir) throws IOException {
        List<Path> files;
        try (Stream<Path> stream = Files.list(dir)) {
            files = stream
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".md"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
        }
        Map<String, String> loaded = new LinkedHashMap<>();
        for (Path file : files) {
            String key = extractKey(file.getFileName().toString());
            if (key.isBlank()) {
                continue;
            }
            try {
                String content = Files.readString(file, StandardCharsets.UTF_8);
                if (!content.isBlank()) {
                    loaded.put(key, content);
                }
            } catch (IOException e) {
                log.warn("读取外部提示词模板失败：{}", file, e);
            }
        }
        return loaded;
    }

    /**
     * 从资源文件名中提取 key（去掉 .md 后缀）。
     */
    private String extractKey(String filename) {
        if (filename == null || filename.isBlank()) {
            return "";
        }
        int dotIndex = filename.lastIndexOf('.');
        return dotIndex > 0 ? filename.substring(0, dotIndex) : filename;
    }

    /**
     * 读取资源内容。使用 InputStream 以兼容 jar 包部署。
     */
    private String readContent(Resource resource) {
        try (InputStream is = resource.getInputStream()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.warn("读取提示词模板失败：{}", resource.getFilename(), e);
            return "";
        }
    }
}
