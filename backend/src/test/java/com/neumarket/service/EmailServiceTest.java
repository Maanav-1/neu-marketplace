package com.neumarket.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@ExtendWith(OutputCaptureExtension.class)
class EmailServiceTest {

  private static final String CODE = "481516";

  private final JavaMailSender mailSender = mock(JavaMailSender.class);
  private final EmailService emailService = new EmailService(mailSender);

  @BeforeEach
  void setSender() {
    ReflectionTestUtils.setField(emailService, "fromEmail", "noreply@example.com");
  }

  @Test
  void codesAreEmailedButNotLogged(CapturedOutput output) {
    emailService.sendVerificationEmail("student@example.com", CODE);

    ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(mailSender).send(sent.capture());
    assertThat(sent.getValue().getText()).contains(CODE);
    assertThat(output).contains("student@example.com").doesNotContain(CODE);
  }

  @Test
  void codesAreNotLoggedWhenSendingFails(CapturedOutput output) {
    doThrow(new MailSendException("smtp down")).when(mailSender).send(any(SimpleMailMessage.class));

    emailService.sendVerificationEmail("student@example.com", CODE);
    emailService.sendPasswordResetEmail("student@example.com", CODE);

    assertThat(output)
        .contains("Failed to send verification email to student@example.com")
        .contains("Failed to send password reset email to student@example.com")
        .doesNotContain(CODE);
  }
}
