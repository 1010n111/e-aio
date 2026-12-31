package com.eaio.app.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.eaio.common.api.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiResponseAdviceTest {

    private final ApiResponseAdvice advice = new ApiResponseAdvice();

    @Test
    @DisplayName("SAML2 协议路径不被 Result 包装")
    void samlPathNotWrapped() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/saml2/metadata");
        request.setContextPath("/api");

        Object body = advice.beforeBodyWrite("<xml/>", null, MediaType.APPLICATION_XML,
                StringHttpMessageConverter.class, new ServletServerHttpRequest(request),
                new ServletServerHttpResponse(new MockHttpServletResponse()));

        assertThat(body).isEqualTo("<xml/>");
    }

    @Test
    @DisplayName("仅包含 /saml2/ 子串的未登记路径仍被 Result 包装")
    void unregisteredPathStillWrapped() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/iam/foo/saml2/bar");
        request.setContextPath("/api");

        Object body = advice.beforeBodyWrite("<xml/>", null, MediaType.APPLICATION_XML,
                StringHttpMessageConverter.class, new ServletServerHttpRequest(request),
                new ServletServerHttpResponse(new MockHttpServletResponse()));

        assertThat(body).isInstanceOf(Result.class);
        assertThat(((Result<?>) body).getData()).isEqualTo("<xml/>");
    }
}
