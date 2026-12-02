package com.datatool.shared.security;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Servlet filter that extracts the Bearer token from the {@code Authorization}
 * header, verifies it with {@link JwtTokenProvider}, and stores the resulting
 * {@link Authentication} in the {@link SecurityContextHolder}.
 *
 * <p>Used by every servlet-based service (auth, data, analytics, knime, powerbi,
 * tableau, ace). The Gateway is reactive and therefore has its own filter - it
 * still reuses {@link JwtTokenProvider#parse} for the verification logic.
 *
 * <p>If the header is missing or the token is invalid we simply do NOT populate
 * the security context. Spring Security then denies the request through the
 * configured {@code AuthenticationEntryPoint}, which returns a clean 401 JSON
 * body. We never leak WHY a token failed back to the client.
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);
    private static final String BEARER = "Bearer ";

    private final JwtTokenProvider tokenProvider;

    public JwtAuthFilter(JwtTokenProvider tokenProvider) {
        this.tokenProvider = tokenProvider;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER)) {
            String token = header.substring(BEARER.length()).trim();
            try {
                Authentication auth = tokenProvider.authenticate(token);
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (JwtException | IllegalArgumentException e) {
                log.debug("JWT rejected for {}: {}", request.getRequestURI(), e.getMessage());
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
