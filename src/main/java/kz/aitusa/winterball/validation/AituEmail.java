package kz.aitusa.winterball.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

@Documented
@Constraint(validatedBy = AituEmailValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface AituEmail {
    String message() default "Почта должна быть в формате 6 цифр + @astanait.edu.kz (например, 254298@astanait.edu.kz)";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
