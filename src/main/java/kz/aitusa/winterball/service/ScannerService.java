package kz.aitusa.winterball.service;

import kz.aitusa.winterball.config.AppProperties;
import kz.aitusa.winterball.dto.ScannerDtos.CheckInResponse;
import kz.aitusa.winterball.dto.ScannerDtos.ParticipantInfo;
import kz.aitusa.winterball.dto.ScannerDtos.ScannerStatsResponse;
import kz.aitusa.winterball.exception.ApiException;
import kz.aitusa.winterball.model.Registration;
import kz.aitusa.winterball.repository.RegistrationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;

@Service
public class ScannerService {

    private final AppProperties props;
    private final RegistrationRepository registrationRepo;

    public ScannerService(AppProperties props, RegistrationRepository registrationRepo) {
        this.props = props;
        this.registrationRepo = registrationRepo;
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
        if (reg.isCheckedIn()) {
            return new CheckInResponse(true, toInfo(reg));
        }
        reg.setCheckedIn(true);
        reg.setCheckedInAt(Instant.now());
        registrationRepo.save(reg);
        return new CheckInResponse(false, toInfo(reg));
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
        return new ParticipantInfo(
                reg.getId(),
                reg.getFullName(),
                reg.getStudentGroup(),
                reg.getEmail(),
                reg.getTelegramUsername(),
                reg.getQrToken(),
                reg.isCheckedIn(),
                reg.getCheckedInAt(),
                reg.getCreatedAt()
        );
    }
}
