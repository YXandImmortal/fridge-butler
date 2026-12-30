package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.report.DailyReportEmailContext;
import com.yx.fridgebutler.entity.BizDailyFreshnessSnapshot;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.SysDailyReportLog;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.DailyReportSendStatus;
import com.yx.fridgebutler.enums.EmailSendResult;
import com.yx.fridgebutler.enums.NotificationType;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.DailyFreshnessSnapshotRepository;
import com.yx.fridgebutler.repository.DailyReportLogRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.security.DailyReportUnsubscribeTokenProvider;
import com.yx.fridgebutler.service.DailyReportService;
import com.yx.fridgebutler.service.DailyReportSettingService;
import com.yx.fridgebutler.service.EmailService;
import com.yx.fridgebutler.util.ItemExpiryEvaluator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 每日冰箱报告服务实现类。
 * <p>评分与概况只读取已生成的保鲜快照，不触发评分计算（避免重复发放 EXP 与徽章）；
 * 临期清单在发信时实时计算，并与站内信共用同一套保质期判定口径。</p>
 */
@Slf4j
@Service
public class DailyReportServiceImpl implements DailyReportService {

    /** 用户分页大小。 */
    private static final int PAGE_SIZE = 100;

    /** 每个用户每天最多尝试发送次数。 */
    private static final int MAX_ATTEMPTS = 3;

    /** 每组清单最多展示条数。 */
    private static final int MAX_ITEMS_PER_GROUP = 5;

    /** 物品名称与冰箱名称的最大展示长度。 */
    private static final int NAME_MAX_LENGTH = 20;

    /** 失败原因摘要的最大长度。 */
    private static final int LAST_ERROR_MAX_LENGTH = 255;

    /** 报告日期展示格式。 */
    private static final DateTimeFormatter REPORT_DATE_FORMATTER = DateTimeFormatter.ofPattern("M月d日");

    /** 邮箱格式校验。 */
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    /** 邮件模板路径。 */
    private static final String TEMPLATE_PATH = "mail/daily-report";

    /** 数据截止说明。 */
    private static final String DATA_CUTOFF_TEXT = "评分与概况数据截至昨日 23:50，临期清单为发信时刻实时计算。";

    /** 统计口径说明。 */
    private static final String SCOPE_NOTE_TEXT = "临期与过期统计仅覆盖同时填写了生产日期与保质期的物品。";

    @Autowired
    private SysUserRepository sysUserRepository;

    @Autowired
    private DailyFreshnessSnapshotRepository snapshotRepository;

    @Autowired
    private BizFridgeRepository fridgeRepository;

    @Autowired
    private BizFridgeItemRepository itemRepository;

    @Autowired
    private DailyReportSettingService settingService;

    @Autowired
    private DailyReportLogRepository logRepository;

    @Autowired
    private EmailService emailService;

    @Autowired
    private SpringTemplateEngine templateEngine;

    @Autowired
    private DailyReportUnsubscribeTokenProvider tokenProvider;

    /** 邮件内链接的基础地址。 */
    @Value("${report.base-url:https://fridge-butler.top}")
    private String baseUrl;

    /** 连续多少天收件人无效后自动关闭开关，小于等于 0 表示不自动关闭。 */
    @Value("${report.auto-disable-after-permanent-days:3}")
    private int autoDisableAfterPermanentDays;

