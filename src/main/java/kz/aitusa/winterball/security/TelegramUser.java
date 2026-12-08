package kz.aitusa.winterball.security;

public record TelegramUser(
        long id,
        String username,
        String firstName,
        String lastName
) {}
