package com.eaio.app.web;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.Result;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.exception.IdempotencyUnavailableException;
import com.eaio.common.exception.SystemException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public Result<Object> handleBusiness(BusinessException e, HttpServletRequest request) {
        log.warn("业务失败：code={} uri={} message={}", e.getCode(), request.getRequestURI(), e.getMessage());
        Result<Object> result = new Result<>(e.getCode(), e.getMessage(), e.getData());
        result.setTraceId(MDC.get(TraceIdFilter.MDC_KEY));
        return result;
    }

    @ExceptionHandler(SystemException.class)
    public Result<Void> handleSystem(SystemException e, HttpServletRequest request) {
        log.error("系统异常：uri={}", request.getRequestURI(), e);
        return fail(ErrorCode.SYSTEM_ERROR.getCode(), ErrorCode.SYSTEM_ERROR.getMessage());
    }

    @ExceptionHandler(IdempotencyUnavailableException.class)
    public Result<Void> handleIdempotencyUnavailable(IdempotencyUnavailableException e, HttpServletRequest request) {
        log.error("幂等校验不可用：uri={}", request.getRequestURI(), e);
        return fail(ErrorCode.IDEMPOTENCY_UNAVAILABLE.getCode(), ErrorCode.IDEMPOTENCY_UNAVAILABLE.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    public Result<Void> handleAuthentication(AuthenticationException e, HttpServletRequest request) {
        log.debug("认证失败：uri={} message={}", request.getRequestURI(), e.getMessage());
        return fail(ErrorCode.UNAUTHORIZED.getCode(), ErrorCode.UNAUTHORIZED.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public Result<Void> handleAccessDenied(AccessDeniedException e, HttpServletRequest request) {
        log.debug("无权限：uri={} message={}", request.getRequestURI(), e.getMessage());
        return fail(ErrorCode.FORBIDDEN.getCode(), ErrorCode.FORBIDDEN.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, ConstraintViolationException.class})
    public Result<Void> handleValidation(Exception e, HttpServletRequest request) {
        log.debug("参数校验失败：uri={} message={}", request.getRequestURI(), e.getMessage());
        return fail(ErrorCode.PARAM_INVALID.getCode(), ErrorCode.PARAM_INVALID.getMessage());
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<Void> handleMissingParameter(MissingServletRequestParameterException e,
            HttpServletRequest request) {
        log.debug("缺少必要参数：uri={} name={}", request.getRequestURI(), e.getParameterName());
        return fail(ErrorCode.PARAM_MISSING.getCode(), ErrorCode.PARAM_MISSING.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleUnreadable(HttpMessageNotReadableException e, HttpServletRequest request) {
        log.debug("报文不可读：uri={} message={}", request.getRequestURI(), e.getMessage());
        return fail(ErrorCode.PARAM_INVALID.getCode(), ErrorCode.PARAM_INVALID.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleUnexpected(Exception e, HttpServletRequest request) {
        log.error("未预期异常：uri={}", request.getRequestURI(), e);
        return fail(ErrorCode.SYSTEM_ERROR.getCode(), ErrorCode.SYSTEM_ERROR.getMessage());
    }

    private static Result<Void> fail(int code, String message) {
        Result<Void> result = Result.fail(code, message);
        result.setTraceId(MDC.get(TraceIdFilter.MDC_KEY));
        return result;
    }
}
