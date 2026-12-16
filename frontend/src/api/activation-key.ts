import {
    activationKeyGetActivationStatus,
    activationKeyVerifyKey,
} from '@/api/generated/api/activation-key/activation-key'
import type {ActivationKeyVerifyRequest} from '@/api/generated/models'

/**
 * 激活密钥 API 模块
 */

/**
 * 查询当前用户的激活状态
 */
export const getActivationStatus = () => activationKeyGetActivationStatus()

/**
 * 验证并绑定激活密钥
 */
export const verifyActivationKey = (data: ActivationKeyVerifyRequest) => activationKeyVerifyKey(data)
