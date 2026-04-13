package org.sc.common.it;

import org.sc.common.api.ApiEnvelopeAutoConfiguration;
import org.sc.common.error.ErrorHandlingAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Minimal Boot app for MVC tests: scans only this package so production {@code org.sc.common.*} beans are not picked up accidentally.
 */
@SpringBootApplication(
        scanBasePackageClasses = CommonErrorsWebTestApplication.class,
        exclude = {ErrorHandlingAutoConfiguration.class, ApiEnvelopeAutoConfiguration.class})
public class CommonErrorsWebTestApplication {}
