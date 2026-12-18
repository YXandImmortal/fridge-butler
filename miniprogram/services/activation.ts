import { http } from "./request";
import type { LoginVO } from "./auth";

/** 激活密钥验证请求参数 */
export interface ActivationKeyVerifyRequest {
  keyCode: string;
}

/**
 * 使用激活密钥完成账号激活；成功后返回新的登录令牌与用户信息。
 */
export function verifyActivationKey(keyCode: string): Promise<LoginVO> {
  return http.post<LoginVO>(
    "/activation-key/verify",
    { keyCode } satisfies ActivationKeyVerifyRequest,
  );
}
