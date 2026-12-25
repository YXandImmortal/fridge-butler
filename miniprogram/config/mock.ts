/**
 * Mock 走查模式总开关。
 *
 * 默认关闭：上传前保持 false，登录页不会出现 Mock 入口，请求也不会被 Mock 拦截。
 * 本地需要走查时改成 true（仅开发版生效，体验版 / 正式版始终关闭），并且不要把这个改动提交上去。
 */
export const MOCK_MODE_ENABLED = false;
