package kz.aitusa.winterball.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class ScannerDtos {

    private ScannerDtos() {}

    public record ScannerAuthRequest(
            @NotBlank(message = "Введите токен сканера")
            String token
    ) {}

    public record ScannerStatsResponse(
            boolean authorized,
            long totalRegistered,
            long totalCheckedIn,
            int maxRegistrations
    ) {}

    public record ParticipantInfo(
            Long id,
            String fullName,
            String studentGroup,
            String email,
            String telegramUsername,
            String qrToken,
            boolean checkedIn,
            Instant checkedInAt,
            Instant createdAt,
            boolean banned,
            String banReason
    ) {}

    public record CheckInResponse(
            boolean alreadyCheckedIn,
            ParticipantInfo participant
    ) {}

    public record AddBanRequest(
            String email,
            Long telegramId,
            @Size(max = 255, message = "Причина не должна превышать 255 символов")
            String reason
    ) {}

    public record BanEntry(
            Long id,
            String email,
            Long telegramId,
            String reason,
            Instant createdAt
    ) {}
}
