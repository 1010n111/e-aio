package com.eaio.iam.infrastructure.web;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.application.saml2.Saml2SsoService;

@RestController
@RequestMapping("/saml2")
@ConditionalOnProperty(name = "spring.datasource.url")
public class Saml2SsoController {

    private final Saml2SsoService saml2SsoService;
    private final String loginRedirect;

    public Saml2SsoController(Saml2SsoService saml2SsoService,
                              @Value("${eaio.iam.saml.login-redirect:/#/login}") String loginRedirect) {
        this.saml2SsoService = saml2SsoService;
        this.loginRedirect = loginRedirect;
    }

    @GetMapping("/metadata")
    public ResponseEntity<String> metadata() {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_XML)
                .body(saml2SsoService.metadata());
    }

    @GetMapping("/sso")
    public ResponseEntity<?> sso(@RequestParam(value = "configCode", required = false) String configCode,
                                 HttpServletRequest request) {
        try {
            Saml2SsoService.AuthnRedirect redirect = saml2SsoService.start(configCode, request);
            if (redirect.redirectBinding()) {
                String uri = redirect.uri() + "?SAMLRequest=" + encode(redirect.samlRequest())
                        + "&RelayState=" + encode(redirect.relayState());
                return ResponseEntity.status(302).header(HttpHeaders.LOCATION, uri).build();
            }
            String form = "<html><body onload='document.forms[0].submit()'>"
                    + "<form method='post' action='" + escapeHtml(redirect.uri()) + "'>"
                    + "<input type='hidden' name='SAMLRequest' value='" + escapeHtml(redirect.samlRequest()) + "'/>"
                    + "<input type='hidden' name='RelayState' value='" + escapeHtml(redirect.relayState()) + "'/>"
                    + "</form></body></html>";
            return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(form);
        } catch (Exception ex) {
            return redirectError(ex);
        }
    }

    @PostMapping("/acs")
    public ResponseEntity<Void> acs(@RequestParam(value = "SAMLResponse", required = false) String samlResponse,
                                    @RequestParam(value = "RelayState", required = false) String relayState) {
        try {
            String location = saml2SsoService.acs(samlResponse, relayState);
            return ResponseEntity.status(302).header(HttpHeaders.LOCATION, location).build();
        } catch (Exception ex) {
            return redirectError(ex);
        }
    }

    private ResponseEntity<Void> redirectError(Exception ex) {
        int code = ex instanceof BusinessException business ? business.getCode()
                : IamErrorCode.SSO_ASSERTION_INVALID.getCode();
        String separator = loginRedirect.contains("?") ? "&" : "?";
        return ResponseEntity.status(302)
                .header(HttpHeaders.LOCATION, loginRedirect + separator + "ssoError=" + code)
                .build();
    }

    private static String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
