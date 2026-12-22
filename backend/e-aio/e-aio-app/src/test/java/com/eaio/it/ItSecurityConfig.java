package com.eaio.it;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.context.TenantContextHolder;

@Configuration
@Profile("it")
@ConditionalOnWebApplication
public class ItSecurityConfig {

    private static final AtomicReference<List<String>> LIMITED_AUTHORITIES = new AtomicReference<>();

    public static void setLimitedAuthorities(List<String> codes) {
        LIMITED_AUTHORITIES.set(codes);
    }

    private static final List<String> EXTRA_PERMISSIONS = List.of(
            "platform:alert:ack", "platform:alert:list", "platform:alert:resolve",
            "platform:alertRule:add", "platform:alertRule:del", "platform:alertRule:list", "platform:alertRule:up",
            "platform:dict:add", "platform:dict:del", "platform:dict:get", "platform:dict:list",
            "platform:dict:refresh", "platform:dict:up",
            "platform:eventDelivery:list", "platform:eventDelivery:replay",
            "platform:excelTask:cancel", "platform:excelTask:download", "platform:excelTask:export",
            "platform:excelTask:get", "platform:excelTask:import", "platform:excelTask:list",
            "platform:file:bind", "platform:file:del", "platform:file:download", "platform:file:get",
            "platform:file:list", "platform:file:upload",
            "platform:job:add", "platform:job:del", "platform:job:get", "platform:job:list",
            "platform:job:run", "platform:job:up",
            "platform:monitor:metrics",
            "platform:notice:add", "platform:notice:del", "platform:notice:get", "platform:notice:list",
            "platform:notice:publish", "platform:notice:up",
            "platform:notifyTemplate:del", "platform:notifyTemplate:get", "platform:notifyTemplate:list",
            "platform:notifyTemplate:save",
            "platform:param:add", "platform:param:del", "platform:param:get", "platform:param:list",
            "platform:param:refresh", "platform:param:up");

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    SecurityFilterChain itSecurityFilterChain(HttpSecurity http, JdbcTemplate jdbc) throws Exception {
        AtomicReference<List<GrantedAuthority>> authorities = new AtomicReference<>();
        AtomicLong subjectId = new AtomicLong();
        OncePerRequestFilter authentication = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                    FilterChain filterChain) throws ServletException, IOException {
                List<GrantedAuthority> granted = authorities.get();
                if (granted == null) {
                    List<String> codes = new ArrayList<>(jdbc.queryForList(
                            "SELECT code FROM eaio_iam.permission WHERE deleted = false", String.class));
                    for (String code : EXTRA_PERMISSIONS) {
                        if (!codes.contains(code)) {
                            codes.add(code);
                        }
                    }
                    granted = codes.stream().map(SimpleGrantedAuthority::new)
                            .map(GrantedAuthority.class::cast).toList();
                    authorities.set(granted);
                }
                List<String> limited = LIMITED_AUTHORITIES.get();
                List<GrantedAuthority> effective = limited == null ? granted
                        : limited.stream().map(SimpleGrantedAuthority::new)
                        .map(GrantedAuthority.class::cast).toList();
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(resolveSubjectId(jdbc, subjectId), null, effective));
                TenantContextHolder.set(new TenantContext(resolveSubjectId(jdbc, subjectId), "admin", 1L, "/", true,
                        "it-session", 0));
                try {
                    filterChain.doFilter(request, response);
                } finally {
                    TenantContextHolder.clear();
                }
            }
        };
        http.securityMatcher("/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(authentication, UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }

    private static long resolveSubjectId(JdbcTemplate jdbc, AtomicLong subjectId) {
        long current = subjectId.get();
        if (current > 0) {
            return current;
        }
        List<Long> ids = jdbc.queryForList(
                "SELECT id FROM eaio_iam.sys_user WHERE super_admin = true AND deleted = false ORDER BY id LIMIT 1",
                Long.class);
        long resolved = ids.isEmpty() ? 1L : ids.get(0);
        subjectId.compareAndSet(0L, resolved);
        return resolved;
    }
}
