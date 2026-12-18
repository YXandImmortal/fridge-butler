package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.dto.notification.NotificationListQueryRequest;
import com.yx.fridgebutler.service.NotificationService;
import com.yx.fridgebutler.vo.Result;
import com.yx.fridgebutler.vo.notification.NotificationPollVO;
import com.yx.fridgebutler.vo.notification.NotificationSummaryVO;
import com.yx.fridgebutler.vo.notification.NotificationVO;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 消息通知控制器
 * <p>
 * 处理消息通知的查询、已读标记、删除等操作。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/notification")
@Tag(name = "notification", description = "通知与重要通知")
public class NotificationController {

    /** 通知服务 */
    @Autowired
    private NotificationService notificationService;

    /**
     * 查询当前登录用户的消息通知列表。
     *
     * @param request 查询参数（类型、状态、分页，页码从1开始，每页数量1~100）
     * @return 消息通知列表
     */
    @GetMapping("/list")
    public Result<List<NotificationVO>> list(@Valid @ParameterObject NotificationListQueryRequest request) {
        List<NotificationVO> result = notificationService.listNotifications(
                request.getType(), request.getStatus(), request.getPage(), request.getSize());
        log.info("查询消息列表成功，类型：{}，状态：{}，数量：{}",
                request.getType(), request.getStatus(), result.size());
        return Result.success(result);
    }

    /**
     * 获取当前登录用户的未读消息数量。
     *
     * @return 未读消息数量
     */
    @GetMapping("/unread-count")
    public Result<Long> unreadCount() {
        Long count = notificationService.getUnreadCount();
        return Result.success(count);
    }

    /**
     * 获取当前登录用户的消息摘要统计。
     * <p>返回各类型未读消息数量，用于前端角标展示。</p>
     *
     * @return 消息摘要统计
     */
    @GetMapping("/summary")
    public Result<NotificationSummaryVO> summary() {
        NotificationSummaryVO result = notificationService.getSummary();
        return Result.success(result);
    }

    /**
     * 获取当前登录用户的消息轮询聚合数据。
     * <p>一次返回未读总数、分类摘要与最新未读重要通知，供前端轻量轮询使用。</p>
     *
     * @return 轮询聚合数据
     */
    @GetMapping("/poll")
    public Result<NotificationPollVO> poll() {
        log.debug("查询消息轮询聚合数据");
        return Result.success(notificationService.getPollData());
    }

    /**
     * 标记指定消息为已读。
     *
     * @param id 消息ID
     * @return 操作成功的响应结果
     */
    @PatchMapping("/read/{id}")
    public Result<Void> markAsRead(@PathVariable Long id) {
        notificationService.markAsRead(id);
        log.info("标记消息已读，消息ID：{}", id);
        return Result.success(null);
    }

    /**
     * 标记当前用户的所有未读消息为已读。
     *
     * @return 操作成功的响应结果
     */
    @PatchMapping("/read-all")
    public Result<Void> markAllAsRead() {
        notificationService.markAllAsRead();
        log.info("标记全部消息已读");
        return Result.success(null);
    }

    /**
     * 删除指定消息（软删除）。
     *
     * @param id 消息ID
     * @return 操作成功的响应结果
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        notificationService.deleteNotification(id);
        log.info("删除消息成功，消息ID：{}", id);
        return Result.success(null);
    }

    /**
     * 获取当前登录用户最新的未读重要通知。
     *
     * @return 最新的未读重要通知，不存在时返回 null
     */
    @GetMapping("/latest-important")
    public Result<NotificationVO> latestImportant() {
        NotificationVO result = notificationService.getLatestImportantNotice();
        return Result.success(result);
    }
}
