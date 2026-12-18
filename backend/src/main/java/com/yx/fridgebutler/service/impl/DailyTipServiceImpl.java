package com.yx.fridgebutler.service.impl;

import cn.hutool.json.JSONUtil;
import com.yx.fridgebutler.dto.dailytip.DailyTipGenerateResult;
import com.yx.fridgebutler.entity.SysDailyTip;
import com.yx.fridgebutler.enums.DailyTipType;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.DailyTipRepository;
import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.service.AiModelService;
import com.yx.fridgebutler.service.DailyTipService;
import com.yx.fridgebutler.util.AiResponseUtils;
import com.yx.fridgebutler.vo.dailytip.DailyTipVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * 每日小贴士服务实现类。
 */
@Slf4j
@Service
public class DailyTipServiceImpl implements DailyTipService {

    /**
     * 上海时区。
     */
    private static final ZoneId ZONE_ID_SHANGHAI = ZoneId.of("Asia/Shanghai");
    /**
     * 日期格式化器，格式为 yyyy-MM-dd。
     */
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    /**
     * 星期格式化器。
     */
    private static final DateTimeFormatter WEEKDAY_FORMATTER = DateTimeFormatter.ofPattern("EEEE");
    /**
     * 小贴士类型列表，用于随机选择生成类型。
     */
    private static final List<DailyTipType> TIP_TYPES = List.of(DailyTipType.FACT, DailyTipType.TIP, DailyTipType.JOKE, DailyTipType.RIDDLE);

    @Autowired
    private DailyTipRepository dailyTipRepository;

    @Autowired
    private PromptTemplateLoader promptLoader;

    @Autowired
    private AiModelService aiModelService;

    /**
     * 随机数生成器，用于随机选择小贴士类型。
     */
    private final Random random = new Random();

    /**
     * {@inheritDoc}
     * <p>优先查询数据库，不存在则实时生成并保存。</p>
     */
    @Override
    public DailyTipVO getTodayTip() {
        LocalDate today = LocalDate.now(ZONE_ID_SHANGHAI);
        Optional<SysDailyTip> optional = dailyTipRepository.findByTipDate(today);
        if (optional.isPresent()) {
            log.debug("命中数据库今日小贴士，date={}", today);
            return convertToVO(optional.get());
        }
        log.info("数据库中无今日小贴士，实时调用 AI 生成，date={}", today);
        SysDailyTip tip = generateAndSave(today);
        return convertToVO(tip);
    }

    /**
     * {@inheritDoc}
     * <p>用于定时任务，仅在不存在时才生成。</p>
     */
    @Override
    public boolean generateTodayTipIfAbsent() {
        LocalDate today = LocalDate.now(ZONE_ID_SHANGHAI);
        if (dailyTipRepository.existsByTipDate(today)) {
            log.info("今日小贴士已存在，跳过生成，date={}", today);
            return false;
        }
        generateAndSave(today);
        log.info("定时任务成功生成今日小贴士，date={}", today);
        return true;
    }

    /**
     * 调用 AI 生成小贴士并保存到数据库。
     * <p>首次调用 AI 后，如果 content 为空或解析失败，会自动重试一次；
     * 两次均失败则使用兜底内容。</p>
     *
     * @param date 目标日期
     * @return 保存后的实体
     */
    private SysDailyTip generateAndSave(LocalDate date) {
        DailyTipType type = TIP_TYPES.get(random.nextInt(TIP_TYPES.size()));
        String dateStr = date.format(DATE_FORMATTER);
        String weekday = date.format(WEEKDAY_FORMATTER);

        String userPrompt = String.format("今天是 %s（%s），请生成一条\"%s\"类别的冰箱每日小贴士。",
                dateStr, weekday, type.name());

        DailyTipGenerateResult result = null;
        String systemPrompt = null;
        try {
            systemPrompt = promptLoader.getRequiredPrompt("daily-tip");
        } catch (BusinessException e) {
            log.error("每日小贴士提示词模板缺失，跳过 AI 生成，date={}", date, e);
        }
        for (int attempt = 1; attempt <= 2 && systemPrompt != null; attempt++) {
            String response = aiModelService.chat(systemPrompt, userPrompt);
            log.info("每日小贴士 AI 第{}次响应，date={}，响应长度：{}", attempt, date, response == null ? 0 : response.length());
            result = parseResponse(response);
            if (result != null) {
                break;
            }
            log.warn("每日小贴士第{}次生成结果无效，准备重试，date={}", attempt, date);
        }

        if (result == null) {
            log.error("每日小贴士 AI 两次生成均无效，使用兜底内容，date={}", date);
            result = createFallbackResult(date);
        }

        ensureRequiredFields(result);

        SysDailyTip tip = SysDailyTip.builder()
                .tipType(resolveType(result.getType(), type))
                .emoji(truncate(result.getEmoji(), 10))
                .title(truncate(result.getTitle(), 20))
                .content(result.getContent())
                .tipDate(date)
                .answer(result.getAnswer())
                .createTime(Instant.now())
                .updateTime(Instant.now())
                .build();

        return dailyTipRepository.save(tip);
    }

