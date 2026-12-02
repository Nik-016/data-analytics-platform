package com.datatool.shared.security;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Shared base for every servlet service's {@code SecurityConfig}.
 *
 * <p>Subclasses call {@link #applyCommon(HttpSecurity)} inside their
 * {@link SecurityFilterChain @Bean} method, then add their own
 * {@code authorizeHttpRequests(...)} rules. This keeps the boilerplate
 * (stateless sessions, JWT filter registration, JSON error handlers) in one
 * place while leaving each service in full control of which paths are public.
 *
 * <p>Not a {@code @Configuration} itself - it is abstract and only contributes
 * helpers to its concrete subclasses.
 */
public abstract class BaseSecurityConfig {

    protected final JwtAuthFilter jwtAuthFilter;
    protected final JsonAuthenticationEntryPoint authenticationEntryPoint;
    protected final JsonAccessDeniedHandler accessDeniedHandler;

    protected BaseSecurityConfig(JwtAuthFilter jwtAuthFilter,
                                 JsonAuthenticationEntryPoint authenticationEntryPoint,
                                 JsonAccessDeniedHandler accessDeniedHandler) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
    }

    /**
     * Applies the cross-service security defaults: CSRF off (stateless API),
     * no HTTP sessions, JSON 401/403 handlers, JWT filter before the standard
     * username/password filter.
     */
    protected void applyCommon(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
    }
}
