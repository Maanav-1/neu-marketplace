package com.neumarket.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The rules for choosing a password. Null is allowed, so add {@code @NotBlank} where it is required.
 */
@Documented
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PasswordValidator.class)
public @interface ValidPassword {

  String message() default "Password must be at least 8 characters";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
