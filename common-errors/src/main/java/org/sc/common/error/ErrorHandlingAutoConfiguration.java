package org.sc.common.error;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.tracing.Tracer;
import org.sc.common.logging.CorrelationIdFilter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

@AutoConfiguration
@EnableConfigurationProperties(ErrorHandlingProperties.class)
@Import({ GlobalExceptionHandler.class, CorrelationIdFilter.class,
        ErrorHandlingAutoConfiguration.ServletSecuritySupport.class })
public class ErrorHandlingAutoConfiguration {

    @Configuration
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(AuthenticationEntryPoint.class)
    static class ServletSecuritySupport {

        @Bean
        public JsonUnauthorizedAuthenticationEntryPoint jsonUnauthorizedAuthenticationEntryPoint(
                ObjectMapper objectMapper,
                ObjectProvider<Tracer> tracerProvider) {
            return new JsonUnauthorizedAuthenticationEntryPoint(objectMapper, tracerProvider);
        }

        @Bean
        @ConditionalOnClass(AccessDeniedHandler.class)
        public JsonAccessDeniedHandler jsonAccessDeniedHandler(
                ObjectMapper objectMapper,
                ObjectProvider<Tracer> tracerProvider) {
            return new JsonAccessDeniedHandler(objectMapper, tracerProvider);
        }
    }
}
