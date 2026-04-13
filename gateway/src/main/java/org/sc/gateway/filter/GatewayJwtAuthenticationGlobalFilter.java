package org.sc.gateway.filter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.micrometer.tracing.Tracer;
import org.sc.common.error.ApiErrorResponse;
import org.sc.common.error.ApiErrors;
import org.sc.common.security.AccessTokenParser;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.RouteToRequestUrlFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates JWT for every request (after a route is chosen) so auth does not depend on per-route
 * {@code GatewayFilterFactory} wiring. Forwards a normalized {@code Authorization: Bearer …} plus a raw
 * {@code X-Access-Token} duplicate so downstream services still see credentials if {@code Authorization} is stripped
 * by a proxy or load-balancer hop.
 */
@Component
public class GatewayJwtAuthenticationGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(GatewayJwtAuthenticationGlobalFilter.class);

    /** After {@link RouteToRequestUrlFilter}, before {@code ReactiveLoadBalancerClientFilter} (10150). */
    private static final int ORDER = RouteToRequestUrlFilter.ROUTE_TO_URL_FILTER_ORDER + 50;

    private static final Set<String> AUTH_PUBLIC_PATHS = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout");

    private final ObjectMapper objectMapper;
    private final ObjectProvider<Tracer> tracerProvider;

    @Value("${jwt.secret:404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970}")
    private String jwtSecret;

    public GatewayJwtAuthenticationGlobalFilter(ObjectMapper objectMapper, ObjectProvider<Tracer> tracerProvider) {
        this.objectMapper = objectMapper;
        this.tracerProvider = tracerProvider;
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = normalizePath(exchange.getRequest().getURI().getPath());
        String method = exchange.getRequest().getMethod().name();

        if (shouldSkipJwtCheck(method, path)) {
            return chain.filter(exchange);
        }

        String token = resolveAccessToken(exchange);
        if (!StringUtils.hasText(token)) {
            return unauthorised(exchange, ApiErrors.missingAuthentication(tracerProvider.getIfAvailable()));
        }

        final String finalToken = token.trim();
        try {
            SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(finalToken)
                    .getPayload();

            List<String> roles = extractRoleStrings(claims);
            ServerWebExchange mutated = exchange.mutate()
                    .request(r -> r.header(HttpHeaders.AUTHORIZATION, "Bearer " + finalToken)
                            .header("X-Access-Token", finalToken)
                            .header("X-User-Id", claims.getSubject() != null ? claims.getSubject() : "")
                            .header("X-User-Roles", String.join(",", roles)))
                    .build();
            return chain.filter(mutated);
        } catch (ExpiredJwtException e) {
            log.warn("Gateway JWT rejected (expired) path={}", path);
            return unauthorised(exchange, ApiErrors.expiredAccessToken(tracerProvider.getIfAvailable()));
        } catch (Exception e) {
            log.warn("Gateway JWT rejected path={} reason={}", path, e.getClass().getSimpleName());
            return unauthorised(exchange, ApiErrors.invalidAccessToken(tracerProvider.getIfAvailable()));
        }
    }

    private static String normalizePath(String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        if (path.length() > 1 && path.endsWith("/")) {
            return path.substring(0, path.length() - 1);
        }
        return path;
    }

    private static boolean shouldSkipJwtCheck(String method, String path) {
        if (method.equalsIgnoreCase("OPTIONS")) {
            return true;
        }
        if ("/favicon.ico".equals(path) || "/".equals(path)) {
            return true;
        }
        if (path.contains("/v3/api-docs") || path.contains("/swagger-ui") || path.startsWith("/webjars/")) {
            return true;
        }
        if (path.startsWith("/actuator")) {
            return true;
        }
        if (AUTH_PUBLIC_PATHS.contains(path)) {
            return true;
        }
        return method.equalsIgnoreCase("GET") && path.endsWith("/api/v1/pricing/calculate");
    }

    private static String resolveAccessToken(ServerWebExchange exchange) {
        List<String> headerNames = List.of(
                HttpHeaders.AUTHORIZATION,
                "X-Access-Token",
                "X-Authorization",
                "Authorisation",
                "access-token",
                "ACCESS_TOKEN");
        for (String name : headerNames) {
            List<String> values = exchange.getRequest().getHeaders().get(name);
            if (values != null) {
                for (String raw : values) {
                    String v = AccessTokenParser.parse(raw);
                    if (StringUtils.hasText(v)) {
                        return v;
                    }
                }
            }
        }
        var params = exchange.getRequest().getQueryParams();
        for (String key : List.of("access_token", "token")) {
            String v = AccessTokenParser.parse(params.getFirst(key));
            if (StringUtils.hasText(v)) {
                return v;
            }
        }
        var cookie = exchange.getRequest().getCookies().getFirst("access_token");
        if (cookie != null && StringUtils.hasText(cookie.getValue())) {
            String v = AccessTokenParser.parse(cookie.getValue());
            if (StringUtils.hasText(v)) {
                return v;
            }
        }
        return scanAllHeadersForJwt(exchange);
    }

    /** Last resort: some clients / proxies put the JWT on a non-standard header name. */
    private static String scanAllHeadersForJwt(ServerWebExchange exchange) {
        for (List<String> values : exchange.getRequest().getHeaders().values()) {
            if (values == null) {
                continue;
            }
            for (String raw : values) {
                String v = AccessTokenParser.parse(raw);
                if (StringUtils.hasText(v)) {
                    return v;
                }
            }
        }
        return null;
    }

    private List<String> extractRoleStrings(Claims claims) {
        Object raw = claims.get("roles");
        if (raw == null) {
            raw = claims.get("authorities");
        }
        if (raw == null) {
            return List.of();
        }
        if (raw instanceof String s) {
            String t = s.trim();
            if (t.isEmpty()) {
                return List.of();
            }
            if (t.startsWith("[")) {
                try {
                    return objectMapper.readValue(t, new TypeReference<List<String>>() {});
                } catch (JsonProcessingException e) {
                    return List.of();
                }
            }
            return java.util.Arrays.stream(t.split(","))
                    .map(String::trim)
                    .filter(x -> !x.isEmpty())
                    .collect(Collectors.toList());
        }
        if (raw instanceof Collection<?> coll) {
            return coll.stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .map(String::trim)
                    .filter(x -> !x.isEmpty())
                    .collect(Collectors.toList());
        }
        String one = raw.toString().trim();
        return one.isEmpty() ? List.of() : List.of(one);
    }

    private Mono<Void> unauthorised(ServerWebExchange exchange, ApiErrorResponse body) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(body);
        } catch (JsonProcessingException e) {
            bytes = "{\"status\":401,\"code\":\"UNAUTHORIZED\",\"message\":\"Unauthorized\"}".getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }
}
