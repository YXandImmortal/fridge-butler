package com.yx.fridgebutler.exception;

import com.yx.fridgebutler.enums.ResultCode;
import com.yx.fridgebutler.vo.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 全局异常处理器
 * <p>
 * 统一捕获并处理系统中各类异常，将异常转换为标准化的错误响应返回给客户端。
 * 支持业务异常、参数校验异常、权限异常、请求方法不支持异常等多种场景。
 * </p>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    /**
     * 处理业务异常
     * <p>
     * 当系统抛出BusinessException时，该方法会捕获并处理异常，
     * 记录警告日志并返回统一的错误响应结果。
     * HTTP 状态码与业务错误码对齐（如 401/403/404/503 等）。
     * </p>
     *
     * @param e 业务异常对象，包含错误码和错误信息
     * @return 统一的错误响应结果，包含异常中的错误码和错误消息
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusinessException(BusinessException e) {
        log.warn("业务异常：{}", e.getMessage());
        HttpStatus httpStatus = e.getHttpStatus() != null ? e.getHttpStatus() : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(httpStatus).body(Result.error(e.getCode(), e.getMessage()));
    }

    /**
     * 处理参数绑定异常
     * <p>
     * 当系统抛出BindException时，该方法会捕获并处理异常，
     * 按照优先级顺序提取参数校验失败的错误信息：
     * 优先返回account字段的错误信息，其次返回password字段的错误信息，
     * 最后返回其他字段的错误信息。
     * 记录警告日志并返回400错误响应。
     * </p>
     *
     * @param e 绑定异常对象，包含参数校验的错误信息
     * @return 统一的错误响应结果，包含400状态码和参数校验失败的错误消息
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBindException(BindException e) {
        String message;

        if (e.getBindingResult().hasFieldErrors("account")) {
            message = Objects.requireNonNull(e.getBindingResult().getFieldError("account")).getDefaultMessage();
        } else if (e.getBindingResult().hasFieldErrors("password")) {
            message = Objects.requireNonNull(e.getBindingResult().getFieldError("password")).getDefaultMessage();
        } else {
            FieldError fieldError = e.getBindingResult().getFieldError();
            message = fieldError != null ? fieldError.getDefaultMessage() : ResultCode.BAD_REQUEST.getMessage();
        }

        log.warn("参数校验异常：{}", message);
        return Result.error(ResultCode.BAD_REQUEST, message);
    }

    /**
     * 处理缺少必填请求参数异常
     *
     * @param e 缺少请求参数异常
     * @return 400 错误响应
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<Void> handleMissingServletRequestParameter(MissingServletRequestParameterException e) {
        log.warn("缺少请求参数：{}", e.getParameterName());
        return Result.error(ResultCode.BAD_REQUEST, "缺少必填参数：" + e.getParameterName());
    }

    /**
     * 处理参数类型转换异常
     *
     * @param e 参数类型不匹配异常
     * @return 400 错误响应
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result<Void> handleMethodArgumentTypeMismatch(MethodArgumentTypeMismatchException e) {
        log.warn("请求参数类型错误：参数名={}，参数值={}", e.getName(), e.getValue());
        return Result.error(ResultCode.BAD_REQUEST, "参数格式不正确：" + e.getName());
    }

    /**
     * 处理请求体不可读异常
     *
     * @param e 请求体解析异常
     * @return 400 错误响应
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleHttpMessageNotReadable(HttpMessageNotReadableException e) {
        log.warn("请求体解析失败：{}", e.getMostSpecificCause().getMessage());
        return Result.error(ResultCode.BAD_REQUEST, "请求体格式错误，请检查 JSON 格式");
    }

    /**
     * 处理其它请求参数绑定异常
     *
     * @param e 请求参数绑定异常
     * @return 400 错误响应
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(ServletRequestBindingException.class)
    public Result<Void> handleServletRequestBinding(ServletRequestBindingException e) {
        log.warn("请求参数绑定失败：{}", e.getMessage());
        return Result.error(ResultCode.BAD_REQUEST, "请求参数不完整或格式错误");
    }

    /**
     * 处理权限不足异常（Controller/AOP 层抛出）
     * <p>
     * 捕获 AccessDeniedException，返回 403 统一响应。
     * 注意：Spring Security Filter 层抛出的权限异常需在 SecurityConfig 中配置。
     * </p>
     *
     * @param e 权限不足异常
     * @return 403 错误响应
     */
    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ExceptionHandler(AccessDeniedException.class)
    public Result<Void> handleAccessDenied(AccessDeniedException e) {
        log.warn("权限不足：{}", e.getMessage());
        return Result.error(ResultCode.FORBIDDEN);
    }

    /**
     * 处理请求体参数校验异常（@RequestBody + @Valid）
     * <p>
     * 当接口入参使用 @RequestBody 结合 @Valid 校验失败时触发。
     * 收集所有字段错误，拼接为逗号分隔的字符串返回。
     * </p>
     *
     * @param e 参数校验异常
     * @return 400 错误响应，包含具体字段校验失败信息
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining(", "));
        log.warn("参数校验异常：{}", msg);
        return Result.error(ResultCode.BAD_REQUEST, msg);
    }

    /**
     * 处理请求方法不支持异常
     * <p>
     * 当客户端使用了服务端不支持的 HTTP 方法（如 POST 接口用了 GET）时触发。
     * </p>
     *
     * @param e HTTP 方法不支持异常
     * @return 405 错误响应
     */
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Result<Void> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.warn("请求方法不支持：{}", e.getMessage());
        return Result.error(ResultCode.METHOD_NOT_ALLOWED);
    }

    /**
     * 处理非法参数异常
     *
     * @param e 非法参数异常
     * @return 400 错误响应
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(IllegalArgumentException.class)
    public Result<Void> handleIllegalArgument(IllegalArgumentException e) {
        log.warn("非法参数：{}", e.getMessage());
        return Result.error(ResultCode.BAD_REQUEST, "请求参数非法：" + e.getMessage());
    }

    /**
     * 处理日期格式解析异常
     *
     * @param e 日期解析异常
     * @return 400 错误响应
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(DateTimeParseException.class)
    public Result<Void> handleDateTimeParse(DateTimeParseException e) {
        log.warn("日期格式错误：{}", e.getMessage());
        return Result.error(ResultCode.DATE_FORMAT_ERROR);
    }

    /**
     * 处理数据库数据冲突异常
     *
     * @param e 数据完整性冲突异常
     * @return 409 错误响应
     */
    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(DataIntegrityViolationException.class)
    public Result<Void> handleDataIntegrityViolation(DataIntegrityViolationException e) {
        log.warn("数据冲突：{}", e.getMessage());
        return Result.error(ResultCode.DATA_CONFLICT);
    }

    /**
     * 处理系统异常
     * <p>
     * 当系统抛出未捕获的Exception时，该方法会作为全局异常处理器捕获异常，
     * 记录错误日志并返回500服务器内部错误的统一响应结果。
     * </p>
     *
     * @param e 异常对象，包含异常的详细信息
     * @return 统一的错误响应结果，包含500状态码和通用的服务器错误消息
     */
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e) {
        log.error("系统异常", e);
        return Result.error(ResultCode.SERVER_ERROR);
    }
}
