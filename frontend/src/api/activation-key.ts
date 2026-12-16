import {
    activationKeyVerifyKey,
} from '@/api/generated/api/activation-key/activation-key'
import type {ActivationKeyVerifyRequest} from '@/api/generated/models'

/**
 * 激活密钥 API 模块
 */

/**
 * 验证并绑定激活密钥
 */
export const verifyActivationKey = (data: ActivationKeyVerifyRequest) => activationKeyVerifyKey(data)
