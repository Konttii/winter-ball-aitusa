package kz.aitusa.winterball.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.aitusa.winterball.config.AppProperties;
import kz.aitusa.winterball.exception.ApiException;
import kz.aitusa.winterball.model.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

@Service
public class TelegramBotService {

    private static final Logger log = LoggerFactory.getLogger(TelegramBotService.class);

    private final AppProperties props;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public TelegramBotService(AppProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public void sendQrPhoto(Registration reg, byte[] pngBytes) {
        String botToken = props.telegram().botToken();
        if (botToken == null || botToken.isBlank()) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "BOT_TOKEN_NOT_CONFIGURED",
                    "Не задан TELEGRAM_BOT_TOKEN на сервере.");
        }

        String caption = """
                ❄️ Winter Ball — AITUSA

                ФИО: %s
                Группа: %s
                Почта: %s
                Билет: %s

                Покажите этот QR-код организатору на входе.
                """.formatted(reg.getFullName(), reg.getStudentGroup(), reg.getEmail(), reg.getQrToken());

        String boundary = "----WinterBallBoundary" + UUID.randomUUID().toString().replace("-", "");
        byte[] body = buildMultipart(
                boundary,
                String.valueOf(reg.getTelegramId()),
                caption,
                "winter-ball-" + reg.getQrToken() + ".png",
                pngBytes
        );

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.telegram.org/bot" + botToken + "/sendPhoto"))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode json = objectMapper.readTree(response.body());
            if (response.statusCode() == 200 && json.path("ok").asBoolean(false)) {
                return;
            }
            int errorCode = json.path("error_code").asInt(response.statusCode());
            String desc = json.path("description").asText("Telegram API error");
            log.warn("Telegram sendPhoto failed (code={}): {}", errorCode, desc);
            if (errorCode == 403 || desc.toLowerCase().contains("chat not found") || desc.toLowerCase().contains("blocked")) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "BOT_CHAT_REQUIRED",
                        "Нажмите /start в чате с ботом, чтобы бот смог отправить вам QR-код.");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "TELEGRAM_SEND_FAILED",
                    "Не удалось отправить QR в чат Telegram. Попробуйте ещё раз.");
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to send QR photo to Telegram user {}", reg.getTelegramId(), e);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "TELEGRAM_SEND_FAILED",
                    "Ошибка отправки QR в Telegram. Попробуйте позже.");
        }
    }

    private static byte[] buildMultipart(String boundary,
                                         String chatId,
                                         String caption,
                                         String fileName,
                                         byte[] fileBytes) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            writeTextField(out, boundary, "chat_id", chatId);
            writeTextField(out, boundary, "caption", caption);

            out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"photo\"; filename=\"" + fileName + "\"\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            out.write("Content-Type: image/png\r\n\r\n".getBytes(StandardCharsets.UTF_8));
            out.write(fileBytes);
            out.write("\r\n".getBytes(StandardCharsets.UTF_8));
            out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to build multipart body", e);
        }
    }

    private static void writeTextField(ByteArrayOutputStream out, String boundary, String name, String value) throws Exception {
        out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(value.getBytes(StandardCharsets.UTF_8));
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }
}
