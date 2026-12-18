package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.enums.ResultCode;
import com.yx.fridgebutler.vo.Result;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Actuator 未暴露路径兜底控制器
 * <p>
 * 仅承接未匹配到 Actuator 端点的 /actuator/** 请求，统一返回 404，
 * 避免被静态资源处理器抛出 NoResourceFoundException 后由全局异常处理器转换为 500。
 * 该控制器不写入 OpenAPI 文档。
 * </p>
 */
@Hidden
@RestController
public class ActuatorNotFoundController {

    /**
     * 未暴露或未匹配的 Actuator 路径统一返回 404。
     *
     * @return 404 统一响应
     */
    @RequestMapping("/actuator/**")
    public ResponseEntity<Result<Void>> handleNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Result.error(ResultCode.NOT_FOUND));
    }
}
