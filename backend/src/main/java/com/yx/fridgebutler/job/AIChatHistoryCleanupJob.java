package com.yx.fridgebutler.job;

import com.yx.fridgebutler.entity.AiChatSession;
import com.yx.fridgebutler.repository.AiChatMessageRepository;
import com.yx.fridgebutler.repository.AiChatSessionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * AI 聊天历史清理定时任务。
 * <p>两阶段清理策略：</p>
 * <ol>
 *   <li>软删除：将超期会话标记为已删除（前端不可见）</li>
 *   <li>物理删除：彻底删除已软删一段时间的数据，释放存储空间</li>
 * </ol>
 */
@Slf4j
@Component
public class AIChatHistoryCleanupJob {

    /** AI 聊天会话数据访问层 */
    @Autowired
    private AiChatSessionRepository sessionRepository;

    /** AI 聊天消息数据访问层 */
    @Autowired
    private AiChatMessageRepository messageRepository;

    /** 会话保留天数（软删除阈值），默认 7 天 */
    @Value("${ai.history.retention-days:7}")
    private int retentionDays;

    /** 物理删除天数（彻底清理阈值），默认 30 天 */
    @Value("${ai.history.purge-days:30}")
    private int purgeDays;

    /**
     * 每天凌晨 3:00 执行：软删除超期会话。
     * <p>将 last_active_time 早于 retentionDays 的会话标记为已删除。</p>
     */
    @Scheduled(cron = "${job.ai-chat-soft-delete-cron:0 0 3 * * ?}", zone = "Asia/Shanghai")
    public void softDeleteExpiredSessions() {
        long startTime = System.currentTimeMillis();
        log.info("定时任务开始：软删除超期 AI 聊天会话，保留天数：{}", retentionDays);
        try {
            Instant cutoff = Instant.now().minusSeconds((long) retentionDays * 24 * 3600);
            List<AiChatSession> expiredSessions = sessionRepository
                    .findByLastActiveTimeBeforeAndIsDeleted(cutoff, (byte) 0);

            if (expiredSessions.isEmpty()) {
                log.debug("无超期 AI 会话需要软删除");
                log.info("定时任务完成：软删除超期 AI 聊天会话，无待处理数据，耗时{}ms", System.currentTimeMillis() - startTime);
                return;
            }

            for (AiChatSession session : expiredSessions) {
                session.setIsDeleted((byte) 1);
            }
            sessionRepository.saveAll(expiredSessions);
            log.info("定时任务完成：软删除超期 AI 会话 {} 条，cutoff={}，耗时{}ms",
                    expiredSessions.size(), cutoff, System.currentTimeMillis() - startTime);
        } catch (RuntimeException e) {
            log.error("定时任务执行失败：软删除超期 AI 聊天会话", e);
            throw e;
        }
    }

    /**
     * 每天凌晨 4:00 执行：物理删除已软删的数据。
     * <p>将已软删且 last_active_time 早于 purgeDays 的会话及其消息彻底删除。</p>
     */
    @Scheduled(cron = "${job.ai-chat-purge-cron:0 0 4 * * ?}", zone = "Asia/Shanghai")
    @Transactional(rollbackFor = Exception.class)
    public void purgeSoftDeletedData() {
        long startTime = System.currentTimeMillis();
        log.info("定时任务开始：物理删除已软删 AI 聊天会话，清理天数：{}", purgeDays);
        try {
            Instant cutoff = Instant.now().minusSeconds((long) purgeDays * 24 * 3600);
            List<AiChatSession> sessionsToPurge = sessionRepository
                    .findByLastActiveTimeBeforeAndIsDeleted(cutoff, (byte) 1);

            if (sessionsToPurge.isEmpty()) {
                log.debug("无已软删 AI 会话需要物理删除");
                log.info("定时任务完成：物理删除已软删 AI 聊天会话，无待处理数据，耗时{}ms", System.currentTimeMillis() - startTime);
                return;
            }

            List<String> sessionIds = sessionsToPurge.stream()
                    .map(AiChatSession::getSessionId)
                    .toList();

            messageRepository.deleteBySessionSessionIdIn(sessionIds);
            sessionRepository.deleteAll(sessionsToPurge);
            log.info("定时任务完成：物理删除已软删 AI 会话 {} 条及其消息，耗时{}ms",
                    sessionsToPurge.size(), System.currentTimeMillis() - startTime);
        } catch (RuntimeException e) {
            log.error("定时任务执行失败：物理清理 AI 聊天会话", e);
            throw e;
        }
    }
}
