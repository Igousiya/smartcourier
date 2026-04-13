package org.sc.common.api;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@AutoConfiguration
@EnableConfigurationProperties(ApiEnvelopeProperties.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(ResponseBodyAdvice.class)
public class ApiEnvelopeAutoConfiguration {

    @Bean
    public SuccessEnvelopeResponseBodyAdvice successEnvelopeResponseBodyAdvice(ApiEnvelopeProperties properties) {
        return new SuccessEnvelopeResponseBodyAdvice(properties);
    }
}
