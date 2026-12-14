package kz.aitusa.winterball.service;

import kz.aitusa.winterball.config.AppProperties;
import kz.aitusa.winterball.dto.RegistrationDtos.MeStatusResponse;
import kz.aitusa.winterball.dto.RegistrationDtos.RegisterRequest;
import kz.aitusa.winterball.dto.RegistrationDtos.RegistrationView;
import kz.aitusa.winterball.exception.ApiException;
import kz.aitusa.winterball.model.BannedStudent;
import kz.aitusa.winterball.model.Registration;
import kz.aitusa.winterball.repository.RegistrationRepository;
import kz.aitusa.winterball.security.TelegramUser;
import kz.aitusa.winterball.validation.AituEmailValidator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class RegistrationService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern FULL_NAME_PATTERN =
            Pattern.compile("^[\\p{L}][\\p{L}'’\\- ]{3,118}[\\p{L}]$");
    private static final Pattern GROUP_PATTERN =
            Pattern.compile("^[A-Z]{2,6}-\\d{3,4}[A-Z]?$");
    private final Object capacityLock = new Object();

    private final RegistrationRepository registrationRepo;
    private final BanService banService;
    private final EmailVerificationService emailVerificationService;
    private final QrCodeService qrCodeService;
    private final TelegramBotService telegramBotService;
    private final AppProperties props;

    public RegistrationService(RegistrationRepository registrationRepo,
                               BanService banService,
                               EmailVerificationService emailVerificationService,
                               QrCodeService qrCodeService,
                               TelegramBotService telegramBotService,
                               AppProperties props) {
        this.registrationRepo = registrationRepo;
        this.banService = banService;
        this.emailVerificationService = emailVerificationService;
        this.qrCodeService = qrCodeService;
        this.telegramBotService = telegramBotService;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public MeStatusResponse getStatus(TelegramUser user) {
        boolean organizer = props.scanner().isAllowed(user.id());
        Optional<BannedStudent> ban = banService.findBan(user.id(), null);
        if (ban.isPresent()) {
            return new MeStatusResponse("BANNED", null, ban.get().getReason(), organizer);
        }
        return registrationRepo.findByTelegramId(user.id())
                .map(reg -> new MeStatusResponse("REGISTERED", toView(reg, true), null, organizer))
                .orElseGet(() -> new MeStatusResponse("NOT_REGISTERED", null, null, organizer));
    }

    @Transactional
    public RegistrationView register(TelegramUser user, RegisterRequest req) {
        String email = AituEmailValidator.normalize(req.email());
        if (!AituEmailValidator.isValidEmail(email)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EMAIL",
                    "Неверный формат корпоративной почты.");
        }

        banService.assertNotBanned(user.id(), email);

        if (registrationRepo.existsByTelegramId(user.id())) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_REGISTERED",
                    "1 Telegram-аккаунт может оформить только 1 регистрацию.");
        }
        if (registrationRepo.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_USED",
                    "Эта корпоративная почта уже зарегистрирована.");
        }

        emailVerificationService.assertEmailVerified(user.id(), email);

        String normalizedFullName = validateAndNormalizeFullName(req.fullName());
        String normalizedGroup = validateAndNormalizeGroup(req.studentGroup());

        synchronized (capacityLock) {
            if (props.event().hasLimit() && registrationRepo.count() >= props.event().maxRegistrations()) {
                throw new ApiException(HttpStatus.CONFLICT, "EVENT_FULL",
                        "Лимит регистраций на Winter Ball исчерпан. Все места заняты.");
            }

            Registration reg = new Registration();
            reg.setTelegramId(user.id());
            reg.setTelegramUsername(user.username());
            reg.setEmail(email);
            reg.setFullName(normalizedFullName);
            reg.setStudentGroup(normalizedGroup);
            reg.setQrToken(generateUniqueQrToken());

            try {
                Registration saved = registrationRepo.saveAndFlush(reg);
                return toView(saved, true);
            } catch (DataIntegrityViolationException ex) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_REGISTRATION",
                        "Регистрация для этого Telegram-аккаунта или почты уже существует.");
            }
        }
    }

    @Transactional(readOnly = true)
    public byte[] getMyQrPng(TelegramUser user) {
        Registration reg = registrationRepo.findByTelegramId(user.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_REGISTERED",
                        "Регистрация не найдена."));
        return qrCodeService.generatePng(reg.getQrToken(), 512);
    }

    @Transactional(readOnly = true)
    public void sendMyQrToTelegram(TelegramUser user) {
        Registration reg = registrationRepo.findByTelegramId(user.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_REGISTERED",
                        "Регистрация не найдена."));
        byte[] png = qrCodeService.generatePng(reg.getQrToken(), 512);
        telegramBotService.sendQrPhoto(reg, png);
    }

    public RegistrationView toView(Registration reg, boolean includeQrImage) {
        return new RegistrationView(
                reg.getId(),
                reg.getEmail(),
                reg.getFullName(),
                reg.getStudentGroup(),
                reg.getTelegramUsername(),
                reg.getQrToken(),
                includeQrImage ? qrCodeService.generateDataUrl(reg.getQrToken()) : null,
                reg.isCheckedIn(),
                reg.getCheckedInAt(),
                reg.getCreatedAt()
        );
    }

    private String validateAndNormalizeFullName(String raw) {
        String name = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FULL_NAME",
                    "Заполните ФИО (например, Иванов Иван Иванович).");
        }
        String[] parts = name.split(" ");
        if (parts.length < 2) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FULL_NAME",
                    "Укажите минимум фамилию и имя через пробел.");
        }
        if (name.length() < 5 || name.length() > 120 || !FULL_NAME_PATTERN.matcher(name).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FULL_NAME",
                    "ФИО должно содержать только буквы, пробелы или дефис (без цифр и символов).");
        }
        return name;
    }

    private String validateAndNormalizeGroup(String raw) {
        String group = raw == null ? "" : raw.trim()
                .replace('–', '-')
                .replace('—', '-')
                .replaceAll("\\s+", "-")
                .toUpperCase(Locale.ROOT);
        if (group.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_GROUP",
                    "Заполните учебную группу (например, SE-2301).");
        }
        if (!GROUP_PATTERN.matcher(group).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_GROUP",
                    "Укажите учебную группу в формате AITU (латиницей), например SE-2301 или BDA-2402.");
        }
        return group;
    }

    private String generateUniqueQrToken() {
        for (int i = 0; i < 10; i++) {
            byte[] bytes = new byte[16];
            RANDOM.nextBytes(bytes);
            String token = "WB-" + HexFormat.of().formatHex(bytes).toUpperCase();
            if (!registrationRepo.existsByQrToken(token)) {
                return token;
            }
        }
        throw new IllegalStateException("Could not generate unique QR token");
    }
}
