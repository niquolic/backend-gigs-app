package com.example.backendgigsapp.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Expected error. Clients rely on the code, which is stable, to show their own translated message. */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
}
