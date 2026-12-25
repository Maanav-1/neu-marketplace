package com.neumarket.exception;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.http.HttpStatusCode;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * The JSON body of every error the API returns.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErrorResponse {

  private int status;
  private String message;
  private LocalDateTime timestamp;
  private Map<String, String> errors; // Messages per field, only for validation failures

  public static ErrorResponse of(HttpStatusCode status, String message) {
    return ErrorResponse.builder()
        .status(status.value())
        .message(message)
        .timestamp(LocalDateTime.now())
        .build();
  }
}
