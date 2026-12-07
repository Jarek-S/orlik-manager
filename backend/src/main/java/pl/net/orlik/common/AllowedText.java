package pl.net.orlik.common;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Text typed by people holds only the characters its {@link UserText.Kind} allows; {@code null} and empty pass (use
 * {@code @NotBlank} where a value is required). A request that breaks it gets {@code INVALID_INPUT}.
 */
@Documented
@Constraint(validatedBy = AllowedText.Validator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface AllowedText {

    UserText.Kind value();

    String message() default "contains characters that are not allowed";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<AllowedText, String> {

        private UserText.Kind kind;

        @Override
        public void initialize(AllowedText annotation) {
            kind = annotation.value();
        }

        @Override
        public boolean isValid(String text, ConstraintValidatorContext context) {
            return text == null || UserText.allowed(kind, text);
        }
    }
}
