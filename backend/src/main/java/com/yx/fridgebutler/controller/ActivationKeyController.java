package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.dto.activation.ActivationKeyVerifyRequest;
import com.yx.fridgebutler.service.ActivationKeyService;
import com.yx.fridgebutler.vo.auth.LoginVO;
import com.yx.fridgebutler.vo.Result;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * 用户激活密钥控制器
 * <p>提供激活密钥验证接口。</p>
 */
@Slf4j
@RestController
@RequestMapping("/activation-key")
@Tag(name = "activation-key", description = "激活密钥校验")
public class ActivationKeyController {

    /** 激活密钥服务 */
    @Autowired
    private ActivationKeyService activationKeyService;

    /**
     * 验证并绑定激活密钥
     *
     * @param request     HTTP 请求对象
     * @param verifyRequest 密钥验证请求
     * @return 登录信息（含新的 JWT Token）
     */
    @PostMapping("/verify")
    public Result<LoginVO> verifyKey(HttpServletRequest request,
                                     @Valid @RequestBody ActivationKeyVerifyRequest verifyRequest) {
        Long userId = (Long) request.getAttribute("userId");
        log.info("用户提交激活密钥，用户ID：{}", userId);
        LoginVO loginVO = activationKeyService.verifyKey(verifyRequest.getKeyCode(), userId);
        return Result.success(loginVO);
    }
}
