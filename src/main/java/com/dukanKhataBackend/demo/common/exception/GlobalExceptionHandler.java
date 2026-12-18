package com.dukanKhataBackend.demo.common.exception;

import com.dukanKhataBackend.demo.common.response.ApiResponse;

import jakarta.validation.ConstraintViolationException;

import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.http.converter.HttpMessageNotReadableException;

import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;

import org.springframework.web.HttpRequestMethodNotSupportedException;

import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {


    // ==================================================
    // DUPLICATE RESOURCE
    // ==================================================

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicate(
            DuplicateResourceException exception
    ) {

        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ApiResponse.failure(
                        exception.getMessage()
                ));
    }


    // ==================================================
    // RECIPE VERSION CONFLICT
    // ==================================================

    @ExceptionHandler(RecipeConflictException.class)
    public ResponseEntity<ApiResponse<Void>> handleRecipeConflict(
            RecipeConflictException exception
    ) {

        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ApiResponse.failure(
                        exception.getMessage()
                ));
    }


    // ==================================================
    // BUSINESS VALIDATION
    // ==================================================

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(
            BusinessException exception
    ) {

        return ResponseEntity
                .badRequest()
                .body(ApiResponse.failure(
                        exception.getMessage()
                ));
    }


    // ==================================================
    // RESOURCE NOT FOUND
    // ==================================================

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleResourceNotFound(
            ResourceNotFoundException exception
    ) {

        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.failure(
                        exception.getMessage()
                ));
    }


    // ==================================================
    // REQUEST DTO VALIDATION
    // ==================================================

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handleValidation(
            MethodArgumentNotValidException exception
    ) {

        Map<String, String> errors = new LinkedHashMap<>();


        // Field-level validation errors

        exception.getBindingResult()
                .getFieldErrors()
                .forEach(error -> {

                    String message =
                            error.getDefaultMessage() != null
                                    ? error.getDefaultMessage()
                                    : "Invalid value";

                    errors.merge(
                            error.getField(),
                            message,
                            (first, second) ->
                                    first + "; " + second
                    );
                });


        // Object-level validation errors

        exception.getBindingResult()
                .getGlobalErrors()
                .forEach(error -> {

                    String message =
                            error.getDefaultMessage() != null
                                    ? error.getDefaultMessage()
                                    : "Invalid configuration";

                    errors.merge(
                            error.getObjectName(),
                            message,
                            (first, second) ->
                                    first + "; " + second
                    );
                });


        ApiResponse<Map<String, String>> response =
                new ApiResponse<>(
                        false,
                        "Validation failed",
                        errors
                );


        return ResponseEntity
                .badRequest()
                .body(response);
    }


    // ==================================================
    // CONSTRAINT VALIDATION
    // ==================================================

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handleConstraintViolation(
            ConstraintViolationException exception
    ) {

        Map<String, String> errors = new LinkedHashMap<>();

        exception.getConstraintViolations()
                .forEach(violation -> {

                    errors.merge(
                            violation.getPropertyPath().toString(),
                            violation.getMessage(),
                            (first, second) ->
                                    first + "; " + second
                    );
                });


        return ResponseEntity
                .badRequest()
                .body(new ApiResponse<>(
                        false,
                        "Validation failed",
                        errors
                ));
    }


    // ==================================================
    // CONTROLLER METHOD VALIDATION
    // ==================================================

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodValidation(
            HandlerMethodValidationException exception
    ) {

        if (exception.isForReturnValue()) {

            log.error(
                    "Controller return value validation failed",
                    exception
            );

            return ResponseEntity
                    .status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.failure(
                            "An unexpected server error occurred"
                    ));
        }


        return ResponseEntity
                .badRequest()
                .body(ApiResponse.failure(
                        "Invalid request parameters"
                ));
    }


    // ==================================================
    // INVALID JSON REQUEST
    // ==================================================

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidJson(
            HttpMessageNotReadableException exception
    ) {

        return ResponseEntity
                .badRequest()
                .body(ApiResponse.failure(
                        "Invalid JSON request or unsupported field value"
                ));
    }


    // ==================================================
    // INVALID PATH OR QUERY PARAMETER
    // ==================================================

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(
            MethodArgumentTypeMismatchException exception
    ) {

        String message =
                "Invalid value for parameter: "
                        + exception.getName();


        return ResponseEntity
                .badRequest()
                .body(ApiResponse.failure(message));
    }


    // ==================================================
    // DATABASE CONSTRAINT VIOLATION
    // ==================================================

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDatabaseError(
            DataIntegrityViolationException exception
    ) {

        String constraintName =
                extractConstraintName(exception);


        String message = switch (constraintName) {

            case "uk_users_email" ->
                    "Email address already exists";

            case "uk_products_business_name" ->
                    "Product name already exists in this business";

            case "uk_ingredients_business_name" ->
                    "Ingredient name already exists in this business";

            case "uk_packages_ingredient_name" ->
                    "Package name already exists for this ingredient";

            case "uk_recipes_active_product" ->
                    "Product already has an active recipe";

            default ->
                    "The operation conflicts with existing data";
        };


        if (constraintName.isEmpty()) {

            log.error(
                    "Unidentified database integrity violation",
                    exception
            );

        } else {

            log.warn(
                    "Database constraint violation: {}",
                    constraintName
            );
        }


        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ApiResponse.failure(message));
    }


    // ==================================================
    // DATABASE LOCK FAILURE
    // ==================================================

    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<ApiResponse<Void>> handleLockFailure(
            PessimisticLockingFailureException exception
    ) {

        log.warn(
                "Database locking operation failed",
                exception
        );


        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ApiResponse.failure(
                        "Another operation is in progress. "
                                + "Refresh the data and try again."
                ));
    }


    // ==================================================
    // AUTHENTICATION SERVICE FAILURE
    // ==================================================

    @ExceptionHandler(AuthenticationServiceException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthenticationServiceError(
            AuthenticationServiceException exception
    ) {

        log.error(
                "Authentication service failure",
                exception
        );


        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.failure(
                        "Authentication service is temporarily unavailable"
                ));
    }


    // ==================================================
    // AUTHENTICATION FAILURE
    // ==================================================

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthenticationException(
            AuthenticationException exception
    ) {

        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.failure(
                        "Authentication failed"
                ));
    }


    // ==================================================
    // UNSUPPORTED HTTP METHOD
    // ==================================================

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException exception
    ) {

        return ResponseEntity
                .status(HttpStatus.METHOD_NOT_ALLOWED)
                .headers(exception.getHeaders())
                .body(ApiResponse.failure(
                        "HTTP method is not supported"
                ));
    }


    // ==================================================
    // EXTRACT DATABASE CONSTRAINT NAME
    // ==================================================

    private String extractConstraintName(
            Throwable exception
    ) {

        Throwable cause = exception;


        while (cause != null) {

            if (cause instanceof
                    org.hibernate.exception.ConstraintViolationException
                            constraintException) {

                String name =
                        constraintException.getConstraintName();

                return name != null ? name : "";
            }

            cause = cause.getCause();
        }


        return "";
    }
}