package kz.aitusa.winterball.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kz.aitusa.winterball.validation.AituEmail;

import java.time.Instant;

public final class RegistrationDtos {

    private RegistrationDtos() {}

    public record SendCodeRequest(
            @NotBlank(message = "Введите корпоративную почту")
            @AituEmail
            String email
    ) {}

    public record SendCodeResponse(
            boolean sent,
            String email,
            int cooldownSeconds,
            int expiresInMinutes
    ) {}

    public record VerifyCodeRequest(
            @NotBlank(message = "Введите корпоративную почту")
            @AituEmail
            String email,

            @NotBlank(message = "Введите 6-значный код")
            @Pattern(regexp = "^\\d{6}$", message = "Код должен состоять из 6 цифр")
            String code
    ) {}

    public record VerifyCodeResponse(
            boolean verified,
            String email
    ) {}

    public record RegisterRequest(
            @NotBlank(message = "Введите корпоративную почту")
            @AituEmail
            String email,

            @NotBlank(message = "Введите ФИО")
            @Size(min = 3, max = 120, message = "ФИО должно содержать от 3 до 120 символов")
            String fullName,

            @NotBlank(message = "Укажите группу")
            @Size(min = 2, max = 32, message = "Название группы должно быть от 2 до 32 символов")
            String studentGroup
    ) {}

    public record RegistrationView(
            Long id,
            String email,
            String fullName,
            String studentGroup,
            String telegramUsername,
            String qrToken,
            String qrImageDataUrl,
            boolean checkedIn,
            Instant checkedInAt,
            Instant createdAt
    ) {}

    public record MeStatusResponse(
            String status,
            RegistrationView registration,
            String banReason
    ) {}
}
