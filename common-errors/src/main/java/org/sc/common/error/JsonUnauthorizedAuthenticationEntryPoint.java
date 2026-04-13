package org.sc.common.error;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Returns the same JSON shape as {@link GlobalExceptionHandler} for unauthenticated requests.
 */
@RequiredArgsConstructor
public class JsonUnauthorizedAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;
    private final ObjectProvider<Tracer> tracerProvider;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        Tracer tracer = tracerProvider.getIfAvailable();
        ApiErrorResponse body =
                (authException instanceof InsufficientAuthenticationException
                        || authException instanceof AuthenticationCredentialsNotFoundException)
                        ? ApiErrors.missingAuthentication(tracer)
                        : ApiErrors.authenticationRequired(tracer);
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
