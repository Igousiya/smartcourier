package org.sc.common.error;

import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Domain or application-layer exception with an HTTP status and stable machine-readable code.
 */
@Getter
public class ServiceException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<String> details;

    public ServiceException(String message, HttpStatus status, String code) {
        this(message, status, code, List.of());
    }

    public ServiceException(String message, HttpStatus status, String code, List<String> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = List.copyOf(details);
    }

    public ServiceException(String message, HttpStatus status, String code, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.code = code;
        this.details = List.of();
    }
}
