package com.yx.fridgebutler.exception;

import com.yx.fridgebutler.enums.ResultCode;
import com.yx.fridgebutler.vo.Result;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.format.DateTimeParseException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 全局异常处理器响应码与文案测试。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handleBindExceptionPrefersAccountFieldError() {
        BindException exception = new BindException(new Object(), "target");
        exception.getBindingResult().addError(new FieldError("target", "password", "密码错误"));
        exception.getBindingResult().addError(new FieldError("target", "account", "账号错误"));

        Result<Void> result = handler.handleBindException(exception);

        assertThat(result.getCode()).isEqualTo(400);
        assertThat(result.getMessage()).isEqualTo("账号错误");
        assertThat(result.getData()).isNull();
    }

    @Test
    void handleBindExceptionFallsBackToDefaultMessage() {
        BindException exception = new BindException(new Object(), "target");

        Result<Void> result = handler.handleBindException(exception);

        assertThat(result.getCode()).isEqualTo(ResultCode.BAD_REQUEST.getCode());
        assertThat(result.getMessage()).isEqualTo(ResultCode.BAD_REQUEST.getMessage());
    }

    @Test
    void handleMethodArgumentNotValidJoinsFieldErrors() throws Exception {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        bindingResult.addError(new FieldError("request", "username", "用户名不能为空"));
        bindingResult.addError(new FieldError("request", "password", "密码不能为空"));
        MethodParameter parameter = new MethodParameter(String.class.getMethod("substring", int.class), 0);
        MethodArgumentNotValidException exception = new MethodArgumentNotValidException(parameter, bindingResult);

        Result<Void> result = handler.handleMethodArgumentNotValid(exception);

        assertThat(result.getCode()).isEqualTo(400);
        assertThat(result.getMessage()).isEqualTo("username: 用户名不能为空, password: 密码不能为空");
    }

    @Test
    void handleMissingServletRequestParameterReturnsBadRequest() {
        Result<Void> result = handler.handleMissingServletRequestParameter(
                new MissingServletRequestParameterException("timestamp", "long"));

        assertThat(result.getCode()).isEqualTo(400);
        assertThat(result.getMessage()).isEqualTo("缺少必填参数：timestamp");
    }

    @Test
    void handleMethodArgumentTypeMismatchReturnsBadRequest() throws Exception {
        MethodParameter parameter = new MethodParameter(String.class.getMethod("substring", int.class), 0);
        MethodArgumentTypeMismatchException exception = new MethodArgumentTypeMismatchException(
                "abc", Long.class, "id", parameter, null);

        Result<Void> result = handler.handleMethodArgumentTypeMismatch(exception);

        assertThat(result.getCode()).isEqualTo(400);
        assertThat(result.getMessage()).isEqualTo("参数格式不正确：id");
    }

    @Test
    void handleHttpMessageNotReadableReturnsBadRequest() {
        Result<Void> result = handler.handleHttpMessageNotReadable(
                new HttpMessageNotReadableException("bad json", (HttpInputMessage) null));

        assertThat(result.getCode()).isEqualTo(400);
        assertThat(result.getMessage()).isEqualTo("请求体格式错误，请检查 JSON 格式");
    }

    @Test
    void handleServletRequestBindingReturnsBadRequest() {
        Result<Void> result = handler.handleServletRequestBinding(
                new ServletRequestBindingException("绑定失败"));

        assertThat(result.getCode()).isEqualTo(400);
        assertThat(result.getMessage()).isEqualTo("请求参数不完整或格式错误");
    }

    @Test
    void handleAccessDeniedReturnsForbidden() {
        Result<Void> result = handler.handleAccessDenied(new AccessDeniedException("denied"));

        assertThat(result.getCode()).isEqualTo(403);
        assertThat(result.getMessage()).isEqualTo("禁止访问");
    }

    @Test
    void handleMethodNotSupportedReturnsMethodNotAllowed() {
        Result<Void> result = handler.handleMethodNotSupported(
                new HttpRequestMethodNotSupportedException("GET"));

        assertThat(result.getCode()).isEqualTo(405);
        assertThat(result.getMessage()).isEqualTo("请求方法不支持");
    }

    @Test
    void handleIllegalArgumentReturnsBadRequestWithDetail() {
        Result<Void> result = handler.handleIllegalArgument(new IllegalArgumentException("bad"));

        assertThat(result.getCode()).isEqualTo(400);
        assertThat(result.getMessage()).isEqualTo("请求参数非法：bad");
    }

    @Test
    void handleDateTimeParseReturnsDateFormatError() {
        Result<Void> result = handler.handleDateTimeParse(
                new DateTimeParseException("bad", "2026-13-01", 0));

        assertThat(result.getCode()).isEqualTo(400);
        assertThat(result.getMessage()).isEqualTo("日期格式错误，请检查输入格式");
    }

    @Test
    void handleDataIntegrityViolationReturnsDataConflict() {
        Result<Void> result = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("duplicate"));

        assertThat(result.getCode()).isEqualTo(409);
        assertThat(result.getMessage()).isEqualTo("数据冲突，请检查是否存在重复或关联数据");
    }

    @Test
    void handleExceptionReturnsServerError() {
        Result<Void> result = handler.handleException(new RuntimeException("boom"));

        assertThat(result.getCode()).isEqualTo(500);
        assertThat(result.getMessage()).isEqualTo("服务器内部错误，请稍后重试");
    }

    @Test
    void handleBusinessExceptionPreservesCodeStatusAndMessage() {
        BusinessException exception = new BusinessException(461, HttpStatus.FORBIDDEN, "账号已被禁用");

        ResponseEntity<Result<Void>> response = handler.handleBusinessException(exception);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo(461);
        assertThat(response.getBody().getMessage()).isEqualTo("账号已被禁用");
    }

    @Test
    void handleBusinessExceptionFallsBackToBadRequestWhenHttpStatusNull() {
        BusinessException exception = new BusinessException(400, null, "参数错误");

        ResponseEntity<Result<Void>> response = handler.handleBusinessException(exception);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo(400);
        assertThat(response.getBody().getMessage()).isEqualTo("参数错误");
    }

    @Test
    void resultErrorWithResultCodeAndMessageUsesEnumCode() {
        Result<Void> result = Result.error(ResultCode.BAD_REQUEST, "自定义错误");

        assertThat(result.getCode()).isEqualTo(400);
        assertThat(result.getMessage()).isEqualTo("自定义错误");
        assertThat(result.getData()).isNull();
    }
}
