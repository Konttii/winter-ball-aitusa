package kz.aitusa.winterball.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.aitusa.winterball.config.AppProperties;
import kz.aitusa.winterball.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Component
public class TelegramInitDataValidator {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private final AppProperties props;
    private final ObjectMapper objectMapper;

    public TelegramInitDataValidator(AppProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
    }

    public TelegramUser validateAndParse(String initData) {
        if (initData == null || initData.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "MISSING_INIT_DATA",
                    "Откройте приложение внутри Telegram.");
        }

        String botToken = props.telegram().botToken();
        if (botToken == null || botToken.isBlank()) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "BOT_TOKEN_NOT_CONFIGURED",
                    "Сервер не настроен: отсутствует TELEGRAM_BOT_TOKEN.");
        }

        Map<String, String> params = parseQuery(initData);
        String providedHash = params.remove("hash");
        if (providedHash == null || providedHash.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_INIT_DATA",
                    "Некорректная подпись Telegram WebApp.");
        }

        String dataCheckString = params.entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining("\n"));

        byte[] secretKey = hmacSha256("WebAppData".getBytes(StandardCharsets.UTF_8),
                botToken.getBytes(StandardCharsets.UTF_8));
        byte[] computedBytes = hmacSha256(secretKey, dataCheckString.getBytes(StandardCharsets.UTF_8));
        String computedHash = HexFormat.of().formatHex(computedBytes);

        if (!MessageDigest.isEqual(
                computedHash.getBytes(StandardCharsets.UTF_8),
                providedHash.toLowerCase().getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_SIGNATURE",
                    "Не удалось подтвердить сессию Telegram. Перезапустите Mini App.");
        }

        validateAuthDate(params.get("auth_date"));
        return parseUser(params.get("user"));
    }

    private Map<String, String> parseQuery(String query) {
        Map<String, String> sorted = new TreeMap<>();
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) continue;
            int idx = pair.indexOf('=');
            if (idx <= 0) continue;
            String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
            String val = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
            sorted.put(key, val);
        }
        return sorted;
    }

    private void validateAuthDate(String rawAuthDate) {
        if (rawAuthDate == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "MISSING_AUTH_DATE",
                    "Некорректные данные авторизации Telegram.");
        }
        try {
            long authDate = Long.parseLong(rawAuthDate);
            long now = Instant.now().getEpochSecond();
            long maxAge = props.telegram().initDataMaxAgeSeconds();
            if (now - authDate > maxAge || authDate - now > 60) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED",
                        "Сессия Telegram устарела. Закройте и откройте Mini App заново.");
            }
        } catch (NumberFormatException e) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_AUTH_DATE",
                    "Некорректная дата авторизации Telegram.");
        }
    }

    private TelegramUser parseUser(String userJson) {
        if (userJson == null || userJson.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "MISSING_USER",
                    "Не удалось получить данные профиля Telegram.");
        }
        try {
            JsonNode node = objectMapper.readTree(userJson);
            if (!node.hasNonNull("id")) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_USER",
                        "В данных Telegram отсутствует ID пользователя.");
            }
            return new TelegramUser(
                    node.get("id").asLong(),
                    node.path("username").asText(null),
                    node.path("first_name").asText(""),
                    node.path("last_name").asText("")
            );
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_USER_JSON",
                    "Ошибка разбора профиля Telegram.");
        }
    }

    private static byte[] hmacSha256(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(key, HMAC_SHA256));
            return mac.doFinal(data);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 calculation failed", e);
        }
    }
}
