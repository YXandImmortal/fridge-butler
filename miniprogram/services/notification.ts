import { http } from "./request";

/** 消息通知 */
export interface NotificationVO {
  id?: number;
  title?: string;
  content?: string;
  type?: string;
  typeLabel?: string;
  priority?: number;
  status?: string;
  actionType?: string;
  actionPayload?: Record<string, unknown>;
  createTime?: string;
  readTime?: string;
}

/** 消息摘要统计 */
export interface NotificationSummaryVO {
  totalUnread?: number;
  expiredCount?: number;
  expiringCriticalCount?: number;
  expiringWarningCount?: number;
  expiringNoticeCount?: number;
  capacityWarningCount?: number;
  importantNoticeCount?: number;
  bindEmailReminderCount?: number;
  systemNotificationCount?: number;
}

/** 消息列表查询参数 */
export interface NotificationListQuery {
  type?: string;
  status?: 0 | 1;
  page?: number;
  size?: number;
}

/** 消息中心轻量轮询聚合数据 */
export interface NotificationPollVO {
  unreadCount?: number;
  summary?: NotificationSummaryVO;
  latestImportantNotice?: NotificationVO | null;
}

/**
 * 查询当前登录用户的消息通知列表。
 */
export function listNotifications(query: NotificationListQuery = {}): Promise<NotificationVO[]> {
  const params: Record<string, string | number> = {};
  if (query.type) {
    params.type = query.type;
  }
  if (query.status !== undefined) {
    params.status = query.status;
  }
  if (query.page !== undefined) {
    params.page = query.page;
  }
  if (query.size !== undefined) {
    params.size = query.size;
  }
  return http.get<NotificationVO[]>("/notification/list", params);
}

/**
 * 获取当前登录用户的未读消息数量。
 */
export function getNotificationUnreadCount(): Promise<number> {
  return http.get<number>("/notification/unread-count");
}

/**
 * 获取当前登录用户的消息摘要统计。
 */
export function getNotificationSummary(): Promise<NotificationSummaryVO> {
  return http.get<NotificationSummaryVO>("/notification/summary");
}

/**
 * 标记指定消息为已读。
 */
export function markNotificationRead(id: number): Promise<void> {
  return http.patch<void>("/notification/read/" + id);
}

/**
 * 标记当前用户全部未读消息为已读。
 */
export function markAllNotificationsRead(): Promise<void> {
  return http.patch<void>("/notification/read-all");
}

/**
 * 删除指定消息（软删除）。
 */
export function deleteNotification(id: number): Promise<void> {
  return http.del<void>("/notification/" + id);
}

/**
 * 获取当前登录用户最新的未读重要通知。
 */
export function getLatestImportantNotification(): Promise<NotificationVO | null> {
  return http.get<NotificationVO | null>("/notification/latest-important");
}

/**
 * 获取消息中心轮询聚合数据（未读数、摘要、最新重要通知）。
 */
export function getNotificationPoll(): Promise<NotificationPollVO> {
  return http.get<NotificationPollVO>("/notification/poll");
}
