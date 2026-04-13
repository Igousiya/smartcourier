package org.sc.orderservice.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import io.micrometer.tracing.Tracer;
import lombok.extern.slf4j.Slf4j;
import org.sc.common.error.ApiErrors;
import org.sc.common.security.AccessTokenParser;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final ObjectMapper objectMapper;
    private final ObjectProvider<Tracer> tracerProvider;

    @Value("${jwt.secret}")
    private String secretKey;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        if (request.getMethod().equalsIgnoreCase("OPTIONS")) {
            filterChain.doFilter(request, response);
            return;
        }

        // OpenAPI/Swagger (and actuator) must stay reachable even when Swagger UI forwards a stale/invalid Bearer token.
        String uri = request.getRequestURI();
        if (uri.contains("/v3/api-docs") || uri.contains("/swagger-ui") || uri.startsWith("/webjars/")
                || uri.startsWith("/actuator")) {
            filterChain.doFilter(request, response);
            return;
        }

        final String jwt = AccessTokenParser.parse(request.getHeader("Authorization"));
        if (jwt == null) {
            filterChain.doFilter(request, response);
            return;
        }
        try {
            SecretKey key = Keys.hmacShaKeyFor(secretKey.getBytes(StandardCharsets.UTF_8));
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(jwt)
                    .getPayload();

            String subject = claims.getSubject();
            Object rolesClaim = claims.get("roles");
            List<String> roles = null;
            if (rolesClaim instanceof List) {
                roles = (List<String>) rolesClaim;
            } else if (rolesClaim instanceof java.util.Collection) {
                roles = ((java.util.Collection<?>) rolesClaim).stream().map(Object::toString)
                        .collect(Collectors.toList());
            }

            if (subject != null) {
                List<SimpleGrantedAuthority> authorities = (roles != null ? roles : List.<String>of())
                        .stream()
                        .map(SimpleGrantedAuthority::new)
                        .collect(Collectors.toList());
                UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                        subject,
                        null,
                        authorities);
                authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authToken);
            }
        } catch (Exception e) {
            log.warn("JWT validation failed for request [{} {}]: {}", request.getMethod(), request.getRequestURI(),
                    e.getMessage());
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json;charset=UTF-8");
            objectMapper.writeValue(
                    response.getOutputStream(),
                    ApiErrors.invalidAccessToken(tracerProvider.getIfAvailable()));
            return;
        }

        filterChain.doFilter(request, response);
    }
}
