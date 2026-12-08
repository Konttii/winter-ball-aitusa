package kz.aitusa.winterball.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Locale;
import java.util.regex.Pattern;

public class AituEmailValidator implements ConstraintValidator<AituEmail, String> {

    public static final Pattern AITU_EMAIL_PATTERN = Pattern.compile("^\\d{6}@astanait\\.edu\\.kz$");

    public static String normalize(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isValidEmail(String raw) {
        return raw != null && AITU_EMAIL_PATTERN.matcher(normalize(raw)).matches();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return isValidEmail(value);
    }
}
