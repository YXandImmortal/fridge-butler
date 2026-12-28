package com.yx.fridgebutler.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.dto.aimodel.AiModelChatContentPart;
import com.yx.fridgebutler.dto.aimodel.AiModelChatMessage;
import com.yx.fridgebutler.dto.aimodel.AiModelChatRequest;
import com.yx.fridgebutler.vo.item.ItemImageRecognitionItemVO;
import com.yx.fridgebutler.vo.item.ItemImageRecognitionVO;
import com.yx.fridgebutler.vo.item.ItemRecommendationVO;
import com.yx.fridgebutler.entity.BizItemCategory;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.BizUnitType;
import com.yx.fridgebutler.enums.AiScene;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.BizItemCategoryRepository;
import com.yx.fridgebutler.repository.BizItemUnitRepository;
import com.yx.fridgebutler.repository.BizUnitTypeRepository;
import com.yx.fridgebutler.service.AiModelService;
import com.yx.fridgebutler.service.ItemIntelligenceService;
import com.yx.fridgebutler.util.AiResponseUtils;
import com.yx.fridgebutler.util.UserContextUtil;
import com.yx.fridgebutler.util.UserDailyQuotaLimiter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 物品智能推荐服务实现类。
 * <p>调用 AI，结合系统预设及用户自定义的分类、单位数据，为用户输入的物品名称生成推荐，
 * 并支持从图片中识别物品。</p>
 */
@Slf4j
@Service
public class ItemIntelligenceServiceImpl implements ItemIntelligenceService {

    /**
     * 物品推荐 Prompt 模板 key。
     */
    private static final String PROMPT_KEY = "item-recommendation";

    /**
     * 图片识别 Prompt 模板 key。
     */
    private static final String IMAGE_PROMPT_KEY = "item-image-recognition";

    /**
     * 单张图片解码后的最大字节数。
     */
    private static final int MAX_IMAGE_BYTES = 4 * 1024 * 1024;

    /**
     * 单次识别返回的物品数量上限。
     */
    private static final int MAX_RECOGNIZED_ITEMS = 20;

    /**
     * 允许的图片 MIME 类型。
     */
    private static final Set<String> SUPPORTED_IMAGE_MIME_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    /**
     * data URI 中 base64 数据的分隔标记。
     */
    private static final String BASE64_MARKER = ";base64,";

    /**
     * 物品名称最大长度，与入库请求校验保持一致。
     */
    private static final int MAX_ITEM_NAME_LENGTH = 50;

    /**
     * 存储位置最大长度，与入库请求校验保持一致。
     */
    private static final int MAX_STORAGE_LOCATION_LENGTH = 50;

    /**
     * 备注最大长度，与入库请求校验保持一致。
     */
    private static final int MAX_REMARK_LENGTH = 255;

    /**
     * 保质期天数上限（10 年）。
     */
    private static final int MAX_SHELF_LIFE_DAYS = 3650;

    /**
     * 数量下限，与入库请求校验保持一致。
     */
    private static final BigDecimal MIN_ITEM_NUM = new BigDecimal("0.01");

    /**
     * 数量上限。
     */
    private static final BigDecimal MAX_ITEM_NUM = new BigDecimal("99999");

    @Autowired
    private AiModelService aiModelService;

    @Autowired
    private PromptTemplateLoader promptLoader;

    @Autowired
    private BizItemCategoryRepository categoryRepository;

    @Autowired
    private BizItemUnitRepository unitRepository;

    @Autowired
    private BizUnitTypeRepository unitTypeRepository;

    @Autowired
    private UserDailyQuotaLimiter imageQuotaLimiter;

