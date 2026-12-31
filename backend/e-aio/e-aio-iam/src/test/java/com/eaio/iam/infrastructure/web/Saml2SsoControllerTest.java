package com.eaio.iam.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.application.saml2.Saml2SsoService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

class Saml2SsoControllerTest {

    @Test
    void postBindingEscapesHtmlAttributes() {
        Saml2SsoService service = mock(Saml2SsoService.class);
        when(service.start(any(), any())).thenReturn(new Saml2SsoService.AuthnRedirect(
                "https://idp.example.test/sso?a=1&b=2'", "<script>&\"", "\"'", false));
        Saml2SsoController controller = new Saml2SsoController(service, "/#/login");

        ResponseEntity<?> response = controller.sso("corp", new MockHttpServletRequest());

        assertThat(response.getBody().toString())
                .contains("action='https://idp.example.test/sso?a=1&amp;b=2&#39;'")
                .contains("value='&lt;script&gt;&amp;&quot;'")
                .contains("value='&quot;&#39;'")
                .doesNotContain("<script>");
    }

    @Test
    void errorRedirectKeepsExistingQueryAndUsesBusinessCode() {
        Saml2SsoService service = mock(Saml2SsoService.class);
        when(service.start(any(), any()))
                .thenThrow(new BusinessException(21050, "invalid config"));
        Saml2SsoController controller = new Saml2SsoController(service, "/#/login?from=portal");

        ResponseEntity<?> response = controller.sso("corp", new MockHttpServletRequest());

        assertThat(response.getStatusCode().value()).isEqualTo(302);
        assertThat(response.getHeaders().getFirst(HttpHeaders.LOCATION))
                .isEqualTo("/#/login?from=portal&ssoError=21050");
    }
}
