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

            @NotBlank(message = "Заполните ФИО (например, Иванов Иван Иванович)")
            @Size(min = 5, max = 120, message = "ФИО должно содержать от 5 до 120 символов")
            String fullName,

            @NotBlank(message = "Заполните учебную группу (например, SE-2301)")
            @Size(min = 4, max = 32, message = "Укажите группу в формате AITU (например, SE-2301)")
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
            String banReason,
            boolean isOrganizer
    ) {}
}