    /** {@inheritDoc} */
    @Override
    public ItemRecommendationVO recommend(String itemName, Long fridgeId) {
        Long currentUserId = UserContextUtil.getCurrentUserId();
        log.info("AI 推荐物品，用户ID：{}，冰箱ID：{}，物品名称：{}", currentUserId, fridgeId, itemName);

        UserTaxonomy taxonomy = loadTaxonomy(currentUserId);

        try {
            String systemPrompt = buildSystemPrompt(taxonomy);
            List<AiModelChatMessage> messages = List.of(
                    AiModelChatMessage.builder().role("system").content(systemPrompt).build(),
                    AiModelChatMessage.builder().role("user").content(itemName).build()
            );

            AiModelChatRequest request = AiModelChatRequest.builder()
                    .messages(messages)
                    .temperature(0.1)
                    .responseFormat(Map.of("type", "json_object"))
                    .build();

            String response = aiModelService.chat(request);
            log.debug("AI 推荐响应长度：{}", response == null ? 0 : response.length());
            return parseRecommendationResponse(response, itemName, taxonomy);
        } catch (Exception e) {
            log.warn("AI 推荐物品失败，降级返回空推荐，物品名称：{}", itemName, e);
            return invalidResult(itemName, "AI 推荐服务暂不可用，请手动填写");
        }
    }

    /** {@inheritDoc} */
    @Override
    public ItemImageRecognitionVO recognizeImage(String imageBase64, String imageMimeType, Long fridgeId) {
        Long currentUserId = UserContextUtil.getCurrentUserId();
        log.info("AI 图片识别，用户ID：{}，冰箱ID：{}", currentUserId, fridgeId);

        ImagePayload payload = parseImagePayload(imageBase64, imageMimeType);
        if (!imageQuotaLimiter.tryAcquire(currentUserId)) {
            throw BusinessException.itemImageQuotaExceeded(imageQuotaLimiter.getDailyLimit());
        }

        try {
            UserTaxonomy taxonomy = loadTaxonomy(currentUserId);
            List<AiModelChatMessage> messages = List.of(
                    AiModelChatMessage.builder()
                            .role("system")
                            .content(buildImageSystemPrompt(taxonomy))
                            .build(),
                    AiModelChatMessage.builder()
                            .role("user")
                            .parts(List.of(
                                    AiModelChatContentPart.ofText("请识别这张图片中可以放入冰箱保存的物品，按输出格式返回 JSON。"),
                                    AiModelChatContentPart.ofImage(payload.dataUri())
                            ))
                            .build()
            );

            AiModelChatRequest request = AiModelChatRequest.builder()
                    .messages(messages)
                    .temperature(0.1)
                    .responseFormat(Map.of("type", "json_object"))
                    .scene(AiScene.VISION)
                    .build();

            String response = aiModelService.chat(request);
            log.debug("AI 图片识别响应长度：{}", response == null ? 0 : response.length());
            return parseImageRecognitionResponse(response, taxonomy);
        } catch (BusinessException e) {
            // 配置或调用失败不占用用户额度；配置类错误直接回传原因，便于用户知道要补什么
            imageQuotaLimiter.refund(currentUserId);
            log.warn("AI 图片识别失败，降级返回空结果，用户ID：{}", currentUserId, e);
            return invalidImageResult(e.getMessage());
        } catch (Exception e) {
            imageQuotaLimiter.refund(currentUserId);
            log.warn("AI 图片识别失败，降级返回空结果，用户ID：{}", currentUserId, e);
            return invalidImageResult("图片识别服务暂不可用，请稍后重试");
        }
    }

