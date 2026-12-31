package com.eaio.app.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.eaio.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

class GlobalExceptionHandlerSamlTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler("/#/login?from=portal");

    @Test
    void samlPathsRedirectErrorsInsteadOfReturningResultJson() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/saml2/metadata");
        request.setContextPath("/api");

        Object response = handler.handleUnexpected(new IllegalStateException("boom"), request);

        assertThat(response).isInstanceOf(ResponseEntity.class);
        ResponseEntity<?> entity = (ResponseEntity<?>) response;
        assertThat(entity.getStatusCode().value()).isEqualTo(302);
        assertThat(entity.getHeaders().getFirst(HttpHeaders.LOCATION))
                .isEqualTo("/#/login?from=portal&ssoError=21052");
    }

    @Test
    void samlBusinessErrorsPreserveSamlErrorCode() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/saml2/acs");
        request.setContextPath("/api");

        Object response = handler.handleBusiness(new BusinessException(21050, "bad config"), request);

        ResponseEntity<?> entity = (ResponseEntity<?>) response;
        assertThat(entity.getHeaders().getFirst(HttpHeaders.LOCATION))
                .isEqualTo("/#/login?from=portal&ssoError=21050");
    }

    @Test
    void nonSamlPathsStillReturnResult() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/iam/user/Get");
        request.setContextPath("/api");

        Object response = handler.handleUnexpected(new IllegalStateException("boom"), request);

        assertThat(response).isNotInstanceOf(ResponseEntity.class);
    }
}
