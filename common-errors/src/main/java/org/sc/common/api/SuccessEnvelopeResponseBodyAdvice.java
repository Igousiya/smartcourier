package org.sc.common.api;

import org.sc.common.error.ApiErrorResponse;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.AbstractJackson2HttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Wraps successful controller return values as {@link ApiSuccessResponse} when enabled.
 * Skips errors, actuator, OpenAPI, raw strings/bytes, and {@link Resource} bodies.
 */
@RestControllerAdvice
public class SuccessEnvelopeResponseBodyAdvice implements ResponseBodyAdvice<Object> {

    private final ApiEnvelopeProperties properties;

    public SuccessEnvelopeResponseBodyAdvice(ApiEnvelopeProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean supports(
            @NonNull MethodParameter returnType,
            @NonNull Class<? extends HttpMessageConverter<?>> converterType) {
        if (!properties.isEnabled()) {
            return false;
        }
        if (!AbstractJackson2HttpMessageConverter.class.isAssignableFrom(converterType)) {
            return false;
        }
        Class<?> bodyType = resolveBodyClass(returnType);
        if (bodyType == void.class || bodyType == Void.class) {
            return false;
        }
        if (Resource.class.isAssignableFrom(bodyType) || bodyType == byte[].class || bodyType == String.class) {
            return false;
        }
        if (ApiErrorResponse.class.isAssignableFrom(bodyType) || ApiSuccessResponse.class.isAssignableFrom(bodyType)) {
            return false;
        }
        return true;
    }

    @Override
    public Object beforeBodyWrite(
            @Nullable Object body,
            @NonNull MethodParameter returnType,
            @NonNull MediaType selectedContentType,
            @NonNull Class<? extends HttpMessageConverter<?>> selectedConverterType,
            @NonNull ServerHttpRequest request,
            @NonNull ServerHttpResponse response) {
        if (body == null) {
            return null;
        }
        if (body instanceof ApiErrorResponse || body instanceof ApiSuccessResponse<?> || body instanceof Resource) {
            return body;
        }
        String path = request.getURI().getPath();
        if (path != null && shouldNotWrapPath(path)) {
            return body;
        }
        int status = resolveHttpStatus(response);
        HttpStatus hs = HttpStatus.resolve(status);
        String defaultReason = hs != null ? hs.getReasonPhrase() : "Success";
        String code = hs != null ? hs.name() : "HTTP_" + status;
        String message = defaultReason;

        java.lang.reflect.Method method = returnType.getMethod();
        ApiSuccessMetadata meta =
                method != null ? AnnotationUtils.findAnnotation(method, ApiSuccessMetadata.class) : null;
        if (meta != null) {
            code = meta.code();
            if (properties.isIncludeMessage()) {
                message = meta.message().isBlank() ? defaultReason : meta.message();
            } else {
                message = null;
            }
        } else if (!properties.isIncludeMessage()) {
            message = null;
        }
        return ApiSuccessResponse.of(status, code, message, body);
    }

    private static int resolveHttpStatus(ServerHttpResponse response) {
        if (response instanceof ServletServerHttpResponse s) {
            int sc = s.getServletResponse().getStatus();
            if (sc > 0) {
                return sc;
            }
        }
        return HttpStatus.OK.value();
    }

    private static boolean shouldNotWrapPath(String path) {
        return path.startsWith("/actuator")
                || path.contains("/v3/api-docs")
                || path.contains("/swagger-ui")
                || path.startsWith("/webjars/");
    }

    private static Class<?> resolveBodyClass(MethodParameter returnType) {
        if (org.springframework.http.ResponseEntity.class.isAssignableFrom(returnType.getParameterType())) {
            return org.springframework.core.ResolvableType.forMethodParameter(returnType)
                    .getGeneric(0)
                    .resolve(Object.class);
        }
        return returnType.getParameterType();
    }
}
