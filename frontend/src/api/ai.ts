import {
    aiChat,
    aiDeleteSession,
    aiGetSessionMessages,
    aiListSessions,
} from '@/api/generated/api/ai/ai'
import type {AIChatAttachment, AIChatRequest, AIChatWizardContext} from '@/api/generated/models'
import {useUserStore} from '@/stores/user'
import {replaceToLogin} from '@/utils/navigate'
import showMessage from '@/utils/message'

/**
 * AI 聊天接口（二期：history 由后端从数据库读取，前端无需透传）
 * @param {Object} params
 * @param {string} params.message - 用户输入内容
 * @param {string} [params.sessionId] - 会话ID，首次可不传
 * @param {Array} [params.attachments] - 附件列表 [{type, id, name, fridgeId?, fridgeName?}]
 * @param {number} [params.fridgeId] - 当前冰箱ID（物品向导场景）
 */
export function sendChatMessage(params: AIChatRequest) {
    return aiChat(params)
}

/**
 * SSE 事件解析结果。不同事件类型的 data 结构不同，这里保留 any 并在回调中按事件名读取。
 */
interface SSEEvent {
    event: string
    data: any
}

/**
 * AI 流式聊天请求选项
 */
export interface ChatStreamOptions {
    message: string
    sessionId?: string
    attachments?: AIChatAttachment[]
    wizardContext?: AIChatWizardContext
    fridgeId?: number
    onText?: (chunk: string) => void
    onCard?: (messageType: string, data: unknown) => void
    onDone?: (sessionId: string, suggestions: string[]) => void
    onError?: (msg: string) => void
    onReward?: (reward: unknown) => void
    signal?: AbortSignal
}

/**
 * 解析单条 SSE 事件字符串
 * @param raw 原始事件文本
 * @returns 解析后的事件对象，缺少事件名或数据时返回 null
 */
function parseSSEEvent(raw: string): SSEEvent | null {
    const lines = raw.split('\n')
    let event = ''
    let data = ''

    for (const line of lines) {
        if (line.startsWith('event:')) {
            event = line.slice(6).trim()
        } else if (line.startsWith('data:')) {
            data = line.slice(5).trim()
        }
    }

    if (!event || !data) return null

    try {
        return {event, data: JSON.parse(data)}
    } catch {
        return {event, data}
    }
}

/**
 * AI 流式聊天接口（SSE）
 * 使用原生 fetch 读取流式响应并解析事件，事件回调约定保持不变。
 * @param options 消息内容、会话信息与事件回调等选项
 */
export async function sendChatMessageStream({
                                                message,
                                                sessionId,
                                                attachments,
                                                wizardContext,
                                                fridgeId,
                                                onText,
                                                onCard,
                                                onDone,
                                                onError,
                                                onReward,
                                                signal
                                            }: ChatStreamOptions) {
    const userStore = useUserStore()

    // Token 过期检查（与 axios 拦截器保持一致）
    if (userStore.expireTime && Date.now() > userStore.expireTime) {
        showMessage.warning('登录已过期，请重新登录')
        userStore.logout()
        replaceToLogin()
        throw new Error('Token expired')
    }

    const token = userStore.token
    const baseURL = import.meta.env.VITE_API_BASE_URL || ''

    const response = await fetch(`${baseURL}/ai/chat/stream`, {
        method: 'POST',
        headers: {
            'Content-Type': 'application/json',
            'Authorization': `Bearer ${token}`
        },
        body: JSON.stringify({message, sessionId, attachments, wizardContext, fridgeId}),
        signal
    })

    if (!response.ok) {
        if (response.status === 401) {
            showMessage.error('登录已过期，请重新登录')
            userStore.logout()
            replaceToLogin()
            throw new Error('Unauthorized')
        }
        const err = await response.json().catch(() => ({}))
        if (response.status === 503) {
            const msg = err.message || 'AI 服务繁忙，请稍后重试'
            onError?.(msg)
            throw new Error('AI_SERVICE_UNAVAILABLE')
        }
        if (response.status === 403) {
            const msg = err.message || '无权访问该资源'
            onError?.(msg)
            throw new Error(msg)
        }
        throw new Error(err.message || `HTTP ${response.status}`)
    }

    const reader = response.body!.getReader()
    const decoder = new TextDecoder()
    let buffer = ''

    try {
        while (true) {
            const {done, value} = await reader.read()
            if (done) break

            buffer += decoder.decode(value, {stream: true}).replace(/\r\n/g, '\n')
            const events = buffer.split('\n\n')
            buffer = events.pop() || ''

            let hasEvent = false
            for (const event of events) {
                if (!event.trim()) continue
                hasEvent = true
                const parsed = parseSSEEvent(event)
                if (!parsed) continue

                switch (parsed.event) {
                    case 'text':
                        onText?.(parsed.data.chunk || '')
                        break
                    case 'card':
                        onCard?.(parsed.data.messageType, parsed.data.data)
                        break
                    case 'done':
                        onDone?.(parsed.data.sessionId, parsed.data.suggestions || [])
                        break
                    case 'error':
                        onError?.(parsed.data.message || '流式响应出错')
                        break
                    case 'reward':
                        onReward?.(parsed.data)
                        break
                }
            }

            // 让出主线程，让浏览器有机会渲染本轮更新
            if (hasEvent) {
                await new Promise<void>((resolve) => requestAnimationFrame(() => resolve()))
            }
        }

        // 处理最后残留的 buffer（可能没有 \n\n 结尾）
        if (buffer.trim()) {
            const parsed = parseSSEEvent(buffer)
            if (parsed) {
                switch (parsed.event) {
                    case 'text':
                        onText?.(parsed.data.chunk || '')
                        break
                    case 'card':
                        onCard?.(parsed.data.messageType, parsed.data.data)
                        break
                    case 'done':
                        onDone?.(parsed.data.sessionId, parsed.data.suggestions || [])
                        break
                    case 'error':
                        onError?.(parsed.data.message || '流式响应出错')
                        break
                    case 'reward':
                        onReward?.(parsed.data)
                        break
                }
            }
        }
    } finally {
        reader.releaseLock()
    }
}

/**
 * 查询当前用户的最近会话列表
 */
export function getChatSessions() {
    return aiListSessions()
}

/**
 * 删除指定会话
 * @param {string} sessionId - 会话ID
 */
export function deleteChatSession(sessionId: string) {
    return aiDeleteSession(sessionId)
}

/**
 * 查询指定会话的历史消息列表
 * @param {string} sessionId - 会话ID
 */
export function getChatSessionMessages(sessionId: string) {
    return aiGetSessionMessages(sessionId)
}
