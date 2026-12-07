package kz.aitusa.winterball.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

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
            String from,
            String appPassword
    ) {}

    public record Scanner(
            String token
    ) {}

    public record RateLimit(
            int generalPerMinute,
            int authPerMinute,
            int emailSendPerMinute,
            int maxBuckets
    ) {}
}
