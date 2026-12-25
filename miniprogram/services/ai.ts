import { http } from "./request";

/** 引用的附件（冰箱或物品） */
export interface AIChatAttachment {
  type: "fridge" | "item" | string;
  id: number;
  name?: string;
  fridgeId?: number;
  fridgeName?: string;
}

/** 向导上下文（多步骤流程中由前端附加） */
export interface AIChatWizardContext {
  type: string;
  currentStep?: number;
  formData?: Record<string, unknown>;
}

/** 对话请求 */
export interface AIChatRequest {
  /** 用户输入，最长 2000；只发附件时可为空字符串 */
  message: string;
  /** 会话 ID，首次不传，之后透传 */
  sessionId?: string;
  attachments?: AIChatAttachment[];
  wizardContext?: AIChatWizardContext;
  fridgeId?: number;
}

/** AI 回复内容 */
export interface AIChatReplyVO {
  messageType?: string;
  text?: string;
  data?: unknown;
}

/** 对话响应 */
export interface AIChatDataVO {
  sessionId?: string;
  reply?: AIChatReplyVO;
  suggestions?: string[];
  expGained?: number;
  dailyExpToday?: number;
  dailyExpLimit?: number;
  leveledUp?: boolean;
  currentLevel?: number;
  badgesUnlocked?: Array<{ name?: string }>;
}

/** 会话列表项 */
export interface AIChatSessionVO {
  sessionId?: string;
  title?: string;
  lastActiveTime?: string;
}

/** 历史消息 */
export interface AIChatMessageVO {
  role?: string;
  content?: string;
  messageType?: string;
  data?: unknown;
  attachments?: AIChatAttachment[];
  createTime?: string;
}

/**
 * 发送对话消息（非流式）。
 */
export function sendChatMessage(data: AIChatRequest): Promise<AIChatDataVO> {
  return http.post<AIChatDataVO>("/ai/chat", data);
}

/**
 * 查询当前用户的会话列表（按最后活跃时间倒序）。
 */
export function listChatSessions(): Promise<AIChatSessionVO[]> {
  return http.get<AIChatSessionVO[]>("/ai/chat/sessions");
}

/**
 * 软删除指定会话。
 */
export function deleteChatSession(sessionId: string): Promise<void> {
  return http.del<void>(`/ai/chat/session/${encodeURIComponent(sessionId)}`);
}

/**
 * 查询指定会话的历史消息（按时间升序）。
 */
export function getChatSessionMessages(sessionId: string): Promise<AIChatMessageVO[]> {
  return http.get<AIChatMessageVO[]>(`/ai/chat/session/${encodeURIComponent(sessionId)}/messages`);
}