    /**
     * 查询当前用户可用的分类与单位上下文。
     *
     * @param userId 当前用户 ID
     * @return 分类与单位上下文
     */
    private UserTaxonomy loadTaxonomy(Long userId) {
        List<BizItemCategory> categories = categoryRepository.findAllByOwner_IdOrSystemDefault(userId);
        List<BizItemUnit> units = unitRepository.findAllByOwner_IdOrSystemDefault(userId);

        // 批量查询单位类型，用于展示
        List<Long> unitTypeIds = units.stream()
                .map(BizItemUnit::getUnitTypeId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, BizUnitType> unitTypeMap = unitTypeRepository.findAllById(unitTypeIds).stream()
                .filter(t -> !Boolean.TRUE.equals(t.getIsDeleted()))
                .collect(Collectors.toMap(BizUnitType::getId, Function.identity()));

        // 构建 ID 到名称的映射，用于校验 AI 返回的 ID 是否有效
        Map<Long, String> validCategoryMap = categories.stream()
                .filter(c -> !Boolean.TRUE.equals(c.getIsDeleted()))
                .collect(Collectors.toMap(BizItemCategory::getId, BizItemCategory::getCategoryName));
        Map<Long, BizItemUnit> validUnitMap = units.stream()
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()))
                .collect(Collectors.toMap(BizItemUnit::getId, Function.identity()));

