package kz.aitusa.winterball.service;

import kz.aitusa.winterball.config.AppProperties;
import kz.aitusa.winterball.dto.RegistrationDtos.SendCodeResponse;
import kz.aitusa.winterball.dto.RegistrationDtos.VerifyCodeResponse;
import kz.aitusa.winterball.exception.ApiException;
import kz.aitusa.winterball.model.EmailVerification;
import kz.aitusa.winterball.repository.EmailVerificationRepository;
import kz.aitusa.winterball.repository.RegistrationRepository;
import kz.aitusa.winterball.security.TelegramUser;
import kz.aitusa.winterball.validation.AituEmailValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration VERIFICATION_VALIDITY = Duration.ofHours(24);

    private final EmailVerificationRepository verificationRepo;
    private final RegistrationRepository registrationRepo;
    private final BanService banService;
    private final JavaMailSender mailSender;
    private final AppProperties props;

    public EmailVerificationService(EmailVerificationRepository verificationRepo,
                                    RegistrationRepository registrationRepo,
                                    BanService banService,
                                    JavaMailSender mailSender,
                                    AppProperties props) {
        this.verificationRepo = verificationRepo;
        this.registrationRepo = registrationRepo;
        this.banService = banService;
        this.mailSender = mailSender;
        this.props = props;
    }

    @Transactional
    public SendCodeResponse sendCode(TelegramUser user, String rawEmail) {
        String email = AituEmailValidator.normalize(rawEmail);
        if (!AituEmailValidator.isValidEmail(email)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EMAIL",
                    "Укажите корпоративную почту формата 6 цифр + @astanait.edu.kz.");
        }

        banService.assertNotBanned(user.id(), email);

        if (registrationRepo.existsByTelegramId(user.id())) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_REGISTERED",
                    "Этот Telegram-аккаунт уже зарегистрирован на Winter Ball.");
        }
        if (registrationRepo.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_USED",
                    "Эта почта уже использована для регистрации.");
        }
        if (props.event().hasLimit() && registrationRepo.count() >= props.event().maxRegistrations()) {
            throw new ApiException(HttpStatus.CONFLICT, "EVENT_FULL",
                    "Лимит регистраций на Winter Ball исчерпан. Все места заняты.");
        }

        Instant now = Instant.now();

        // Анти-спам: если с одного Telegram-аккаунта пытаются подтвердить 4-ю разную почту за 24ч — автобан
        int maxDistinct = props.email().maxDistinctEmailsBeforeBan();
        if (maxDistinct > 0) {
            long otherDistinct = verificationRepo.countOtherDistinctEmails(
                    user.id(), email, now.minus(Duration.ofHours(24)));
            if (otherDistinct >= maxDistinct) {
                String reason = "Спам: попытка подтвердить несколько разных почт";
                banService.banTelegramForSpam(user.id(), reason);
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "BANNED_STUDENT",
                        "Регистрация на Winter Ball для вас ограничена. Причина: " + reason
                                + ". Если вы считаете, что это ошибка, свяжитесь с поддержкой."
                );
            }
        }

        // Глобальный кулдаун 1 письмо / 60 сек с одного Telegram-аккаунта (на любые почты)
        int cooldown = props.email().resendCooldownSeconds();
        if (cooldown > 0) {
            var lastAny = verificationRepo.findTopByTelegramIdOrderByCreatedAtDesc(user.id());
            if (lastAny.isPresent()) {
                long elapsed = Duration.between(lastAny.get().getCreatedAt(), now).getSeconds();
                if (elapsed < cooldown) {
                    long wait = cooldown - elapsed;
                    throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RESEND_COOLDOWN",
                            "Повторная отправка кода будет доступна через " + wait + " сек.");
                }
            }
        }

        // Часовой лимит отправки писем с одного Telegram-аккаунта (без бана — для обычных студентов)
        int maxPerHour = props.email().maxSendsPerHour();
        if (maxPerHour > 0) {
            long sentLastHour = verificationRepo.countByTelegramIdAndCreatedAtAfter(
                    user.id(), now.minus(Duration.ofHours(1)));
            if (sentLastHour >= maxPerHour) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "EMAIL_HOURLY_LIMIT",
                        "Превышен лимит отправки писем (макс. " + maxPerHour
                                + " в час). Попробуйте позже или напишите в поддержку.");
            }
        }

        var recent = verificationRepo.findTop10ByTelegramIdAndEmailOrderByCreatedAtDesc(user.id(), email);

        Set<String> previousHashes = recent.stream()
                .map(EmailVerification::getCodeHash)
                .collect(Collectors.toSet());

        String code = generateUniqueOtp(user.id(), email, previousHashes);
        String codeHash = hashCode(user.id(), email, code);

        EmailVerification entity = new EmailVerification();
        entity.setTelegramId(user.id());
        entity.setEmail(email);
        entity.setCodeHash(codeHash);
        entity.setAttempts(0);
        entity.setExpiresAt(now.plus(Duration.ofMinutes(props.email().codeTtlMinutes())));
        entity.setCreatedAt(now);
        verificationRepo.save(entity);

        deliverOtpEmail(email, code);

        return new SendCodeResponse(
                true,
                email,
                props.email().resendCooldownSeconds(),
                props.email().codeTtlMinutes()
        );
    }

    @Transactional(noRollbackFor = ApiException.class)
    public VerifyCodeResponse verifyCode(TelegramUser user, String rawEmail, String code) {
        String email = AituEmailValidator.normalize(rawEmail);
        banService.assertNotBanned(user.id(), email);

        EmailVerification record = verificationRepo
                .findTopByTelegramIdAndEmailOrderByCreatedAtDesc(user.id(), email)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "CODE_NOT_FOUND",
                        "Код подтверждения не найден. Запросите новый код."));

        if (record.getVerifiedAt() != null) {
            return new VerifyCodeResponse(true, email);
        }

        if (Instant.now().isAfter(record.getExpiresAt())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CODE_EXPIRED",
                    "Срок действия кода истёк. Нажмите «Отправить повторно».");
        }

        if (record.getAttempts() >= props.email().maxAttempts()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                    "Превышено число попыток ввода кода. Запросите новый код.");
        }

        String providedHash = hashCode(user.id(), email, code.trim());
        boolean match = MessageDigest.isEqual(
                record.getCodeHash().getBytes(StandardCharsets.UTF_8),
                providedHash.getBytes(StandardCharsets.UTF_8)
        );

        if (!match) {
            record.setAttempts(record.getAttempts() + 1);
            verificationRepo.save(record);
            int left = Math.max(0, props.email().maxAttempts() - record.getAttempts());
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE",
                    "Неверный код подтверждения. Осталось попыток: " + left + ".");
        }

        record.setVerifiedAt(Instant.now());
        verificationRepo.save(record);
        return new VerifyCodeResponse(true, email);
    }

    public void assertEmailVerified(long telegramId, String normalizedEmail) {
        Instant cutoff = Instant.now().minus(VERIFICATION_VALIDITY);
        boolean verified = verificationRepo.existsByTelegramIdAndEmailAndVerifiedAtIsNotNullAndVerifiedAtAfter(
                telegramId, normalizedEmail, cutoff);
        if (!verified) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMAIL_NOT_VERIFIED",
                    "Сначала подтвердите корпоративную почту с помощью 6-значного кода.");
        }
    }

    private String generateUniqueOtp(long telegramId, String email, Set<String> previousHashes) {
        byte[] secret = resolveSecretKey();
        for (int attempt = 0; attempt < 20; attempt++) {
            byte[] nonce = new byte[16];
            RANDOM.nextBytes(nonce);
            String payload = telegramId + ":" + email + ":" + System.nanoTime() + ":" + HexFormat.of().formatHex(nonce);
            byte[] digest = hmacSha256(secret, payload.getBytes(StandardCharsets.UTF_8));
            int offset = digest[digest.length - 1] & 0x0f;
            int binary = ByteBuffer.wrap(digest, offset, 4).getInt() & 0x7fffffff;
            String code = String.format("%06d", binary % 1_000_000);
            if (!previousHashes.contains(hashCode(telegramId, email, code))) {
                return code;
            }
        }
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    private String hashCode(long telegramId, String email, String code) {
        byte[] secret = resolveSecretKey();
        String data = telegramId + "|" + email + "|" + code;
        return HexFormat.of().formatHex(hmacSha256(secret, data.getBytes(StandardCharsets.UTF_8)));
    }

    private byte[] resolveSecretKey() {
        String key = props.email().appPassword();
        if (key == null || key.isBlank()) {
            key = "winter-ball-dev-otp-secret";
        }
        return key.getBytes(StandardCharsets.UTF_8);
    }

    private void deliverOtpEmail(String toEmail, String code) {
        String appPassword = props.email().appPassword();
        String from = props.email().from();

        if (appPassword == null || appPassword.isBlank() || from == null || from.isBlank()) {
            if (props.telegram().allowDevMode()) {
                log.warn("[DEV MODE] OTP code for {}: {}", toEmail, code);
                return;
            }
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "MAIL_NOT_CONFIGURED",
                    "Почтовый сервер не настроен. Обратитесь к организатору.");
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(toEmail);
            message.setSubject("Winter Ball — AITUSA: код подтверждения (" + code + ")");
            message.setText("""
                    Здравствуйте!

                    Ваш 6-значный код подтверждения для регистрации на Winter Ball — AITUSA:

                        %s

                    Код действителен %d минут. Никому не передавайте его.
                    Если вы не запрашивали код, просто проигнорируйте это письмо.

                    С уважением,
                    AITUSA Winter Ball
                    """.formatted(code, props.email().codeTtlMinutes()));
            mailSender.send(message);
        } catch (Exception e) {
            log.error("Failed to send OTP email to {}", toEmail, e);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "MAIL_SEND_FAILED",
                    "Не удалось отправить письмо на почту. Попробуйте позже или напишите в поддержку.");
        }
    }

    private static byte[] hmacSha256(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 failed", e);
        }
    }
}
