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
  createTime?: string;
}

/** 消息中心轻量轮询聚合数据 */
export interface NotificationPollVO {
  unreadCount?: number;
  summary?: unknown;
  latestImportantNotice?: NotificationVO | null;
}

/**
 * 获取消息中心轮询聚合数据（未读数、摘要、最新重要通知）。
 */
export function getNotificationPoll(): Promise<NotificationPollVO> {
  return http.get<NotificationPollVO>("/notification/poll");
}
