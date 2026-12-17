import {
    systemGetBuildTime,
    systemGetPublicConfig,
    systemGetSystemInfo,
} from '@/api/generated/api/system/system'

/**
 * 系统管理 API 模块
 */

/**
 * 获取系统信息
 */
export function getSystemInfo() {
    // 失败时回退本地缓存，不打断页面
    return systemGetSystemInfo({silentError: true})
}

/**
 * 获取系统构建版本标识
 */
export function getSystemBuildTime() {
    return systemGetBuildTime({silentError: true})
}

/**
 * 获取公开系统配置（公告、系统描述等）
 */
export function getPublicConfig() {
    return systemGetPublicConfig()
}
