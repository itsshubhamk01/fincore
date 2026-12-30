package com.portfolio.fincore.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
class ApiErrorHandler {
    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiError> applicationError(ApiException error, HttpServletRequest request) {
        return ResponseEntity.status(error.status()).body(ApiError.from(request, error.code(), error.getMessage()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
        org.springframework.web.bind.ServletRequestBindingException.class,
        org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> invalidInput(HttpServletRequest request) {
        return ResponseEntity.badRequest().body(ApiError.from(request, "INVALID_INPUT", "Check the request fields."));
    }

    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    ResponseEntity<ApiError> storageUnavailable(HttpServletRequest request) {
        return ResponseEntity.internalServerError()
            .body(ApiError.from(request, "STORAGE_ERROR", "FinCore could not save or read this request."));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiError> notFound(HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(ApiError.from(request, "NOT_FOUND", "The requested resource was not found."));
    }
}
