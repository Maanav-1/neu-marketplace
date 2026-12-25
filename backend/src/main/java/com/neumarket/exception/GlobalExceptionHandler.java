package com.neumarket.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns every exception into an {@link ErrorResponse}. The parent class already knows the right
 * status for Spring MVC's own exceptions (404 unknown path, 405 wrong method, 400 missing
 * parameter and so on); this class gives them our JSON shape and adds the application's exceptions.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  // ==================== APPLICATION EXCEPTIONS ====================

  @ExceptionHandler(ResourceNotFoundException.class)
  public ResponseEntity<Object> handleResourceNotFound(ResourceNotFoundException ex) {
    return clientError(HttpStatus.NOT_FOUND, ex.getMessage());
  }

  @ExceptionHandler(BadRequestException.class)
  public ResponseEntity<Object> handleBadRequest(BadRequestException ex) {
    return clientError(HttpStatus.BAD_REQUEST, ex.getMessage());
  }

  @ExceptionHandler(UnauthorizedException.class)
  public ResponseEntity<Object> handleUnauthorized(UnauthorizedException ex) {
    return clientError(HttpStatus.UNAUTHORIZED, ex.getMessage());
  }

  @ExceptionHandler(ForbiddenException.class)
  public ResponseEntity<Object> handleForbidden(ForbiddenException ex) {
    return clientError(HttpStatus.FORBIDDEN, ex.getMessage());
  }

  // Thrown by @PreAuthorize when a logged-in user lacks the required role
  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex) {
    return clientError(HttpStatus.FORBIDDEN, "You do not have permission to do this");
  }

  @ExceptionHandler(TooManyRequestsException.class)
  public ResponseEntity<Object> handleTooManyRequests(TooManyRequestsException ex) {
    log.debug("Rate limit reached, retry after {}s", ex.getRetryAfterSeconds());
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
        .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
        .body(ErrorResponse.of(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage()));
  }

  @ExceptionHandler(MultipartException.class)
  public ResponseEntity<Object> handleMultipart(MultipartException ex) {
    return clientError(HttpStatus.BAD_REQUEST, "Could not read the uploaded files");
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Object> handleUnexpected(Exception ex) {
    log.error("Unexpected error: ", ex);
    return respond(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
  }

  // ==================== SPRING MVC EXCEPTIONS ====================

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {

    Map<String, String> errors = new HashMap<>();
    ex.getBindingResult().getAllErrors().forEach(error -> {
      String name = error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName();
      errors.put(name, error.getDefaultMessage());
    });
    return validationError(errors);
  }

  // Raised for constraints placed directly on @RequestParam arguments
  @Override
  protected ResponseEntity<Object> handleHandlerMethodValidationException(
      HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {

    Map<String, String> errors = new HashMap<>();
    ex.getParameterValidationResults().forEach(result ->
        errors.put(result.getMethodParameter().getParameterName(),
            result.getResolvableErrors().get(0).getDefaultMessage()));
    return validationError(errors);
  }

  @Override
  protected ResponseEntity<Object> handleNoResourceFoundException(
      NoResourceFoundException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    return clientError(status, "There is nothing at this address");
  }

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    return clientError(status, "The request body is malformed or contains an invalid value");
  }

  @Override
  protected ResponseEntity<Object> handleTypeMismatch(
      TypeMismatchException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    String name = ex instanceof MethodArgumentTypeMismatchException mismatch ? mismatch.getName() : ex.getPropertyName();
    return clientError(status, "Invalid value for '" + name + "'");
  }

  @Override
  protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
      MaxUploadSizeExceededException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    return clientError(status, "The upload is too large. Each photo can be at most 5MB.");
  }

  /** Every other Spring MVC exception ends up here with its status already decided. */
  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {

    if (status.is5xxServerError()) {
      return handleUnexpected(ex);
    }
    String message = ex instanceof org.springframework.web.ErrorResponse error && error.getBody().getDetail() != null
        ? error.getBody().getDetail()
        : "The request could not be processed";
    log.debug("Request rejected with {}: {}", status.value(), message);
    return ResponseEntity.status(status).headers(headers).body(ErrorResponse.of(status, message));
  }

  // ==================== HELPERS ====================

  private ResponseEntity<Object> validationError(Map<String, String> errors) {
    log.debug("Validation failed: {}", errors);
    ErrorResponse body = ErrorResponse.of(HttpStatus.BAD_REQUEST, "Validation failed");
    body.setErrors(errors);
    return ResponseEntity.badRequest().body(body);
  }

  /** The caller's mistake rather than ours, so it is not logged as an error. */
  private ResponseEntity<Object> clientError(HttpStatusCode status, String message) {
    log.debug("Request rejected with {}: {}", status.value(), message);
    return respond(status, message);
  }

  private ResponseEntity<Object> respond(HttpStatusCode status, String message) {
    return ResponseEntity.status(status).body(ErrorResponse.of(status, message));
  }
}