        return new UserTaxonomy(categories, units, unitTypeMap, validCategoryMap, validUnitMap);
    }

    /**
     * 构建物品推荐的系统提示词，将分类和单位列表注入模板。
     */
    private String buildSystemPrompt(UserTaxonomy taxonomy) {
        return promptLoader.getRequiredPrompt(PROMPT_KEY)
                .replace("{{categories}}", buildCategoriesText(taxonomy.categories()))
                .replace("{{units}}", buildUnitsText(taxonomy.units(), taxonomy.unitTypeMap()))
                .replace("{{today}}", LocalDate.now().toString());
    }

    /**
     * 构建图片识别的系统提示词，将分类和单位列表注入模板。
     */
    private String buildImageSystemPrompt(UserTaxonomy taxonomy) {
        return promptLoader.getRequiredPrompt(IMAGE_PROMPT_KEY)
                .replace("{{categories}}", buildCategoriesText(taxonomy.categories()))
                .replace("{{units}}", buildUnitsText(taxonomy.units(), taxonomy.unitTypeMap()))
                .replace("{{today}}", LocalDate.now().toString());
    }

    /**
     * 构建分类列表文本。
     */
    private String buildCategoriesText(List<BizItemCategory> categories) {
        String categoriesText = categories.stream()
                .filter(c -> !Boolean.TRUE.equals(c.getIsDeleted()))
                .map(c -> c.getId() + ": " + c.getCategoryName())
                .collect(Collectors.joining("\n"));
        return categoriesText.isBlank() ? "（暂无可用分类）" : categoriesText;
    }

    /**
     * 构建单位列表文本。
     */
    private String buildUnitsText(List<BizItemUnit> units, Map<Long, BizUnitType> unitTypeMap) {
        String unitsText = units.stream()
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()))
                .map(u -> {
                    String typeName = unitTypeMap.getOrDefault(u.getUnitTypeId(), new BizUnitType()).getUnitTypeName();
                    return u.getId() + ": " + u.getUnitName() + " (" + typeName + ")";
                })
                .collect(Collectors.joining("\n"));
        return unitsText.isBlank() ? "（暂无可用单位）" : unitsText;
    }

    /**
     * 解析 AI 返回的 JSON 响应，并校验 ID 是否存在于提供的列表中。
     */
    private ItemRecommendationVO parseRecommendationResponse(String response,
                                                                 String originalItemName,
                                                                 UserTaxonomy taxonomy) {
        String cleaned = AiResponseUtils.cleanJsonResponse(response);
        if (cleaned.isBlank()) {
            log.warn("AI 推荐返回空响应，物品名称：{}", originalItemName);
            return invalidResult(originalItemName, "AI 推荐返回为空，请手动填写");
        }

        try {
            JSONObject root = JSONUtil.parseObj(cleaned);
            boolean valid = root.getBool("valid", false);
            if (!valid) {
                return invalidResult(originalItemName, root.getStr("message", "该物品不适合放入冰箱保存"));
            }

            String recommendedItemName = root.getStr("itemName", originalItemName);
            LocalDate storedDate = parseStoredDate(root.getStr("storedDate"));
            String storageLocation = trimToNull(root.getStr("storageLocation"));

            // 校验分类 ID
            Long categoryId = resolveId(root.getLong("categoryId"), taxonomy.validCategoryMap());
            String categoryName = categoryId != null ? taxonomy.validCategoryMap().get(categoryId) : null;

            // 校验单位 ID
            Long unitId = resolveId(root.getLong("unitId"), taxonomy.validUnitMap());
            String unitName = null;
            String unitTypeName = null;
            if (unitId != null) {
                BizItemUnit unit = taxonomy.validUnitMap().get(unitId);
                unitName = unit.getUnitName();
                BizUnitType unitType = taxonomy.unitTypeMap().get(unit.getUnitTypeId());
                unitTypeName = unitType != null ? unitType.getUnitTypeName() : null;
            }

            return ItemRecommendationVO.builder()
                    .valid(true)
                    .itemName(recommendedItemName)
                    .categoryId(categoryId)
                    .categoryName(categoryName)
                    .unitId(unitId)
                    .unitName(unitName)
                    .unitTypeName(unitTypeName)
                    .storageLocation(storageLocation)
                    .storedDate(storedDate)
                    .message(null)
                    .build();
        } catch (Exception e) {
            log.warn("AI 推荐响应解析失败，物品名称：{}，响应长度：{}", originalItemName, cleaned.length(), e);
            return invalidResult(originalItemName, "AI 推荐解析失败，请手动填写");
        }
    }

    /**
     * 解析 AI 图片识别响应，逐项校验并规范化字段。
     */
    private ItemImageRecognitionVO parseImageRecognitionResponse(String response, UserTaxonomy taxonomy) {
        String cleaned = AiResponseUtils.cleanJsonResponse(response);
        if (cleaned.isBlank()) {
            log.warn("AI 图片识别返回空响应");
            return invalidImageResult("未识别到可入库的物品，请换一张更清晰的图片");
        }

        try {
            JSONObject root = JSONUtil.parseObj(cleaned);
            JSONArray items = root.getJSONArray("items");
            if (!root.getBool("valid", true) || items == null || items.isEmpty()) {
                String message = trimToNull(root.getStr("message"));
                return invalidImageResult(message != null ? message : "未识别到可入库的物品，请换一张更清晰的图片");
            }

            List<ItemImageRecognitionItemVO> recognized = new ArrayList<>();
            for (int index = 0; index < items.size() && recognized.size() < MAX_RECOGNIZED_ITEMS; index++) {
                ItemImageRecognitionItemVO item = parseRecognizedItem(items.getJSONObject(index), taxonomy);
                if (item != null) {
                    recognized.add(item);
                }
            }
            if (recognized.isEmpty()) {
                return invalidImageResult("未识别到可入库的物品，请换一张更清晰的图片");
            }

            return ItemImageRecognitionVO.builder()
                    .valid(true)
                    .items(recognized)
                    .build();
        } catch (Exception e) {
            log.warn("AI 图片识别响应解析失败，响应长度：{}", cleaned.length(), e);
            return invalidImageResult("图片识别结果解析失败，请重试");
        }
    }

    /**
     * 解析单个识别物品，名称缺失的条目直接丢弃，其余字段做合法性收敛。
     *
     * @return 规范化后的识别物品；名称为空时返回 null
     */
    private ItemImageRecognitionItemVO parseRecognizedItem(JSONObject item, UserTaxonomy taxonomy) {
        if (item == null) {
            return null;
        }
        String itemName = truncate(trimToNull(item.getStr("itemName")), MAX_ITEM_NAME_LENGTH);
        if (itemName == null) {
            return null;
        }

        Long categoryId = resolveId(item.getLong("categoryId"), taxonomy.validCategoryMap());
        Long unitId = resolveId(item.getLong("unitId"), taxonomy.validUnitMap());
        String unitName = null;
        String unitTypeName = null;
        if (unitId != null) {
            BizItemUnit unit = taxonomy.validUnitMap().get(unitId);
            unitName = unit.getUnitName();
            BizUnitType unitType = taxonomy.unitTypeMap().get(unit.getUnitTypeId());
            unitTypeName = unitType != null ? unitType.getUnitTypeName() : null;
        }

        return ItemImageRecognitionItemVO.builder()
                .itemName(itemName)
                .categoryId(categoryId)
                .categoryName(categoryId != null ? taxonomy.validCategoryMap().get(categoryId) : null)
                .unitId(unitId)
                .unitName(unitName)
                .unitTypeName(unitTypeName)
                .itemNum(resolveQuantity(item.getBigDecimal("quantity")))
                .productionDate(parsePastDate(item.getStr("productionDate")))
                .shelfLifeDays(resolveShelfLifeDays(item.getInt("shelfLifeDays")))
                .storedDate(LocalDate.now())
                .storageLocation(truncate(trimToNull(item.getStr("storageLocation")), MAX_STORAGE_LOCATION_LENGTH))
                .remark(truncate(trimToNull(item.getStr("remark")), MAX_REMARK_LENGTH))
                .build();
    }

    /**
     * 校验并解析图片数据，支持纯 base64 与 data URI 两种形式。
     *
     * @param imageBase64   图片 base64 数据
     * @param imageMimeType 图片 MIME 类型，可为 null
     * @return 规范化后的图片数据
     * @throws BusinessException 图片为空、格式不支持、体积超限或内容与声明格式不符时抛出
     */
    private ImagePayload parseImagePayload(String imageBase64, String imageMimeType) {
        if (imageBase64 == null || imageBase64.isBlank()) {
            throw BusinessException.itemImageInvalid("图片数据为空");
        }

        String raw = stripWhitespace(imageBase64.trim());
        String mimeType = normalizeMimeType(imageMimeType);
        int markerIndex = raw.indexOf(BASE64_MARKER);
        if (raw.startsWith("data:") && markerIndex > 0) {
            String prefixMime = normalizeMimeType(raw.substring("data:".length(), markerIndex));
            if (prefixMime != null) {
                mimeType = prefixMime;
            }
            raw = raw.substring(markerIndex + BASE64_MARKER.length());
        }
        if (mimeType == null) {
            mimeType = "image/jpeg";
        }
        if (!SUPPORTED_IMAGE_MIME_TYPES.contains(mimeType)) {
            throw BusinessException.itemImageInvalid("仅支持 JPG、PNG、WebP 格式的图片");
        }

        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(raw);
        } catch (IllegalArgumentException e) {
            throw BusinessException.itemImageInvalid("图片数据不是合法的 base64");
        }
        if (bytes.length == 0) {
            throw BusinessException.itemImageInvalid("图片数据为空");
        }
        if (bytes.length > MAX_IMAGE_BYTES) {
            throw BusinessException.itemImageInvalid("图片过大，请压缩后重试");
        }
        if (!matchesImageSignature(bytes, mimeType)) {
            throw BusinessException.itemImageInvalid("图片内容与声明的格式不符");
        }

        return new ImagePayload(mimeType, "data:" + mimeType + BASE64_MARKER + Base64.getEncoder().encodeToString(bytes));
    }

    /**
     * 归一化 MIME 类型，image/jpg 统一为 image/jpeg。
     *
     * @return 归一化后的类型；入参为空时返回 null
     */
    private String normalizeMimeType(String mimeType) {
        if (mimeType == null || mimeType.isBlank()) {
            return null;
        }
        String normalized = mimeType.trim().toLowerCase(Locale.ROOT);
        return "image/jpg".equals(normalized) ? "image/jpeg" : normalized;
    }

    /**
     * 按声明的 MIME 类型校验图片文件头，防止把非图片内容当成图片提交。
     */
    private boolean matchesImageSignature(byte[] bytes, String mimeType) {
        return switch (mimeType) {
            case "image/jpeg" -> bytes.length >= 3
                    && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
            case "image/png" -> bytes.length >= 8
                    && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47;
            case "image/webp" -> bytes.length >= 12
                    && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            default -> false;
        };
    }

    /**
     * 去除 base64 中可能混入的空白字符。
     */
    private String stripWhitespace(String value) {
        return value.replace(" ", "").replace("\n", "").replace("\r", "").replace("\t", "");
    }

    /**
     * 校验 AI 返回的 ID 是否在用户可用列表内。
     *
     * @return 有效 ID；无效或缺失时返回 null
     */
    private Long resolveId(Long candidate, Map<Long, ?> validMap) {
        return candidate != null && validMap.containsKey(candidate) ? candidate : null;
    }

    /**
     * 规范化数量，越界或缺失时回退为 1。
     */
    private BigDecimal resolveQuantity(BigDecimal value) {
        if (value == null || value.compareTo(MIN_ITEM_NUM) < 0 || value.compareTo(MAX_ITEM_NUM) > 0) {
            return BigDecimal.ONE;
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * 规范化保质期天数，越界或缺失时返回 null。
     */
    private Integer resolveShelfLifeDays(Integer value) {
        if (value == null || value <= 0 || value > MAX_SHELF_LIFE_DAYS) {
            return null;
        }
        return value;
    }

    /**
     * 解析生产日期，格式非法或晚于今天时返回 null。
     */
    private LocalDate parsePastDate(String dateStr) {
        String trimmed = trimToNull(dateStr);
        if (trimmed == null) {
            return null;
        }
        try {
            LocalDate date = LocalDate.parse(trimmed);
            return date.isAfter(LocalDate.now()) ? null : date;
        } catch (Exception e) {
            log.debug("生产日期解析失败：{}", trimmed);
            return null;
        }
    }

    /**
     * 解析存放日期，失败或为空时返回今天。
     */
    private LocalDate parseStoredDate(String storedDateStr) {
        if (storedDateStr == null || storedDateStr.isBlank()) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(storedDateStr.trim());
        } catch (Exception e) {
            log.debug("存放日期解析失败：{}，使用今天", storedDateStr);
            return LocalDate.now();
        }
    }

    /**
     * 去除字符串首尾空白，空字符串返回 null。
     */
    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 截断超长文本，避免超出入库字段长度限制。
     */
    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    /**
     * 构造无效推荐结果。
     */
    private ItemRecommendationVO invalidResult(String originalItemName, String message) {
        return ItemRecommendationVO.builder()
                .valid(false)
                .itemName(originalItemName)
                .categoryId(null)
                .categoryName(null)
                .unitId(null)
                .unitName(null)
                .unitTypeName(null)
                .storageLocation(null)
                .storedDate(LocalDate.now())
                .message(message)
                .build();
    }

    /**
     * 构造无效图片识别结果。
     */
    private ItemImageRecognitionVO invalidImageResult(String message) {
        return ItemImageRecognitionVO.builder()
                .valid(false)
                .items(List.of())
                .message(message)
                .build();
    }

    /**
     * 当前用户可用的分类与单位上下文。
     *
     * @param categories       用户可用分类（含系统默认）
     * @param units            用户可用单位（含系统默认）
     * @param unitTypeMap      单位类型映射
     * @param validCategoryMap 有效分类 ID 到名称的映射
     * @param validUnitMap     有效单位 ID 到实体的映射
     */
    private record UserTaxonomy(List<BizItemCategory> categories,
                                List<BizItemUnit> units,
                                Map<Long, BizUnitType> unitTypeMap,
                                Map<Long, String> validCategoryMap,
                                Map<Long, BizItemUnit> validUnitMap) {
    }

    /**
     * 校验通过后的图片数据。
     *
     * @param mimeType 图片 MIME 类型
     * @param dataUri  可直接传给视觉模型的 data URI
     */
    private record ImagePayload(String mimeType, String dataUri) {
    }

}
