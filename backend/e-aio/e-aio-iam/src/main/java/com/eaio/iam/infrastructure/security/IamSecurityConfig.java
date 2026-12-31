package com.eaio.iam.infrastructure.security;

import com.eaio.common.api.BusinessErrorCode;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.ProtocolEndpointPaths;
import com.eaio.common.api.Result;
import com.eaio.common.json.JsonUtils;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

@Configuration
@EnableMethodSecurity
public class IamSecurityConfig {

    private static final String[] PUBLIC_PATHS = Stream.concat(
            Stream.of("/iam/auth/Login", "/iam/auth/Refresh", "/iam/auth/Captcha",
                    "/iam/auth/MfaVerify", "/iam/auth/SsoProviders", "/iam/auth/SsoExchange",
                    "/oauth2/token", "/oauth2/jwks", "/oauth2/introspect", "/oauth2/revoke",
                    "/.well-known/**", "/actuator/health", "/actuator/info", "/error"),
            ProtocolEndpointPaths.SAML2.stream()).toArray(String[]::new);

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @ConditionalOnProperty(name = "spring.datasource.url")
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    @ConditionalOnWebApplication
    public SecurityFilterChain iamSecurityFilterChain(HttpSecurity http,
                                                      ObjectProvider<JwtAuthenticationFilter> jwtFilter) throws Exception {
        JwtAuthenticationFilter filter = jwtFilter.getIfAvailable();
        if (filter != null) {
            http.addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class);
        }
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, e) -> writeError(res, ErrorCode.UNAUTHORIZED))
                        .accessDeniedHandler((req, res, e) -> writeError(res, ErrorCode.FORBIDDEN)));
        return http.build();
    }

    private static void writeError(HttpServletResponse response, BusinessErrorCode errorCode) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        Result<Void> body = Result.fail(errorCode.getCode(), errorCode.getMessage());
        body.setTraceId(MDC.get("traceId"));
        response.getOutputStream().write(JsonUtils.toJson(body).getBytes(StandardCharsets.UTF_8));
    }
}
