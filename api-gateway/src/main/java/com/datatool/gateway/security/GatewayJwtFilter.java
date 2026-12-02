package com.datatool.gateway.security;

import com.datatool.shared.dto.ApiError;
import com.datatool.shared.security.JwtTokenProvider;
import com.datatool.shared.security.SecurityConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Instant;

/**
 * Cross-cutting Gateway filter that enforces JWT authentication on every
 * non-public route.
 *
 * <p>Flow:
 * <ol>
 *   <li>If the path is public -> forward immediately.</li>
 *   <li>Read the {@code Authorization: Bearer ...} header.</li>
 *   <li>Verify the token with the shared {@link JwtTokenProvider}.</li>
 *   <li>On success, add an informational {@code X-User-Name} header and forward.
 *       Downstream services STILL validate the token themselves - they must not
 *       trust this header for authorization.</li>
 *   <li>On failure, short-circuit with a JSON {@link ApiError} (HTTP 401).</li>
 * </ol>
 *
 * <p>Runs early (order -100) so it executes before route filters forward the
 * request to a backend.
 */
@Component
public class GatewayJwtFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(GatewayJwtFilter.class);
    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private final JwtTokenProvider tokenProvider;
    private final GatewaySecurityProperties properties;
    private final ObjectMapper objectMapper;

    public GatewayJwtFilter(JwtTokenProvider tokenProvider,
                            GatewaySecurityProperties properties,
                            ObjectMapper objectMapper) {
        this.tokenProvider = tokenProvider;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getPath().value();

        if (isPublic(path)) {
            return chain.filter(exchange);
        }

        String header = request.getHeaders().getFirst(SecurityConstants.AUTHORIZATION_HEADER);
        if (header == null || !header.startsWith(SecurityConstants.BEARER_PREFIX)) {
            return reject(exchange, "Missing or malformed Authorization header", HttpStatus.UNAUTHORIZED);
        }

        String token = header.substring(SecurityConstants.BEARER_PREFIX.length()).trim();
        if (!tokenProvider.isValid(token)) {
            return reject(exchange, "Invalid or expired token", HttpStatus.UNAUTHORIZED);
        }

        // Valid: forward, attaching the username as an informational header.
        try {
            Claims claims = tokenProvider.parse(token);
            String username = claims.getSubject();
            ServerHttpRequest mutated = request.mutate()
                    .header(SecurityConstants.X_USER_NAME, username == null ? "" : username)
                    .build();
            return chain.filter(exchange.mutate().request(mutated).build());
        } catch (Exception e) {
            log.warn("Token parsing failed after validation for {}: {}", path, e.getMessage());
            return reject(exchange, "Invalid token claims", HttpStatus.UNAUTHORIZED);
        }
    }

    private boolean isPublic(String path) {
        return properties.getPublicPaths().stream().anyMatch(p -> PATH_MATCHER.match(p, path));
    }

    private Mono<Void> reject(ServerWebExchange exchange, String message, HttpStatus status) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        ApiError body = new ApiError(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                exchange.getRequest().getPath().value());
        try {
            byte[] bytes = objectMapper.writeValueAsBytes(body);
            DataBuffer buffer = response.bufferFactory().wrap(bytes);
            return response.writeWith(Mono.just(buffer));
        } catch (Exception e) {
            log.error("Failed to serialize gateway error response", e);
            return Mono.error(e);
        }
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
