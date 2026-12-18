package com.yx.fridgebutler.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.yx.fridgebutler.config.PromptTemplateLoader;
import com.yx.fridgebutler.dto.aimodel.AiModelChatMessage;
import com.yx.fridgebutler.dto.aimodel.AiModelChatRequest;
import com.yx.fridgebutler.dto.purchase.PurchaseRecommendRequest;
import com.yx.fridgebutler.dto.purchase.StorageLocationSuggestRequest;
import com.yx.fridgebutler.entity.*;
import com.yx.fridgebutler.enums.SceneTemplate;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.*;
import com.yx.fridgebutler.service.CapacityStatsService;
import com.yx.fridgebutler.service.AiModelService;
import com.yx.fridgebutler.service.PurchaseIntelligenceService;
import com.yx.fridgebutler.util.UserContextUtil;
import com.yx.fridgebutler.vo.fridge.CapacityStatsVO;
import com.yx.fridgebutler.vo.fridge.FridgeCapacityRateVO;
import com.yx.fridgebutler.vo.purchase.PurchaseRecommendItemVO;
import com.yx.fridgebutler.vo.purchase.PurchaseRecommendVO;
import com.yx.fridgebutler.vo.purchase.SceneTemplateVO;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 采购智能推荐服务实现。
 */
@Slf4j
@Service
public class PurchaseIntelligenceServiceImpl implements PurchaseIntelligenceService {

    /**
     * 日常推荐数据充足性阈值。
     */
    private static final int DATA_SUFFICIENCY_THRESHOLD = 3;

    /**
     * 日常推荐 Prompt 模板 key。
     */
    private static final String DAILY_PROMPT_KEY = "purchase-daily-recommend";

    /**
     * 特殊场景生成 Prompt 模板 key。
     */
    private static final String SPECIAL_PROMPT_KEY = "purchase-special-generate";

    /**
     * 存放位置推荐 Prompt 模板 key。
     */
    private static final String STORAGE_LOCATION_PROMPT_KEY = "purchase-settle-storage-location";

    @Autowired
    private AiModelService aiModelService;

    @Autowired
    private PromptTemplateLoader promptLoader;

    @Autowired
    private BizFridgeRepository fridgeRepository;

    @Autowired
    private BizFridgeItemRepository itemRepository;

    @Autowired
    private BizItemAddRecordRepository addRecordRepository;

    @Autowired
    private BizItemTakeOutRecordRepository takeOutRecordRepository;

    @Autowired
    private BizItemCategoryRepository categoryRepository;

    @Autowired
    private BizItemUnitRepository unitRepository;

    @Autowired
    private CapacityStatsService capacityStatsService;

    @Autowired
    private BizUnitTypeRepository unitTypeRepository;

    /** {@inheritDoc} */
    @Override
    public PurchaseRecommendVO recommend(PurchaseRecommendRequest request) {
        Long currentUserId = UserContextUtil.getCurrentUserId();
        Long fridgeId = request.getFridgeId();

        // 校验冰箱归属
        BizFridge fridge = fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(fridgeId, currentUserId)
                .orElseThrow(BusinessException::fridgeNotFound);

        String mode = request.getMode();
        if ("daily".equalsIgnoreCase(mode)) {
            return recommendDaily(currentUserId, fridge);
        } else if ("special".equalsIgnoreCase(mode)) {
            return generateSpecial(currentUserId, fridge, request);
        } else {
            throw BusinessException.purchaseRecommendModeUnsupported(mode);
        }
    }

    /** {@inheritDoc} */
    @Override
    public List<String> suggestStorageLocations(List<StorageLocationSuggestRequest> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }

