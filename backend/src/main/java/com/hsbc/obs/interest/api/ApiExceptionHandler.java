package com.hsbc.obs.interest.api;

import com.hsbc.obs.interest.domain.tier.SchemeValidationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.NoSuchElementException;

/** Maps controlled domain failures to problem+json with stable codes. */
@RestControllerAdvice
public class ApiExceptionHandler {

    public record Problem(int status, String code, String title, String detail, String accountId) {
    }

    @ExceptionHandler(SchemeValidationException.class)
    public ResponseEntity<Problem> controlled(SchemeValidationException exception) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(new Problem(422, exception.code(), "Controlled pricing failure",
                        exception.getMessage(), null));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Problem> notFound(NoSuchElementException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new Problem(404, "NOT_FOUND", "Resource not found",
                        exception.getMessage(), null));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Problem> invalid(IllegalArgumentException exception) {
        return ResponseEntity.badRequest()
                .body(new Problem(400, "VALIDATION_ERROR", "Invalid request",
                        exception.getMessage(), null));
    }
}
