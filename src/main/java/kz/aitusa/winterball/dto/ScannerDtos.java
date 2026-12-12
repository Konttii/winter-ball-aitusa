package kz.aitusa.winterball.dto;

import jakarta.validation.constraints.NotBlank;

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
            Instant createdAt
    ) {}

    public record CheckInResponse(
            boolean alreadyCheckedIn,
            ParticipantInfo participant
    ) {}
}
