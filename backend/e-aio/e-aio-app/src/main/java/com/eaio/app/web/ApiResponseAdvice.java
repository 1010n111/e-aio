package com.eaio.app.web;

import com.eaio.common.api.ProtocolEndpointPaths;
import com.eaio.common.api.Result;
import org.slf4j.MDC;
import org.springframework.core.MethodParameter;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@RestControllerAdvice
public class ApiResponseAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
            Class<? extends HttpMessageConverter<?>> selectedConverterType, ServerHttpRequest request,
            ServerHttpResponse response) {
        if (body instanceof Result<?> || body instanceof Resource) {
            return body;
        }
        String contextPath = request instanceof ServletServerHttpRequest servletRequest
                ? servletRequest.getServletRequest().getContextPath() : "";
        String path = ProtocolEndpointPaths.withinContext(request.getURI().getPath(), contextPath);
        if (ProtocolEndpointPaths.isSaml2Path(path)) {
            return body;
        }
        Result<Object> result = Result.ok(body);
        result.setTraceId(MDC.get(TraceIdFilter.MDC_KEY));
        return result;
    }
}
