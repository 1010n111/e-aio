package com.eaio.app.web;

import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.ProtocolEndpointPaths;
import com.eaio.common.api.Result;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.exception.IdempotencyUnavailableException;
import com.eaio.common.exception.SystemException;
import com.eaio.iam.api.IamErrorCode;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final Set<Integer> SAML_BUSINESS_ERROR_CODES = Set.of(
            IamErrorCode.SSO_CONFIG_INVALID.getCode(),
            IamErrorCode.SSO_ASSERTION_INVALID.getCode(),
            IamErrorCode.IDP_MAPPING_FAILED.getCode(),
            IamErrorCode.IDP_BINDING_REQUIRED.getCode(),
            IamErrorCode.IDP_UNAVAILABLE.getCode());

    private final String samlLoginRedirect;

    public GlobalExceptionHandler(
            @Value("${eaio.iam.saml.login-redirect:/#/login}") String samlLoginRedirect) {
        this.samlLoginRedirect = samlLoginRedirect;
    }

    @ExceptionHandler(BusinessException.class)
    public Object handleBusiness(BusinessException e, HttpServletRequest request) {
        log.warn("业务失败：code={} uri={} message={}", e.getCode(), request.getRequestURI(), e.getMessage());
        Object saml = samlFailure(request, e);
        if (saml != null) {
            return saml;
        }
        Result<Object> result = new Result<>(e.getCode(), e.getMessage(), e.getData());
        result.setTraceId(MDC.get(TraceIdFilter.MDC_KEY));
        return result;
    }

    @ExceptionHandler(SystemException.class)
    public Object handleSystem(SystemException e, HttpServletRequest request) {
        log.error("系统异常：uri={}", request.getRequestURI(), e);
        Object saml = samlFailure(request, e);
        if (saml != null) {
            return saml;
        }
        return fail(ErrorCode.SYSTEM_ERROR.getCode(), ErrorCode.SYSTEM_ERROR.getMessage());
    }

    @ExceptionHandler(IdempotencyUnavailableException.class)
    public Object handleIdempotencyUnavailable(IdempotencyUnavailableException e, HttpServletRequest request) {
        log.error("幂等校验不可用：uri={}", request.getRequestURI(), e);
        Object saml = samlFailure(request, e);
        if (saml != null) {
            return saml;
        }
        return fail(ErrorCode.IDEMPOTENCY_UNAVAILABLE.getCode(), ErrorCode.IDEMPOTENCY_UNAVAILABLE.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    public Object handleAuthentication(AuthenticationException e, HttpServletRequest request) {
        log.debug("认证失败：uri={} message={}", request.getRequestURI(), e.getMessage());
        Object saml = samlFailure(request, e);
        if (saml != null) {
            return saml;
        }
        return fail(ErrorCode.UNAUTHORIZED.getCode(), ErrorCode.UNAUTHORIZED.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public Object handleAccessDenied(AccessDeniedException e, HttpServletRequest request) {
        log.debug("无权限：uri={} message={}", request.getRequestURI(), e.getMessage());
        Object saml = samlFailure(request, e);
        if (saml != null) {
            return saml;
        }
        return fail(ErrorCode.FORBIDDEN.getCode(), ErrorCode.FORBIDDEN.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, ConstraintViolationException.class})
    public Object handleValidation(Exception e, HttpServletRequest request) {
        log.debug("参数校验失败：uri={} message={}", request.getRequestURI(), e.getMessage());
        Object saml = samlFailure(request, e);
        if (saml != null) {
            return saml;
        }
        return fail(ErrorCode.PARAM_INVALID.getCode(), ErrorCode.PARAM_INVALID.getMessage());
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Object handleMissingParameter(MissingServletRequestParameterException e,
            HttpServletRequest request) {
        log.debug("缺少必要参数：uri={} name={}", request.getRequestURI(), e.getParameterName());
        Object saml = samlFailure(request, e);
        if (saml != null) {
            return saml;
        }
        return fail(ErrorCode.PARAM_MISSING.getCode(), ErrorCode.PARAM_MISSING.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Object handleUnreadable(HttpMessageNotReadableException e, HttpServletRequest request) {
        log.debug("报文不可读：uri={} message={}", request.getRequestURI(), e.getMessage());
        Object saml = samlFailure(request, e);
        if (saml != null) {
            return saml;
        }
        return fail(ErrorCode.PARAM_INVALID.getCode(), ErrorCode.PARAM_INVALID.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public Object handleUnexpected(Exception e, HttpServletRequest request) {
        log.error("未预期异常：uri={}", request.getRequestURI(), e);
        Object saml = samlFailure(request, e);
        if (saml != null) {
            return saml;
        }
        return fail(ErrorCode.SYSTEM_ERROR.getCode(), ErrorCode.SYSTEM_ERROR.getMessage());
    }

    private Object samlFailure(HttpServletRequest request, Exception ex) {
        String uri = ProtocolEndpointPaths.withinContext(request.getRequestURI(), request.getContextPath());
        if (!ProtocolEndpointPaths.isSaml2Path(uri)) {
            return null;
        }
        int code = ex instanceof BusinessException business
                && SAML_BUSINESS_ERROR_CODES.contains(business.getCode())
                ? business.getCode() : IamErrorCode.SSO_ASSERTION_INVALID.getCode();
        String target = samlLoginRedirect + (samlLoginRedirect.contains("?") ? "&" : "?")
                + "ssoError=" + code;
        return ResponseEntity.status(302).header(HttpHeaders.LOCATION, target).build();
    }

    private static Result<Void> fail(int code, String message) {
        Result<Void> result = Result.fail(code, message);
        result.setTraceId(MDC.get(TraceIdFilter.MDC_KEY));
        return result;
    }
}
