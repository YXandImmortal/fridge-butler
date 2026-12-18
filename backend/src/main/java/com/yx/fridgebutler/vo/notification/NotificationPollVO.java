package com.yx.fridgebutler.vo.notification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 消息中心轻量轮询聚合 VO
 * <p>一次返回未读总数、分类摘要与最新未读重要通知，减少前端轮询请求次数。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationPollVO {

    /** 未读总数 */
    private Long unreadCount;

    /** 各类型未读摘要 */
    private NotificationSummaryVO summary;

    /** 最新未读重要通知，可为 null */
    private NotificationVO latestImportantNotice;
}
