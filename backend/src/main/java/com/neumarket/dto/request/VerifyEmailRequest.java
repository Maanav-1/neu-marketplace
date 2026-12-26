package com.neumarket.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import com.neumarket.validation.ValidPassword;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class VerifyEmailRequest {

  @NotBlank(message = "Email is required")
  @Email(message = "Invalid email format")
  private String email;

  @NotBlank(message = "Verification code is required")
  @Size(min = 6, max = 6, message = "Verification code must be 6 digits")
  private String code;

  /**
   * Optional. Replaces the password given at signup, which may not have been chosen by the owner
   * of the email: anyone can sign up with someone else's address.
   */
  @ValidPassword
  private String password;
}