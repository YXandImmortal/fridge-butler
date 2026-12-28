package com.yx.fridgebutler.config;

import com.yx.fridgebutler.enums.SceneTemplate;
import com.yx.fridgebutler.exception.BusinessException;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * AI 提示词模板加载器。
 * <p>内置模板从 {@code classpath:prompts/*.md} 加载；若配置了外部目录
 * {@code ai.prompts.external-dir}（环境变量 {@code AI_PROMPTS_DIR}），
 * 则额外加载该目录下的 {@code *.md} 文件并覆盖同名内置模板，未覆盖的 key 继续使用内置版本。</p>
 * <p>使用方式：将 {@code .md} 文件放入 {@code src/main/resources/prompts/} 目录作为内置模板，
 * 或放入外部覆盖目录；文件名（不含扩展名）即为模板 key。</p>
 * <p>生效时机：外部覆盖目录中的文件修改后最多 60 秒自动生效；内置模板在应用启动时从 classpath 读取，
 * 修改后需要重新构建并重启服务。</p>
 * <p>必需模板缺失时记录 ERROR 日志（只在缺失集合变化时记录），应用照常启动；
 * 对应 AI 功能在调用 {@link #getRequiredPrompt(String)} 时抛出业务异常并走各自的降级逻辑，
 * 不再使用硬编码兜底提示词。</p>
 */
@Slf4j
@Component
public class PromptTemplateLoader {

    /**
     * 内置提示词模板文件通配路径
     */
    private static final String PROMPTS_PATH = "classpath:prompts/*.md";

    /**
     * 必需的功能提示词 key（场景文件由 {@link SceneTemplate} 枚举补充）
     */
    private static final List<String> REQUIRED_PROMPT_KEYS = List.of(
            "intent-recognition",
            "general-chat",
            "recipe-recommendation",
            "calorie-calculation",
            "daily-tip",
            "item-recommendation",
            "item-image-recognition",
            "capacity-estimate-system",
            "purchase-daily-recommend",
            "purchase-special-generate",
            "purchase-settle-storage-location"
    );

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
     * 上一次自检得到的缺失 key，用于避免每 60 秒重复记录同一条 ERROR
     */
    private volatile Set<String> lastMissingKeys = Set.of();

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

        checkRequiredKeys(snapshot);
    }

    /**
     * 获取指定 key 的提示词模板。
     *
     * @param key 模板文件名（不含 .md 后缀），如 "intent-recognition"
     * @return 模板内容；不存在或为空白时返回 null
     */
    public String getPrompt(String key) {
        String prompt = prompts.get(key);
        return (prompt != null && !prompt.isBlank()) ? prompt : null;
    }

    /**
     * 获取必需的提示词模板，缺失或为空白时抛出业务异常。
     *
     * @param key 模板文件名（不含 .md 后缀）
     * @return 模板内容
     * @throws BusinessException 模板不存在或为空白
     */
    public String getRequiredPrompt(String key) {
        String prompt = getPrompt(key);
        if (prompt == null) {
            throw BusinessException.aiPromptTemplateMissing(key);
        }
        return prompt;
    }

    /**
     * 必需 key 自检：缺失集合发生变化时记录 ERROR，应用照常启动。
     */
    private void checkRequiredKeys(Map<String, String> snapshot) {
        Set<String> missing = new LinkedHashSet<>(requiredKeys());
        missing.removeAll(snapshot.keySet());
        if (missing.equals(lastMissingKeys)) {
            return;
        }
        lastMissingKeys = Set.copyOf(missing);
        if (!missing.isEmpty()) {
            log.error("缺少必需的提示词模板：{}，相关 AI 功能将不可用", String.join("、", missing));
        }
    }

    /**
     * 必需 key 清单：功能提示词加场景模板文件。
     */
    static List<String> requiredKeys() {
        List<String> keys = new ArrayList<>(REQUIRED_PROMPT_KEYS);
        for (SceneTemplate template : SceneTemplate.values()) {
            String file = template.getPromptFile();
            keys.add(file.endsWith(".md") ? file.substring(0, file.length() - 3) : file);
        }
        return keys;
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
