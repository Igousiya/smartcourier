package org.sc.authservice.exception;

import org.sc.common.error.ServiceException;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Authentication and registration failures; uses the shared {@link ServiceException} contract.
 */
public class AuthException extends ServiceException {

    public AuthException(String message, HttpStatus status, String code) {
        super(message, status, code);
    }

    public AuthException(String message, HttpStatus status, String code, List<String> details) {
        super(message, status, code, details);
    }
}
