package com.eaio.common.api;

import java.util.Set;

public final class ProtocolEndpointPaths {

    public static final Set<String> SAML2 = Set.of(
            "/saml2/metadata", "/saml2/sso", "/saml2/acs", "/saml2/slo");

    private ProtocolEndpointPaths() {
    }

    public static boolean isSaml2Path(String path) {
        return SAML2.contains(path);
    }

    public static String withinContext(String uri, String contextPath) {
        if (uri == null) {
            return "";
        }
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }
}
