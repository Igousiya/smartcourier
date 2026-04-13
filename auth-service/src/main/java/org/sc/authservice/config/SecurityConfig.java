package org.sc.authservice.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import org.sc.authservice.security.JwtAuthenticationFilter;
import org.sc.common.error.JsonAccessDeniedHandler;
import org.sc.common.error.JsonUnauthorizedAuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

        private final JwtAuthenticationFilter jwtAuthFilter;
        private final JsonUnauthorizedAuthenticationEntryPoint unauthorizedEntryPoint;
        private final JsonAccessDeniedHandler accessDeniedHandler;

        private static final String CSP = "default-src 'self'; " +
                        "script-src 'self'; " +
                        "style-src 'self'; " +
                        "img-src 'self' data:; " +
                        "font-src 'self'; " +
                        "connect-src 'self'; " +
                        "frame-ancestors 'none'; " +
                        "form-action 'self'; " +
                        "base-uri 'self';";

        @Bean
        public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
                return http
                                .cors(Customizer.withDefaults())
                                .csrf(csrf -> csrf.disable())
                                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                                // Security response headers
                                .headers(headers -> headers
                                                .contentSecurityPolicy(csp -> csp.policyDirectives(CSP))
                                                .frameOptions(frame -> frame.deny())
                                                .contentTypeOptions(Customizer.withDefaults())
                                                .httpStrictTransportSecurity(hsts -> hsts
                                                                .includeSubDomains(true)
                                                                .maxAgeInSeconds(31_536_000))
                                                .referrerPolicy(ref -> ref
                                                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                                                .permissionsPolicy(perm -> perm
                                                                .policy("camera=(), microphone=(), geolocation=(), payment=()")))
                                // Public auth endpoints: no JWT. /users: ADMIN only (also @PreAuthorize on controller).
                                .authorizeHttpRequests(auth -> auth
                                                .requestMatchers(HttpMethod.POST, "/api/v1/auth/register",
                                                                "/api/v1/auth/login", "/api/v1/auth/refresh",
                                                                "/api/v1/auth/logout")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.GET, "/api/v1/auth/users")
                                                .hasRole("ADMIN") // JWT roles claim "ADMIN" → authority ROLE_ADMIN
                                                .requestMatchers(HttpMethod.GET, "/api/v1/auth/profile")
                                                .authenticated()
                                                .requestMatchers(HttpMethod.PUT, "/api/v1/auth/profile")
                                                .authenticated()
                                                .requestMatchers(HttpMethod.POST, "/api/v1/auth/change-password")
                                                .authenticated()
                                                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**",
                                                                "/swagger-ui.html", "/webjars/**")
                                                .permitAll()
                                                .requestMatchers("/", "/login", "/register",
                                                                "/index.html", "/login.html", "/register.html")
                                                .permitAll()
                                                .requestMatchers("/css/**", "/js/**", "/images/**", "/favicon.ico")
                                                .permitAll()
                                                .requestMatchers("/actuator/**").permitAll()
                                                .anyRequest().authenticated())
                                .exceptionHandling(ex -> ex
                                                .authenticationEntryPoint(unauthorizedEntryPoint)
                                                .accessDeniedHandler(accessDeniedHandler))
                                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                                .build();
        }

        @Bean
        public PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder();
        }
}
