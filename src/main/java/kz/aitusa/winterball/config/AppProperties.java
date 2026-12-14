package kz.aitusa.winterball.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String supportTelegram,
        Event event,
        Telegram telegram,
        Email email,
        Scanner scanner,
        RateLimit rateLimit
) {
    public record Event(
            int maxRegistrations
    ) {
        public boolean hasLimit() {
            return maxRegistrations > 0;
        }
    }

    public record Telegram(
            String botToken,
            long initDataMaxAgeSeconds,
            boolean allowDevMode
    ) {}

    public record Email(
            int codeTtlMinutes,
            int resendCooldownSeconds,
            int maxAttempts,
            int maxSendsPerHour,
            int maxDistinctEmailsBeforeBan,
            String from,
            String appPassword
    ) {}

    public record Scanner(
            String allowedUsers
    ) {
        public Set<Long> allowedTelegramIds() {
            if (allowedUsers == null || allowedUsers.isBlank()) {
                return Set.of();
            }
            return Arrays.stream(allowedUsers.split("[,;\\s]+"))
                    .map(String::trim)
                    .filter(s -> s.matches("^\\d+$"))
                    .map(Long::parseLong)
                    .collect(Collectors.toUnmodifiableSet());
        }

        public boolean isAllowed(long telegramId) {
            return allowedTelegramIds().contains(telegramId);
        }
    }

    public record RateLimit(
            int generalPerMinute,
            int authPerMinute,
            int emailSendPerMinute,
            int qrSendPerMinute,
            int maxBuckets
    ) {}
}
