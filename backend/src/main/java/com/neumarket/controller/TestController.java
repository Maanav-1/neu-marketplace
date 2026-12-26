package com.neumarket.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/test")
public class TestController {

  /**
   * Answers without using the database, so an external keep-alive service can call it often
   * GET /api/test/public
   */
  @GetMapping("/public")
  public ResponseEntity<Map<String, String>> publicEndpoint() {
    return ResponseEntity.ok(Map.of(
        "message", "This is a public endpoint - no authentication required",
        "status", "success"
    ));
  }
}
