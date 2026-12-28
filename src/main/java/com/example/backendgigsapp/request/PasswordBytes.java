package com.example.backendgigsapp.request;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.nio.charset.StandardCharsets;

/** BCrypt reads 72 bytes at most, and an accent or an emoji takes several of them. */
@Constraint(validatedBy = PasswordBytes.Validator.class)
@Documented
@Retention(RetentionPolicy.RUNTIME)
public @interface PasswordBytes {

    int MAX = 72;

    String message() default "Password is too long";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<PasswordBytes, String> {

        @Override
        public boolean isValid(String password, ConstraintValidatorContext context) {
            return password == null || password.getBytes(StandardCharsets.UTF_8).length <= MAX;
        }
    }
}
