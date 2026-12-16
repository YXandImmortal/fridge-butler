import type { AxiosRequestConfig } from 'axios'
import request from '@/utils/request'

/**
 * Orval 生成客户端使用的自定义 Axios mutator。
 * <p>
 * 复用项目统一的 Axios 实例与请求/响应拦截器（JWT 注入、业务码与错误提示处理）。
 * 现有响应拦截器已经返回后端统一 Result 包装对象（response.data），因此这里直接
 * 返回 request<T>(...) 的结果，不再二次解包，保证生成函数的响应类型与实际运行时一致。
 * </p>
 *
 * @param config Orval 生成的 Axios 请求配置
 * @param options 调用方传入的额外 Axios 请求选项（如 signal）
 * @returns 后端统一响应包装对象
 */
export const orvalRequest = <T>(
    config: AxiosRequestConfig,
    options?: AxiosRequestConfig,
): Promise<T> => {
    return request<T>({...config, ...options})
}
