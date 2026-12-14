package kz.aitusa.winterball;

import com.fasterxml.jackson.databind.ObjectMapper;
import kz.aitusa.winterball.config.AppProperties;
import kz.aitusa.winterball.exception.ApiException;
import kz.aitusa.winterball.security.TelegramInitDataValidator;
import kz.aitusa.winterball.security.TelegramUser;
import kz.aitusa.winterball.validation.AituEmailValidator;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Stage1SecurityValidationTest {

    @Test
    void validatesAituEmailStrictFormat() {
        assertThat(AituEmailValidator.isValidEmail("254298@astanait.edu.kz")).isTrue();
        assertThat(AituEmailValidator.isValidEmail(" 001234@ASTANAIT.EDU.KZ ")).isTrue();
        assertThat(AituEmailValidator.isValidEmail("12345@astanait.edu.kz")).isFalse();
        assertThat(AituEmailValidator.isValidEmail("1234567@astanait.edu.kz")).isFalse();
        assertThat(AituEmailValidator.isValidEmail("25429a@astanait.edu.kz")).isFalse();
        assertThat(AituEmailValidator.isValidEmail("254298@gmail.com")).isFalse();
    }

    @Test
    void validatesTelegramInitDataSignature() throws Exception {
        String botToken = "123456:TEST_BOT_TOKEN";
        AppProperties props = new AppProperties(
                "@support",
                new AppProperties.Event(500),
                new AppProperties.Telegram(botToken, 3600, false),
                new AppProperties.Email(10, 60, 5, 3, 3, "noreply@astanait.edu.kz", "app-pass"),
                new AppProperties.Scanner("555001,555002"),
                new AppProperties.RateLimit(60, 10, 3, 3, 1000)
        );
        TelegramInitDataValidator validator = new TelegramInitDataValidator(props, new ObjectMapper());

        long now = Instant.now().getEpochSecond();
        String userJson = "{\"id\":424242,\"username\":\"aitu_student\",\"first_name\":\"Ali\",\"last_name\":\"K\"}";
        String dataCheck = "auth_date=" + now + "\nuser=" + userJson;

        byte[] secret = hmac("WebAppData".getBytes(StandardCharsets.UTF_8), botToken.getBytes(StandardCharsets.UTF_8));
        String hash = HexFormat.of().formatHex(hmac(secret, dataCheck.getBytes(StandardCharsets.UTF_8)));

        String initData = "user=" + URLEncoder.encode(userJson, StandardCharsets.UTF_8)
                + "&auth_date=" + now
                + "&hash=" + hash;

        TelegramUser parsed = validator.validateAndParse(initData);
        assertThat(parsed.id()).isEqualTo(424242L);
        assertThat(parsed.username()).isEqualTo("aitu_student");

        assertThatThrownBy(() -> validator.validateAndParse(initData + "0"))
                .isInstanceOf(ApiException.class);
    }

    private static byte[] hmac(byte[] key, byte[] data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }
}