    /**
     * {@inheritDoc}
     */
    @Override
    public int dispatchDailyReports(LocalDate reportDate) {
        if (!emailService.isEmailEnabled()) {
            log.warn("邮件服务未启用，跳过每日冰箱报告发送，业务日期：{}", reportDate);
            return 0;
        }
        int sent = 0;
        int page = 0;
        while (true) {
            Page<SysUser> userPage = sysUserRepository.findByIsDeletedFalseAndEmailIsNotNull(
                    PageRequest.of(page, PAGE_SIZE, Sort.by("id")));
            if (userPage.isEmpty()) {
                break;
            }
            for (SysUser user : userPage.getContent()) {
                if (trySendDailyReport(user, reportDate)) {
                    sent++;
                }
            }
            if (!userPage.hasNext()) {
                break;
            }
            page++;
        }
        return sent;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int retryDailyReports(LocalDate reportDate) {
        if (!emailService.isEmailEnabled()) {
            log.warn("邮件服务未启用，跳过每日冰箱报告重试，业务日期：{}", reportDate);
            return 0;
        }
        List<SysDailyReportLog> candidates = logRepository.findRetryCandidates(reportDate, MAX_ATTEMPTS);
        int sent = 0;
        for (SysDailyReportLog candidate : candidates) {
            Long userId = candidate.getUserId();
            if (userId == null) {
                continue;
            }
            Optional<SysUser> userOpt = sysUserRepository.findById(userId);
            if (userOpt.isEmpty()) {
                continue;
            }
            if (trySendDailyReport(userOpt.get(), reportDate)) {
                sent++;
            }
        }
        return sent;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean trySendDailyReport(SysUser user, LocalDate reportDate) {
        if (user == null || user.getId() == null || Boolean.TRUE.equals(user.getIsDeleted())) {
            return false;
        }
        String email = user.getEmail();
        if (email == null || email.isBlank() || !EMAIL_PATTERN.matcher(email.trim()).matches()) {
            return false;
        }
        if (!settingService.isEnabled(user.getId())) {
            log.debug("用户{}已关闭每日冰箱报告，跳过", user.getId());
            return false;
        }
        Optional<BizDailyFreshnessSnapshot> snapshotOpt =
                snapshotRepository.findByUser_IdAndSnapshotDate(user.getId(), reportDate.minusDays(1));
        if (snapshotOpt.isEmpty()) {
            log.warn("用户{}缺少昨日保鲜快照，跳过每日冰箱报告（不占用尝试次数）", user.getId());
            return false;
        }
        BizDailyFreshnessSnapshot snapshot = snapshotOpt.get();
        if (snapshot.getFreshnessScore() == null || snapshot.getFreshnessScore() < 0) {
            log.debug("用户{}暂无有效食材，跳过每日冰箱报告", user.getId());
            return false;
        }
        if (!claimAttempt(user.getId(), reportDate)) {
            return false;
        }
        try {
            DailyReportEmailContext reportContext = buildContext(user, reportDate, snapshot);
            Context templateContext = new Context();
            templateContext.setVariable("report", reportContext);
            String html = templateEngine.process(TEMPLATE_PATH, templateContext);
            String subject = "【智鲜·引擎】管家呈报：" + reportDate.format(REPORT_DATE_FORMATTER) + " 冰箱日报";
            EmailSendResult result = emailService.sendHtmlMailSync(email.trim(), subject, html);
            return handleSendResult(user.getId(), reportDate, result);
        } catch (Exception e) {
            log.error("每日冰箱报告发送异常，用户ID：{}，业务日期：{}", user.getId(), reportDate, e);
            logRepository.markFailure(user.getId(), reportDate, truncateError(e.getMessage()));
            return false;
        }
    }

    /**
     * 占用一次发送尝试：条件更新成功才算占用，避免主任务与补偿任务并发重复发送。
     *
     * @param userId     用户ID
     * @param reportDate 业务日期
     * @return 是否成功占用
     */
    private boolean claimAttempt(Long userId, LocalDate reportDate) {
        int claimed = logRepository.claimAttempt(userId, reportDate, MAX_ATTEMPTS);
        if (claimed == 0 && !logRepository.existsByUser_IdAndReportDate(userId, reportDate)) {
            try {
                SysDailyReportLog newLog = new SysDailyReportLog();
                newLog.setUserId(userId);
                newLog.setReportDate(reportDate);
                newLog.setAttemptCount((byte) 0);
                newLog.setStatus(DailyReportSendStatus.PENDING);
                newLog.setPermanentFailure((byte) 0);
                newLog.setCreateTime(Instant.now());
                newLog.setUpdateTime(Instant.now());
                logRepository.saveAndFlush(newLog);
            } catch (DataIntegrityViolationException e) {
                log.debug("每日报告发送记录并发插入，忽略，用户ID：{}，业务日期：{}", userId, reportDate);
            }
            claimed = logRepository.claimAttempt(userId, reportDate, MAX_ATTEMPTS);
        }
        if (claimed == 0) {
            log.debug("用户{}当日无需发送（已成功、已达上限或永久失败），业务日期：{}", userId, reportDate);
        }
        return claimed > 0;
    }

    /**
     * 处理发送结果并回写发送记录。
     *
     * @param userId     用户ID
     * @param reportDate 业务日期
     * @param result     发送结果
     * @return 是否发送成功
     */
    private boolean handleSendResult(Long userId, LocalDate reportDate, EmailSendResult result) {
        if (result == EmailSendResult.SUCCESS) {
            logRepository.markSuccess(userId, reportDate);
            log.info("每日冰箱报告发送成功，用户ID：{}，业务日期：{}", userId, reportDate);
            return true;
        }
        if (result == EmailSendResult.RECIPIENT_INVALID) {
            logRepository.markPermanentFailure(userId, reportDate, "收件人被拒收或邮箱无效");
            log.warn("每日冰箱报告被拒收，用户ID：{}，业务日期：{}", userId, reportDate);
            autoDisableIfNecessary(userId, reportDate);
            return false;
        }
        logRepository.markFailure(userId, reportDate, "邮件服务异常");
        return false;
    }

    /**
     * 连续多天收件人无效时自动关闭开关，避免持续退信。
     *
     * @param userId     用户ID
     * @param reportDate 业务日期
     */
    private void autoDisableIfNecessary(Long userId, LocalDate reportDate) {
        if (autoDisableAfterPermanentDays <= 0) {
            return;
        }
        LocalDate startDate = reportDate.minusDays(autoDisableAfterPermanentDays - 1L);
        long failedDays = logRepository.countPermanentFailureDays(userId, startDate, reportDate);
        if (failedDays >= autoDisableAfterPermanentDays) {
            settingService.disable(userId);
            log.warn("用户{}连续{}天收件人无效，已自动关闭每日冰箱报告", userId, autoDisableAfterPermanentDays);
        }
    }

    /**
     * 组装邮件模板上下文。
     *
     * @param user       用户
     * @param reportDate 业务日期
     * @param snapshot   昨日保鲜快照
     * @return 模板上下文
     */
    private DailyReportEmailContext buildContext(SysUser user, LocalDate reportDate, BizDailyFreshnessSnapshot snapshot) {
        BizDailyFreshnessSnapshot previous = snapshotRepository
                .findByUser_IdAndSnapshotDate(user.getId(), reportDate.minusDays(2))
                .orElse(null);
        Integer score = snapshot.getFreshnessScore();
        Integer delta = (previous != null && previous.getFreshnessScore() != null
                && previous.getFreshnessScore() >= 0)
                ? score - previous.getFreshnessScore()
                : null;

        List<ItemEntry> entries = collectExpiringEntries(user.getId(), reportDate);
        List<ItemEntry> expiredEntries = entries.stream()
                .filter(entry -> entry.daysUntilExpire() < 0)
                .toList();
        List<ItemEntry> criticalEntries = entries.stream()
                .filter(entry -> entry.daysUntilExpire() >= 0
                        && entry.daysUntilExpire() <= ItemExpiryEvaluator.CRITICAL_DAYS)
                .toList();
        List<ItemEntry> warningEntries = entries.stream()
                .filter(entry -> entry.daysUntilExpire() > ItemExpiryEvaluator.CRITICAL_DAYS
                        && entry.daysUntilExpire() <= ItemExpiryEvaluator.WARNING_DAYS)
                .toList();
        int expiring7dCount = (int) entries.stream()
                .filter(entry -> entry.daysUntilExpire() >= 0
                        && entry.daysUntilExpire() <= ItemExpiryEvaluator.NOTICE_DAYS)
                .count();

        String base = normalizeBaseUrl(baseUrl);
        String settingUrl = base + "/user/center";

        return DailyReportEmailContext.builder()
                .reportDateText(reportDate.format(REPORT_DATE_FORMATTER))
                .weekdayText(reportDate.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.CHINA))
                .score(score)
                .scoreDeltaText(buildScoreDeltaText(delta))
                .expiredItems(buildGroup(expiredEntries))
                .expiredTotal(expiredEntries.size())
                .expiredMore(Math.max(expiredEntries.size() - MAX_ITEMS_PER_GROUP, 0))
                .expiring1dItems(buildGroup(criticalEntries))
                .expiring1dTotal(criticalEntries.size())
                .expiring1dMore(Math.max(criticalEntries.size() - MAX_ITEMS_PER_GROUP, 0))
                .expiring3dItems(buildGroup(warningEntries))
                .expiring3dTotal(warningEntries.size())
                .expiring3dMore(Math.max(warningEntries.size() - MAX_ITEMS_PER_GROUP, 0))
                .fridgeCount(snapshot.getFridgeCount() == null ? 0 : snapshot.getFridgeCount())
                .itemCount(snapshot.getItemCount() == null ? 0 : snapshot.getItemCount())
                .capacityRateText(formatCapacityRate(snapshot.getCapacityRateAvg()))
                .expiring7dCount(expiring7dCount)
                .itemManageUrl(base + "/fridge/items")
                .purchaseUrl(base + "/purchase/plan")
                .dataCenterUrl(base + "/data-center/index")
                .settingUrl(settingUrl)
                .unsubscribeUrl(buildUnsubscribeUrl(base, settingUrl, user.getId()))
                .dataCutoffText(DATA_CUTOFF_TEXT)
                .scopeNoteText(SCOPE_NOTE_TEXT)
                .build();
    }

    /**
     * 按用户维度收集参与保质期计算的物品。
     *
     * @param userId 用户ID
     * @param today  业务日期
     * @return 物品条目列表
     */
    private List<ItemEntry> collectExpiringEntries(Long userId, LocalDate today) {
        List<BizFridge> fridges = fridgeRepository.findByOwner_IdAndIsDeletedFalse(userId, Sort.by("id"));
        List<BizFridge> enabledFridges = fridges.stream()
                .filter(fridge -> fridge.getStatus() == null || fridge.getStatus())
                .toList();
        if (enabledFridges.isEmpty()) {
            return List.of();
        }
        List<Long> fridgeIds = enabledFridges.stream().map(BizFridge::getId).toList();
        List<BizFridgeItem> items = itemRepository.findByFridgeIdsWithUnit(fridgeIds);
        List<ItemEntry> entries = new ArrayList<>();
        for (BizFridgeItem item : items) {
            if (!ItemExpiryEvaluator.isEvaluable(item)) {
                continue;
            }
            if (item.getItemNum() != null && item.getItemNum().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            Long days = ItemExpiryEvaluator.resolveDaysUntilExpire(item, today);
            if (days == null) {
                continue;
            }
            NotificationType type = ItemExpiryEvaluator.determineType(days);
            if (type == null) {
                continue;
            }
            String fridgeName = item.getFridge() != null ? item.getFridge().getFridgeName() : null;
            entries.add(new ItemEntry(days, DailyReportEmailContext.ItemRow.builder()
                    .itemName(truncateName(item.getItemName()))
                    .quantityText(formatQuantity(item))
                    .fridgeName(truncateName(fridgeName))
                    .daysText(formatDaysText(days))
                    .build()));
        }
        return entries;
    }

    /**
     * 按剩余天数升序取前若干条。
     *
     * @param entries 物品条目
     * @return 邮件展示行
     */
    private List<DailyReportEmailContext.ItemRow> buildGroup(List<ItemEntry> entries) {
        return entries.stream()
                .sorted(Comparator.comparingLong(ItemEntry::daysUntilExpire))
                .limit(MAX_ITEMS_PER_GROUP)
                .map(ItemEntry::row)
                .toList();
    }

    private String buildScoreDeltaText(Integer delta) {
        if (delta == null) {
            return "暂无昨日对比";
        }
        if (delta == 0) {
            return "与昨日持平";
        }
        return delta > 0 ? "较昨日 +" + delta : "较昨日 " + delta;
    }

    private String formatDaysText(long daysUntilExpire) {
        if (daysUntilExpire < 0) {
            return "已过期 " + Math.abs(daysUntilExpire) + " 天";
        }
        if (daysUntilExpire == 0) {
            return "今天到期";
        }
        return "还有 " + daysUntilExpire + " 天";
    }

    private String formatQuantity(BizFridgeItem item) {
        BigDecimal num = item.getItemNum();
        String numText = num == null ? "-" : num.stripTrailingZeros().toPlainString();
        String unit = item.getItemUnit() != null && item.getItemUnit().getUnitName() != null
                ? item.getItemUnit().getUnitName().trim()
                : "";
        return unit.isEmpty() ? numText : numText + " " + unit;
    }

    private String formatCapacityRate(BigDecimal rate) {
        if (rate == null) {
            return "-";
        }
        return rate.setScale(0, RoundingMode.HALF_UP).toPlainString() + "%";
    }

    private String truncateName(String name) {
        if (name == null || name.isBlank()) {
            return "-";
        }
        String trimmed = name.trim();
        if (trimmed.length() <= NAME_MAX_LENGTH) {
            return trimmed;
        }
        return trimmed.substring(0, NAME_MAX_LENGTH) + "…";
    }

    private String truncateError(String message) {
        if (message == null || message.isBlank()) {
            return "未知异常";
        }
        String trimmed = message.trim();
        return trimmed.length() <= LAST_ERROR_MAX_LENGTH ? trimmed : trimmed.substring(0, LAST_ERROR_MAX_LENGTH);
    }

    private String normalizeBaseUrl(String url) {
        String value = (url == null || url.isBlank()) ? "https://fridge-butler.top" : url.trim();
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private String buildUnsubscribeUrl(String base, String settingUrl, Long userId) {
        String token = tokenProvider.generateToken(userId);
        if (token == null) {
            return settingUrl;
        }
        return base + "/unsubscribe?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    /**
     * 邮件展示用的物品条目。
     *
     * @param daysUntilExpire 距离过期的剩余天数
     * @param row             邮件展示行
     */
    private record ItemEntry(long daysUntilExpire, DailyReportEmailContext.ItemRow row) {
    }
}
