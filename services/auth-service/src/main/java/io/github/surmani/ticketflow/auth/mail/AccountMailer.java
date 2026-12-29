package io.github.surmani.ticketflow.auth.mail;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends account e-mails as plain text.
 *
 * <p>E-mails are sent in the background and only after the transaction commits, so: a link is never sent for data that
 * was rolled back; the API response time does not depend on the SMTP server (and does not reveal which path was taken);
 * and an SMTP outage does not fail the request. Failures are logged without the recipient or the token.
 */
@Component
class AccountMailer {

    private static final Logger LOG = LoggerFactory.getLogger(AccountMailer.class);

    private final JavaMailSender mailSender;
    private final String from;
    private final String verificationLinkBaseUrl;
    private final String loginUrl;
    private final Duration tokenValidity;
    private final String passwordResetLinkBaseUrl;

    AccountMailer(
            JavaMailSender mailSender,
            @Value("${auth.mail.from}") String from,
            @Value("${auth.verification.link-base-url}") String verificationLinkBaseUrl,
            @Value("${auth.login-url}") String loginUrl,
            @Value("${auth.verification.token-validity}") Duration tokenValidity,
            @Value("${auth.password-reset.link-base-url}") String passwordResetLinkBaseUrl) {
        this.mailSender = mailSender;
        this.from = from;
        this.verificationLinkBaseUrl = verificationLinkBaseUrl;
        this.loginUrl = loginUrl;
        this.tokenValidity = tokenValidity;
        this.passwordResetLinkBaseUrl = passwordResetLinkBaseUrl;
    }

    @Async
    @TransactionalEventListener(fallbackExecution = true)
    void onPasswordResetEmailRequested(PasswordResetEmailRequested event) {
        // In the URL fragment, like the verification link: never sent to a server, so not in logs or Referer headers.
        String link = passwordResetLinkBaseUrl + "#token=" + event.token();
        send(event.email(), "Reset your TicketFlow password", """
                Hi,

                Someone asked to reset the password of your TicketFlow account. To choose a new password, open:

                %s

                This link expires in %d minutes and can be used only once. Resetting the password logs you out
                everywhere.
                If you did not ask for this, you can ignore this e-mail: your password stays the same.
                """.formatted(
                        link, event.validity().toMinutes()));
    }

    @Async
    @TransactionalEventListener(fallbackExecution = true)
    void onPasswordChangedNoticeRequested(PasswordChangedNoticeRequested event) {
        send(event.email(), "Your TicketFlow password was changed", """
                Hi,

                The password of your TicketFlow account was just changed, and every session was logged out.

                If it was you, there is nothing else to do. Log in here: %s
                If it was not you, reset your password right away from the login page and contact support.
                """.formatted(loginUrl));
    }

    @Async
    @TransactionalEventListener(fallbackExecution = true)
    void onVerificationEmailRequested(VerificationEmailRequested event) {
        // The token goes in the URL fragment (#), which browsers never send to any server,
        // so it does not end up in access logs or Referer headers.
        String link = verificationLinkBaseUrl + "#token=" + event.token();
        send(event.email(), "Confirm your TicketFlow account", """
                Hi,

                Confirm your e-mail address to activate your TicketFlow account:

                %s

                This link expires in %d hours and can be used only once.
                If you did not create an account, you can ignore this e-mail.
                """.formatted(link, tokenValidity.toHours()));
    }

    @Async
    @TransactionalEventListener(fallbackExecution = true)
    void onSignUpAttemptNoticeRequested(SignUpAttemptNoticeRequested event) {
        send(event.email(), "TicketFlow: sign-up attempt with your e-mail", """
                Hi,

                Someone tried to create a TicketFlow account with this e-mail address, which already has an account.

                If it was you, log in here: %s
                If it was not you, you can ignore this e-mail. Nothing was changed in your account.
                """.formatted(loginUrl));
    }

    private void send(String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        try {
            mailSender.send(message);
            LOG.info("Account e-mail sent: {}", subject);
        } catch (MailException e) {
            // The exception message can contain the recipient: log only its type.
            LOG.warn(
                    "Account e-mail could not be sent ({}): {}",
                    subject,
                    e.getClass().getSimpleName());
        }
    }
}
