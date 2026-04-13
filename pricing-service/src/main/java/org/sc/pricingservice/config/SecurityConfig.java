package org.sc.pricingservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.sc.common.error.JsonAccessDeniedHandler;
import org.sc.common.error.JsonUnauthorizedAuthenticationEntryPoint;
import org.sc.pricingservice.security.PricingJwtAuthenticationConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JsonUnauthorizedAuthenticationEntryPoint unauthorizedEntryPoint;
    private final JsonAccessDeniedHandler accessDeniedHandler;
    private final ObjectMapper objectMapper;
    private final BearerTokenResolver bearerTokenResolver;

    /**
     * Docs / actuator — no JWT.
     */
    @Bean
    @Order(0)
    public SecurityFilterChain docsAndActuator(HttpSecurity http) throws Exception {
        http.securityMatcher(
                        "/actuator/**",
                        "/v3/api-docs/**",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/webjars/**")
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        return http.build();
    }

    /**
     * Public route quote — no resource-server JWT processing (stale Swagger “Authorize” tokens must not break it).
     * Rate limiting is applied by {@link PricingCalculateRateLimitWebConfig}.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain publicPricingCalculate(HttpSecurity http) throws Exception {
        http.securityMatcher(new OrRequestMatcher(
                        new AntPathRequestMatcher("/api/v1/pricing/calculate", HttpMethod.GET.name()),
                        new AntPathRequestMatcher("/api/v1/pricing/calculate/", HttpMethod.GET.name())))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        return http.build();
    }

    /**
     * Remaining pricing APIs — Spring Security OAuth2 resource server JWT (RFC 6750 Bearer resolution).
     */
    @Bean
    @Order(2)
    public SecurityFilterChain pricingApi(HttpSecurity http, JwtDecoder jwtDecoder) throws Exception {
        http.securityMatcher("/api/v1/pricing/**")
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .bearerTokenResolver(bearerTokenResolver)
                        .jwt(jwt -> jwt.decoder(jwtDecoder)
                                .jwtAuthenticationConverter(pricingJwtAuthenticationConverter()))
                        .authenticationEntryPoint(unauthorizedEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        return http.build();
    }

    private JwtAuthenticationConverter pricingJwtAuthenticationConverter() {
        return PricingJwtAuthenticationConverter.converter(objectMapper);
    }
}
