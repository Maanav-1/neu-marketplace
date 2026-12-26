package com.neumarket.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.nio.charset.StandardCharsets;

public class PasswordValidator implements ConstraintValidator<ValidPassword, String> {

  private static final int MIN_CHARACTERS = 8;
  private static final int MAX_BYTES = 72; // BCrypt cannot hash more than this

  @Override
  public boolean isValid(String password, ConstraintValidatorContext context) {
    if (password == null) {
      return true;
    }
    if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
      context.disableDefaultConstraintViolation();
      context.buildConstraintViolationWithTemplate("Password is too long. Use at most 72 characters.")
          .addConstraintViolation();
      return false;
    }
    return !password.isBlank() && password.length() >= MIN_CHARACTERS;
  }
}
