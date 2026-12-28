package io.github.surmani.ticketflow.auth.security;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Optional;

/** Validates {@link AcceptablePassword}, reporting the exact policy rule that failed. */
public class AcceptablePasswordValidator implements ConstraintValidator<AcceptablePassword, String> {

    private final PasswordPolicy policy;

    public AcceptablePasswordValidator(PasswordPolicy policy) {
        this.policy = policy;
    }

    @Override
    public boolean isValid(String password, ConstraintValidatorContext context) {
        Optional<String> violation = policy.violation(password);
        if (violation.isEmpty()) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        // Plain text (no expression language), so user input can never be evaluated in the message.
        context.buildConstraintViolationWithTemplate(violation.get().replace("{", "\\{"))
                .addConstraintViolation();
        return false;
    }
}
