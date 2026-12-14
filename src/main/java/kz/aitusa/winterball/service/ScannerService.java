package kz.aitusa.winterball.service;

import kz.aitusa.winterball.config.AppProperties;
import kz.aitusa.winterball.dto.ScannerDtos.*;
import kz.aitusa.winterball.exception.ApiException;
import kz.aitusa.winterball.model.BannedStudent;
import kz.aitusa.winterball.model.Registration;
import kz.aitusa.winterball.repository.BannedStudentRepository;
import kz.aitusa.winterball.repository.RegistrationRepository;
import kz.aitusa.winterball.validation.AituEmailValidator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class ScannerService {

    private final AppProperties props;
    private final RegistrationRepository registrationRepo;
    private final BannedStudentRepository bannedRepo;
    private final BanService banService;

    public ScannerService(AppProperties props,
                          RegistrationRepository registrationRepo,
                          BannedStudentRepository bannedRepo,
                          BanService banService) {
        this.props = props;
        this.registrationRepo = registrationRepo;
        this.bannedRepo = bannedRepo;
        this.banService = banService;
    }

    public void assertValidToken(String providedToken) {
        String configured = props.scanner().token();
        if (configured == null || configured.isBlank()) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "SCANNER_NOT_CONFIGURED",
                    "Токен сканера не задан на сервере (SCANNER_TOKEN).");
        }
        if (providedToken == null || providedToken.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "MISSING_SCANNER_TOKEN",
                    "Введите токен доступа организатора.");
        }
        boolean match = MessageDigest.isEqual(
                configured.trim().getBytes(StandardCharsets.UTF_8),
                providedToken.trim().getBytes(StandardCharsets.UTF_8)
        );
        if (!match) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_SCANNER_TOKEN",
                    "Неверный токен сканера.");
        }
    }

    @Transactional(readOnly = true)
    public ScannerStatsResponse stats(String providedToken) {
        assertValidToken(providedToken);
        long total = registrationRepo.count();
        long checkedIn = registrationRepo.countByCheckedInTrue();
        return new ScannerStatsResponse(true, total, checkedIn, props.event().maxRegistrations());
    }

    @Transactional(readOnly = true)
    public ParticipantInfo lookupByQr(String providedToken, String rawQrToken) {
        assertValidToken(providedToken);
        Registration reg = findByToken(rawQrToken);
        return toInfo(reg);
    }

    @Transactional
    public CheckInResponse checkIn(String providedToken, String rawQrToken) {
        assertValidToken(providedToken);
        Registration reg = findByToken(rawQrToken);
        Optional<BannedStudent> ban = banService.findBan(reg.getTelegramId(), reg.getEmail());
        if (ban.isPresent()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "PARTICIPANT_BANNED",
                    "Вход запрещён: участник находится в бан-листе.");
        }
        if (reg.isCheckedIn()) {
            return new CheckInResponse(true, toInfo(reg));
        }
        reg.setCheckedIn(true);
        reg.setCheckedInAt(Instant.now());
        registrationRepo.save(reg);
        return new CheckInResponse(false, toInfo(reg));
    }

    @Transactional(readOnly = true)
    public List<BanEntry> listBans(String providedToken) {
        assertValidToken(providedToken);
        return bannedRepo.findAllByOrderByIdDesc().stream()
                .map(this::toBanEntry)
                .toList();
    }

    @Transactional
    public BanEntry addBan(String providedToken, AddBanRequest req) {
        assertValidToken(providedToken);

        String email = (req.email() != null && !req.email().isBlank())
                ? AituEmailValidator.normalize(req.email())
                : null;
        Long telegramId = req.telegramId();

        if (email == null && telegramId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAN_IDENTIFIER_REQUIRED",
                    "Укажите корпоративную почту (@astanait.edu.kz) или Telegram ID.");
        }
        if (email != null && !AituEmailValidator.isValidEmail(email)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EMAIL",
                    "Почта должна быть формата 6 цифр + @astanait.edu.kz.");
        }

        // Если студент уже зарегистрирован — подтянем недостающую пару (почту или TG ID) автоматически
        if (email != null && telegramId == null) {
            telegramId = registrationRepo.findByEmail(email).map(Registration::getTelegramId).orElse(null);
        } else if (telegramId != null && email == null) {
            email = registrationRepo.findByTelegramId(telegramId).map(Registration::getEmail).orElse(null);
        }

        if (email != null && bannedRepo.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_BANNED",
                    "Эта почта уже находится в бан-листе.");
        }
        if (telegramId != null && bannedRepo.existsByTelegramId(telegramId)) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_BANNED",
                    "Этот Telegram ID уже находится в бан-листе.");
        }

        BannedStudent entity = new BannedStudent();
        entity.setEmail(email);
        entity.setTelegramId(telegramId);
        entity.setReason(req.reason() != null && !req.reason().isBlank() ? req.reason().trim() : null);

        try {
            return toBanEntry(bannedRepo.saveAndFlush(entity));
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_BANNED",
                    "Этот студент уже находится в бан-листе.");
        }
    }

    @Transactional
    public void removeBan(String providedToken, Long banId) {
        assertValidToken(providedToken);
        if (!bannedRepo.existsById(banId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "BAN_NOT_FOUND",
                    "Запись в бан-листе не найдена.");
        }
        bannedRepo.deleteById(banId);
    }

    private Registration findByToken(String rawQrToken) {
        String token = rawQrToken == null ? "" : rawQrToken.trim();
        if (token.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_QR", "Пустой QR-код.");
        }
        return registrationRepo.findByQrToken(token)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QR_NOT_FOUND",
                        "Билет с таким QR-кодом не найден в базе."));
    }

    private ParticipantInfo toInfo(Registration reg) {
        Optional<BannedStudent> ban = banService.findBan(reg.getTelegramId(), reg.getEmail());
        return new ParticipantInfo(
                reg.getId(),
                reg.getFullName(),
                reg.getStudentGroup(),
                reg.getEmail(),
                reg.getTelegramUsername(),
                reg.getQrToken(),
                reg.isCheckedIn(),
                reg.getCheckedInAt(),
                reg.getCreatedAt(),
                ban.isPresent(),
                ban.map(BannedStudent::getReason).orElse(null)
        );
    }

    private BanEntry toBanEntry(BannedStudent b) {
        return new BanEntry(b.getId(), b.getEmail(), b.getTelegramId(), b.getReason(), b.getCreatedAt());
    }
}