        try {
            // 模板缺失与 AI 调用失败一样降级为全部 null
            String prompt = buildStorageLocationPrompt(items);
            List<AiModelChatMessage> messages = List.of(
                    AiModelChatMessage.builder().role("system").content(prompt).build(),
                    AiModelChatMessage.builder().role("user").content("请推荐存放位置。").build()
            );

            AiModelChatRequest request = AiModelChatRequest.builder()
                    .messages(messages)
                    .temperature(0.3)
                    .responseFormat(Map.of("type", "json_object"))
                    .build();

            String response = aiModelService.chat(request);
            return parseStorageLocationResponse(response, items.size());
        } catch (Exception e) {
            log.warn("AI 存放位置推荐失败，物品数：{}", items.size(), e);
            return new ArrayList<>(Collections.nCopies(items.size(), null));
        }
    }

    /**
     * 构建存放位置推荐 Prompt。
     */
    private String buildStorageLocationPrompt(List<StorageLocationSuggestRequest> items) {
        String template = promptLoader.getRequiredPrompt(STORAGE_LOCATION_PROMPT_KEY);
        return template.replace("{{items}}", formatStorageLocationItems(items));
    }

    /**
     * 格式化待推荐物品列表。
     */
    private String formatStorageLocationItems(List<StorageLocationSuggestRequest> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            StorageLocationSuggestRequest item = items.get(i);
            sb.append(i).append(". ").append(item.getItemName());
            boolean hasCategory = item.getCategoryName() != null && !item.getCategoryName().isBlank();
            boolean hasShelfLife = item.getShelfLifeDays() != null;
            if (hasCategory || hasShelfLife) {
                sb.append("（");
                if (hasCategory) {
                    sb.append("分类：").append(item.getCategoryName());
                }
                if (hasCategory && hasShelfLife) {
                    sb.append("，");
                }
                if (hasShelfLife) {
                    sb.append("保质期：").append(item.getShelfLifeDays()).append("天");
                }
                sb.append("）");
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    /**
     * 解析 AI 存放位置推荐响应。
     */
    private List<String> parseStorageLocationResponse(String response, int itemCount) {
        List<String> result = new ArrayList<>(Collections.nCopies(itemCount, null));
        if (response == null || response.isBlank()) {
            return result;
        }

        String cleaned = cleanJsonResponse(response);
        if (cleaned.isBlank()) {
            return result;
        }

        try {
            JSONObject root = JSONUtil.parseObj(cleaned);
            JSONArray locations = root.getJSONArray("locations");
            if (locations == null) {
                return result;
            }

            for (int i = 0; i < locations.size(); i++) {
                JSONObject obj = locations.getJSONObject(i);
                if (obj == null) {
                    continue;
                }
                Integer index = obj.getInt("index");
                String storageLocation = obj.getStr("storageLocation");
                if (index != null && index >= 0 && index < itemCount
                        && storageLocation != null && !storageLocation.isBlank()) {
                    result.set(index, storageLocation);
                }
            }
        } catch (Exception e) {
            log.warn("AI 存放位置响应解析失败，响应长度：{}", response.length(), e);
        }
        return result;
    }

    /** {@inheritDoc} */
    @Override
    public List<SceneTemplateVO> listSceneTemplates() {
        return Arrays.stream(SceneTemplate.values())
                .map(t -> SceneTemplateVO.builder()
                        .code(t.getCode())
                        .name(t.getName())
                        .build())
                .toList();
    }

    /**
     * 日常采购推荐。
     */
    private PurchaseRecommendVO recommendDaily(Long userId, BizFridge fridge) {
        log.info("日常采购推荐，用户ID：{}，冰箱ID：{}", userId, fridge.getId());

        // 1. 数据充足性预检
        DataSummary summary = aggregateData(fridge);
        if (!summary.isSufficient()) {
            return PurchaseRecommendVO.builder()
                    .sufficientData(false)
                    .insufficientReason("当前冰箱数据较少，AI 暂时无法给出可靠的日常推荐。建议先多录入一些食材，或手动创建采购计划。")
                    .tips(List.of())
                    .items(List.of())
                    .build();
        }

        // 2. 加载模板并注入变量（模板缺失与 AI 调用失败一样降级）
        // 3. 调用 AI
        try {
            String prompt = buildDailyPrompt(fridge, summary);
            List<AiModelChatMessage> messages = List.of(
                    AiModelChatMessage.builder().role("system").content(prompt).build(),
                    AiModelChatMessage.builder().role("user").content("请推荐本次日常采购清单。").build()
            );

            AiModelChatRequest request = AiModelChatRequest.builder()
                    .messages(messages)
                    .temperature(0.3)
                    .responseFormat(Map.of("type", "json_object"))
                    .build();

            String response = aiModelService.chat(request);
            return parseRecommendResponse(response, summary.getValidCategoryMap(), summary.getValidUnitMap(), summary.getUnitTypeMap());
        } catch (Exception e) {
            log.warn("日常采购推荐失败，降级返回空推荐，用户ID：{}，冰箱ID：{}", userId, fridge.getId(), e);
            return PurchaseRecommendVO.builder()
                    .sufficientData(false)
                    .insufficientReason("AI 推荐服务暂不可用，请稍后再试或手动创建计划。")
                    .tips(List.of())
                    .items(List.of())
                    .build();
        }
    }

    /**
     * 特殊场景采购生成。
     */
    private PurchaseRecommendVO generateSpecial(Long userId, BizFridge fridge, PurchaseRecommendRequest request) {
        // 0. 特殊场景人数校验
        if (request.getEstimatedPeople() == null || request.getEstimatedPeople() <= 0) {
            throw BusinessException.purchaseScenePeopleInvalid();
        }

        // 1. 确定场景描述
        String sceneDesc = request.getSceneDesc();
        SceneTemplate sceneTemplate = null;
        if (request.getSceneTemplate() != null && !request.getSceneTemplate().isBlank()) {
            sceneTemplate = SceneTemplate.fromCode(request.getSceneTemplate());
        }
        if (sceneTemplate != null) {
            String templateDesc = loadSceneDesc(sceneTemplate);
            if (sceneDesc == null || sceneDesc.isBlank()) {
                sceneDesc = templateDesc;
            } else if (!templateDesc.isBlank()) {
                sceneDesc = templateDesc + "；用户补充：" + sceneDesc;
            }
            // 场景模板缺失（templateDesc 为空）时保留用户自己的描述；两者都为空才报"场景描述不能为空"
        }
        if (sceneDesc == null || sceneDesc.isBlank()) {
            throw BusinessException.purchaseSceneDescRequired();
        }

        // 提前解析场景描述中的人数占位符，便于日志与后续处理显示真实值
        sceneDesc = sceneDesc.replace("{{estimatedPeople}}", String.valueOf(request.getEstimatedPeople()));

        log.info("特殊场景采购生成，用户ID：{}，冰箱ID：{}，场景描述长度：{}", userId, fridge.getId(), sceneDesc.length());

        // 2. 聚合基础数据
        DataSummary summary = aggregateBasicData(fridge);

        // 3. 加载模板并注入变量（模板缺失与 AI 调用失败一样降级）
        // 4. 调用 AI
        try {
            String prompt = buildSpecialPrompt(fridge, sceneDesc, request.getEstimatedPeople(), summary);
            log.debug("特殊场景生成请求，Prompt 字符数：{}", prompt.length());
            List<AiModelChatMessage> messages = List.of(
                    AiModelChatMessage.builder().role("system").content(prompt).build(),
                    AiModelChatMessage.builder().role("user").content("请生成采购清单。").build()
            );

            AiModelChatRequest chatRequest = AiModelChatRequest.builder()
                    .messages(messages)
                    .temperature(0.3)
                    .responseFormat(Map.of("type", "json_object"))
                    .build();

            String response = aiModelService.chat(chatRequest);
            // 特殊场景不做数据充足性预检，解析结果按 AI 返回与解析状态如实返回
            return parseRecommendResponse(response,
                    summary.getValidCategoryMap(), summary.getValidUnitMap(), summary.getUnitTypeMap());
        } catch (Exception e) {
            log.warn("特殊场景采购生成失败，降级返回空推荐，用户ID：{}，冰箱ID：{}", userId, fridge.getId(), e);
            return PurchaseRecommendVO.builder()
                    .sufficientData(false)
                    .insufficientReason("AI 生成服务暂不可用，请稍后再试或手动创建计划。")
                    .tips(List.of())
                    .items(List.of())
                    .build();
        }
    }

    /**
     * 将可能为 null 的列表归一化为空列表，避免聚合阶段直接解引用。
     */
    private static <T> List<T> safeList(List<T> list) {
        return list == null ? List.of() : list;
    }

    /**
     * 聚合日常推荐所需数据。
     */
    private DataSummary aggregateData(BizFridge fridge) {
        DataSummary summary = aggregateBasicData(fridge);

        Instant thirtyDaysAgo = Instant.now().minus(30, ChronoUnit.DAYS);

        // 近30天入库记录（仓储返回 null 时归一化为空列表）
        List<BizItemAddRecord> addRecords = safeList(addRecordRepository.findByFridge_IdAndCreateTimeAfter(fridge.getId(), thirtyDaysAgo));
        summary.setAddRecords(addRecords);

        // 近30天取出记录（仓储返回 null 时归一化为空列表）
        List<BizItemTakeOutRecord> takeOutRecords = safeList(takeOutRecordRepository.findByFridge_IdAndCreateTimeAfter(fridge.getId(), thirtyDaysAgo));
        summary.setTakeOutRecords(takeOutRecords);

        // 高频消耗物品 Top 10
        Map<String, Long> takeOutFrequency = takeOutRecords.stream()
                .collect(Collectors.groupingBy(BizItemTakeOutRecord::getItemName, Collectors.counting()));
        List<String> frequentItems = takeOutFrequency.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(10)
                .map(Map.Entry::getKey)
                .toList();
        summary.setFrequentItems(frequentItems);

        return summary;
    }

    /**
     * 聚合基础数据（库存、分类、单位、容量等）。
     */
    private DataSummary aggregateBasicData(BizFridge fridge) {
        DataSummary summary = new DataSummary();

        // 当前库存（仓储返回 null 时归一化为空列表）
        List<BizFridgeItem> items = safeList(itemRepository.findByFridge_IdAndIsDeletedFalse(fridge.getId()));
        summary.setItems(items);

        // 容量利用率
        CapacityStatsVO capacityStats = capacityStatsService.getCapacityStats(fridge.getId());
        boolean hasCapacityStats = capacityStats != null
                && capacityStats.getFridgeRates() != null
                && !capacityStats.getFridgeRates().isEmpty();
        if (hasCapacityStats) {
            FridgeCapacityRateVO rateVo = capacityStats.getFridgeRates().getFirst();
            summary.setCapacityRate(rateVo.getRate());
            summary.setItemCount(rateVo.getItemCount());
        } else {
            summary.setCapacityRate(0);
            summary.setItemCount(items.size());
        }
        // 利用率只有在总容量已设置时才有意义：总容量为空时缓存里的 0 只是占位，不能当成真实利用率
        summary.setCapacityStatsAvailable(hasCapacityStats && fridge.getTotalCapacity() != null);
        summary.setTotalCapacity(fridge.getTotalCapacity());

        // 分类和单位：AI 推荐只使用系统默认分类/单位，避免用户测试数据干扰 AI 判断
        List<BizItemCategory> categories = safeList(categoryRepository.findByIsSystemDefaultTrueAndIsDeletedFalse());
        List<BizItemUnit> units = safeList(unitRepository.findByIsSystemDefaultTrueAndIsDeletedFalse());

        Map<Long, String> categoryMap = categories.stream()
                .filter(c -> !Boolean.TRUE.equals(c.getIsDeleted()))
                .collect(Collectors.toMap(BizItemCategory::getId, BizItemCategory::getCategoryName));
        Map<Long, BizItemUnit> unitMap = units.stream()
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()))
                .collect(Collectors.toMap(BizItemUnit::getId, Function.identity()));

        Set<Long> unitTypeIds = units.stream()
                .map(BizItemUnit::getUnitTypeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> unitTypeMap = safeList(unitTypeRepository.findAllById(unitTypeIds)).stream()
                .filter(type -> !Boolean.TRUE.equals(type.getIsDeleted()))
                .collect(Collectors.toMap(BizUnitType::getId, BizUnitType::getUnitTypeName));

        summary.setValidCategoryMap(categoryMap);
        summary.setValidUnitMap(unitMap);
        summary.setUnitTypeMap(unitTypeMap);

        return summary;
    }

    /**
     * 构建日常推荐 Prompt。
     */
    private String buildDailyPrompt(BizFridge fridge, DataSummary summary) {
        String template = promptLoader.getRequiredPrompt(DAILY_PROMPT_KEY);

        return template
                .replace("{{today}}", LocalDate.now().toString())
                .replace("{{fridgeName}}", fridge.getFridgeName())
                .replace("{{capacityRate}}", summary.isCapacityStatsAvailable() ? summary.getCapacityRate() + "%" : "未统计")
                .replace("{{totalCapacity}}", summary.getTotalCapacity() != null ? summary.getTotalCapacity() + " 升" : "未设置")
                .replace("{{inventoryList}}", formatInventoryList(summary.getItems(), summary.getValidUnitMap()))
                .replace("{{addRecords}}", formatAddRecords(summary.getAddRecords()))
                .replace("{{takeOutRecords}}", formatTakeOutRecords(summary.getTakeOutRecords()))
                .replace("{{frequentItems}}", String.join("、", summary.getFrequentItems()))
                .replace("{{categories}}", formatCategories(summary.getValidCategoryMap()))
                .replace("{{units}}", formatUnits(summary.getValidUnitMap()));
    }

    /**
     * 构造特殊场景下的冰箱容量提示语。
     * <p>根据总容量和容量利用率的可用性，给出不同的约束说明：</p>
     * <ul>
     *     <li>总容量缺失：容量信息未维护，无需考虑容量限制（此时利用率只是占位 0，不可用）。</li>
     *     <li>仅利用率缺失：按总容量给出粗略上限提示。</li>
     *     <li>两者都有：给出 85%/95% 阈值建议。</li>
     * </ul>
     */
    private String buildCapacityHint(DataSummary summary) {
        boolean totalCapacityAvailable = summary.getTotalCapacity() != null;
        boolean rateAvailable = summary.isCapacityStatsAvailable();

        if (!totalCapacityAvailable) {
            return "冰箱容量信息未维护（总容量未设置、容量利用率未统计），本场景推荐无需考虑容量限制。";
        }

        if (!rateAvailable) {
            return String.format("冰箱总容量为 %d 升，容量利用率未统计。推荐时可按场景需求采购，但总容量为 %d 升，请避免明显超出。",
                    summary.getTotalCapacity(), summary.getTotalCapacity());
        }

        return String.format("冰箱总容量为 %d 升，当前容量利用率为 %d%%。若利用率超过 85%%，建议减少新增或优先消耗库存；若超过 95%%，请在 tips 中增加\"冰箱容量紧张，建议优先消耗库存\"。",
                summary.getTotalCapacity(), summary.getCapacityRate());
    }

    /**
     * 构建特殊场景生成 Prompt。
     */
    private String buildSpecialPrompt(BizFridge fridge, String sceneDesc, Integer estimatedPeople, DataSummary summary) {
        String template = promptLoader.getRequiredPrompt(SPECIAL_PROMPT_KEY);

        // 场景文件中已自带单位（人/个宝宝），这里只替换数字
        String peopleText = String.valueOf(estimatedPeople);

        return template
                .replace("{{today}}", LocalDate.now().toString())
                .replace("{{sceneDesc}}", sceneDesc)
                .replace("{{fridgeName}}", fridge.getFridgeName())
                .replace("{{inventoryList}}", formatInventoryList(summary.getItems(), summary.getValidUnitMap()))
                .replace("{{estimatedPeople}}", peopleText)
                .replace("{{categories}}", formatCategories(summary.getValidCategoryMap()))
                .replace("{{units}}", formatUnits(summary.getValidUnitMap()))
                .replace("{{totalCapacity}}", summary.getTotalCapacity() != null ? summary.getTotalCapacity() + " 升" : "未设置")
                .replace("{{capacityRate}}", summary.isCapacityStatsAvailable() ? summary.getCapacityRate() + "%" : "未统计")
                .replace("{{capacityHint}}", buildCapacityHint(summary));
    }

    /**
     * 解析 tips 字段，兼容字符串与字符串数组。
     */
    private List<String> parseTips(Object tipsNode) {
        return switch (tipsNode) {
            case null -> List.of();
            case String s -> s.isBlank() ? List.of() : List.of(s);
            case JSONArray arr -> arr.toList(String.class).stream()
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .toList();
            default -> List.of();
        };
    }

    /**
     * 解析 AI 推荐响应。
     */
    private PurchaseRecommendVO parseRecommendResponse(String response,
                                                       Map<Long, String> validCategoryMap,
                                                       Map<Long, BizItemUnit> validUnitMap,
                                                       Map<Long, String> unitTypeMap) {
        if (response == null || response.isBlank()) {
            return emptyResult();
        }

        String cleaned = cleanJsonResponse(response);
        if (cleaned.isBlank()) {
            return emptyResult();
        }

        try {
            JSONObject root = JSONUtil.parseObj(cleaned);

            Boolean sufficientData = root.getBool("sufficientData", true);
            String insufficientReason = root.getStr("insufficientReason");
            List<String> tips = parseTips(root.get("tips"));

            if (Boolean.FALSE.equals(sufficientData)) {
                return PurchaseRecommendVO.builder()
                        .sufficientData(false)
                        .insufficientReason(insufficientReason != null ? insufficientReason : "AI 认为当前数据不足")
                        .tips(tips)
                        .items(List.of())
                        .build();
            }

            JSONArray itemsArray = root.getJSONArray("items");
            if (itemsArray == null) {
                return PurchaseRecommendVO.builder()
                        .sufficientData(true)
                        .tips(tips)
                        .items(List.of())
                        .build();
            }

            List<PurchaseRecommendItemVO> items = new ArrayList<>();
            for (int i = 0; i < itemsArray.size(); i++) {
                JSONObject obj = itemsArray.getJSONObject(i);
                PurchaseRecommendItemVO item = parseRecommendItem(obj, validCategoryMap, validUnitMap, unitTypeMap);
                if (item != null) {
                    items.add(item);
                }
            }

            return PurchaseRecommendVO.builder()
                    .sufficientData(true)
                    .tips(tips)
                    .items(items)
                    .build();
        } catch (Exception e) {
            log.warn("AI 推荐响应解析失败，响应长度：{}", cleaned.length(), e);
            return emptyResult();
        }
    }

    /**
     * 解析单个推荐物品。
     */
    private PurchaseRecommendItemVO parseRecommendItem(JSONObject obj,
                                                       Map<Long, String> validCategoryMap,
                                                       Map<Long, BizItemUnit> validUnitMap,
                                                       Map<Long, String> unitTypeMap) {
        String itemName = obj.getStr("itemName");
        if (itemName == null || itemName.isBlank()) {
            return null;
        }

        BigDecimal plannedNum = obj.getBigDecimal("plannedNum");
        if (plannedNum == null || plannedNum.compareTo(BigDecimal.ZERO) <= 0) {
            plannedNum = BigDecimal.ONE;
        }

        // 单位 ID 白名单校验
        Long unitId = obj.getLong("unitId");
        String unitName = null;
        if (unitId != null && validUnitMap.containsKey(unitId)) {
            unitName = validUnitMap.get(unitId).getUnitName();
        } else {
            unitId = null;
        }

        // 分类 ID 白名单校验
        Long categoryId = obj.getLong("categoryId");
        String categoryName = null;
        if (categoryId != null && validCategoryMap.containsKey(categoryId)) {
            categoryName = validCategoryMap.get(categoryId);
        } else {
            categoryId = null;
        }

        Boolean essential = obj.getBool("isEssential");
        Boolean storeInFridge = obj.getBool("storeInFridge", true);

        Long unitTypeId = null;
        String unitTypeName = null;
        if (unitId != null && validUnitMap.containsKey(unitId)) {
            unitTypeId = validUnitMap.get(unitId).getUnitTypeId();
            unitTypeName = unitTypeMap.get(unitTypeId);
        }

        return PurchaseRecommendItemVO.builder()
                .itemName(itemName.trim())
                .plannedNum(plannedNum)
                .unitId(unitId)
                .unitName(unitName)
                .unitTypeId(unitTypeId)
                .unitTypeName(unitTypeName)
                .categoryId(categoryId)
                .categoryName(categoryName)
                .reason(obj.getStr("reason"))
                .essential(essential)
                .storeInFridge(storeInFridge)
                .build();
    }

    /**
     * 读取场景模板描述。
     */
    private String loadSceneDesc(SceneTemplate template) {
        String key = template.getPromptFile().replace(".md", "");
        String content = promptLoader.getPrompt(key);
        return content != null ? content.trim() : "";
    }

    private String formatInventoryList(List<BizFridgeItem> items, Map<Long, BizItemUnit> unitMap) {
        if (items == null || items.isEmpty()) {
            return "（暂无库存）";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            BizFridgeItem item = items.get(i);
            sb.append(i + 1).append(". ").append(item.getItemName());
            if (item.getItemNum() != null) {
                sb.append(" ").append(item.getItemNum().stripTrailingZeros().toPlainString());
                String unitName = null;
                if (item.getItemUnitId() != null && unitMap != null) {
                    BizItemUnit unit = unitMap.get(item.getItemUnitId());
                    if (unit != null) {
                        unitName = unit.getUnitName();
                    }
                }
                if (unitName != null && !unitName.isBlank()) {
                    sb.append(unitName);
                }
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private String formatAddRecords(List<BizItemAddRecord> records) {
        if (records == null || records.isEmpty()) {
            return "（近30天无入库记录）";
        }
        StringBuilder sb = new StringBuilder();
        for (BizItemAddRecord r : records) {
            sb.append("- ").append(r.getItemName()).append(" ")
                    .append(r.getAddNum() != null ? r.getAddNum().stripTrailingZeros().toPlainString() : "0");
            if (r.getUnitName() != null && !r.getUnitName().isBlank()) {
                sb.append(r.getUnitName());
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private String formatTakeOutRecords(List<BizItemTakeOutRecord> records) {
        if (records == null || records.isEmpty()) {
            return "（近30天无取出记录）";
        }
        StringBuilder sb = new StringBuilder();
        for (BizItemTakeOutRecord r : records) {
            sb.append("- ").append(r.getItemName()).append(" ")
                    .append(r.getTakeOutNum() != null ? r.getTakeOutNum().stripTrailingZeros().toPlainString() : "0");
            if (r.getUnitName() != null && !r.getUnitName().isBlank()) {
                sb.append(r.getUnitName());
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private String formatCategories(Map<Long, String> categoryMap) {
        if (categoryMap.isEmpty()) {
            return "（暂无可用分类）";
        }
        return categoryMap.entrySet().stream()
                .map(e -> e.getKey() + ": " + e.getValue())
                .collect(Collectors.joining("\n"));
    }

    private String formatUnits(Map<Long, BizItemUnit> unitMap) {
        if (unitMap.isEmpty()) {
            return "（暂无可用单位）";
        }
        return unitMap.values().stream()
                .map(u -> u.getId() + ": " + u.getUnitName())
                .collect(Collectors.joining("\n"));
    }

    private String cleanJsonResponse(String response) {
        if (response == null) {
            return "";
        }
        String trimmed = response.trim();
        if (trimmed.startsWith("```")) {
            int start = trimmed.indexOf("{");
            int end = trimmed.lastIndexOf("}");
            if (start >= 0 && end > start) {
                return trimmed.substring(start, end + 1);
            }
        }
        return trimmed;
    }

    private PurchaseRecommendVO emptyResult() {
        return PurchaseRecommendVO.builder()
                .sufficientData(false)
                .insufficientReason("AI 推荐解析失败，请稍后再试。")
                .tips(List.of())
                .items(List.of())
                .build();
    }

    /**
     * 数据聚合内部类。
     */
    @Setter
    @Getter
    private static class DataSummary {
        // Getters and Setters
        private List<BizFridgeItem> items;
        private List<BizItemAddRecord> addRecords;
        private List<BizItemTakeOutRecord> takeOutRecords;
        private List<String> frequentItems;
        private int capacityRate;
        private int itemCount;
        private Integer totalCapacity;
        private boolean capacityStatsAvailable;
        private Map<Long, String> validCategoryMap;
        private Map<Long, BizItemUnit> validUnitMap;
        private Map<Long, String> unitTypeMap;

        /**
         * 判断当前冰箱数据量是否达到 AI 推荐所需的充足阈值。
         * <p>物品、入库记录、取出记录的数量均需达到阈值；集合已由聚合边界归一化，空记录按 0 计。</p>
         *
         * @return true 表示数据量充足
         */
        public boolean isSufficient() {
            // items 已由聚合边界归一化，不会为 null
            return items.size() >= DATA_SUFFICIENCY_THRESHOLD
                    && (addRecords != null ? addRecords.size() : 0) >= DATA_SUFFICIENCY_THRESHOLD
                    && (takeOutRecords != null ? takeOutRecords.size() : 0) >= DATA_SUFFICIENCY_THRESHOLD;
        }

    }
}