    /**
     * 解析 AI 返回的 JSON 响应。
     * <p>仅在 JSON 解析成功且关键字段 {@code content} 非空时返回结果；
     * 否则返回 {@code null}，由上层决定是否重试或使用兜底。</p>
     *
     * @param response 原始 AI 响应
     * @return 解析后的结果；无效时返回 {@code null}
     */
    private DailyTipGenerateResult parseResponse(String response) {
        String cleaned = AiResponseUtils.cleanJsonResponse(response);
        if (cleaned.isBlank()) {
            log.warn("每日小贴士 AI 响应为空或清洗后无内容");
            return null;
        }
        try {
            DailyTipGenerateResult result = JSONUtil.toBean(cleaned, DailyTipGenerateResult.class);
            if (result == null) {
                log.warn("每日小贴士 JSON 解析结果为空，响应长度：{}", response == null ? 0 : response.length());
                return null;
            }
            if (result.getContent() == null || result.getContent().trim().isEmpty()) {
                log.warn("每日小贴士 AI 返回的 content 为空或缺失，响应长度：{}", response == null ? 0 : response.length());
                return null;
            }
            return result;
        } catch (Exception e) {
            log.warn("每日小贴士 JSON 解析失败，响应长度：{}", response == null ? 0 : response.length(), e);
            return null;
        }
    }

    /**
     * 创建兜底小贴士结果。
     *
     * @param date 目标日期
     * @return 兜底结果
     */
    private DailyTipGenerateResult createFallbackResult(LocalDate date) {
        DailyTipGenerateResult fallback = new DailyTipGenerateResult();
        fallback.setType("FACT");
        fallback.setEmoji("🧊");
        fallback.setTitle("冰箱小贴士");
        fallback.setContent("冰箱门不要频繁开关，每次开门冷气会流失约30%，既费电又影响保鲜效果。");
        fallback.setDate(date.format(DATE_FORMATTER));
        fallback.setAnswer("");
        return fallback;
    }

    /**
     * 确保关键字段（title、emoji、answer）不为空，避免前端展示异常。
     *
     * @param result AI 生成结果
     */
    private void ensureRequiredFields(DailyTipGenerateResult result) {
        if (result.getTitle() == null || result.getTitle().trim().isEmpty()) {
            result.setTitle("冰箱小贴士");
        }
        if (result.getEmoji() == null || result.getEmoji().trim().isEmpty()) {
            result.setEmoji("🧊");
        }
        if (result.getAnswer() == null) {
            result.setAnswer("");
        }
    }

    /**
     * 解析并校验类型，解析失败则使用后端随机选中的类型兜底。
     */
    private DailyTipType resolveType(String typeStr, DailyTipType fallback) {
        DailyTipType resolved = DailyTipType.fromString(typeStr);
        return resolved != null ? resolved : fallback;
    }

    /**
     * 截断字符串到指定长度。
     */
    private String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }

    /**
     * 将实体转换为 VO。
     */
    private DailyTipVO convertToVO(SysDailyTip tip) {
        return DailyTipVO.builder()
                .id(tip.getId())
                .type(tip.getTipType().name())
                .typeLabel(tip.getTipType().getLabel())
                .emoji(tip.getEmoji())
                .title(tip.getTitle())
                .content(tip.getContent())
                .date(tip.getTipDate().format(DATE_FORMATTER))
                .answer(tip.getAnswer() != null ? tip.getAnswer() : "")
                .build();
    }
}
