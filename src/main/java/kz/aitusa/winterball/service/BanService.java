package kz.aitusa.winterball.service;

import kz.aitusa.winterball.exception.ApiException;
import kz.aitusa.winterball.model.BannedStudent;
import kz.aitusa.winterball.repository.BannedStudentRepository;
import kz.aitusa.winterball.validation.AituEmailValidator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class BanService {

    private final BannedStudentRepository bannedRepo;

    public BanService(BannedStudentRepository bannedRepo) {
        this.bannedRepo = bannedRepo;
    }

    public Optional<BannedStudent> findBan(Long telegramId, String rawEmail) {
        if (telegramId != null) {
            Optional<BannedStudent> byTg = bannedRepo.findByTelegramId(telegramId);
            if (byTg.isPresent()) {
                return byTg;
            }
        }
        if (rawEmail != null && !rawEmail.isBlank()) {
            return bannedRepo.findByEmail(AituEmailValidator.normalize(rawEmail));
        }
        return Optional.empty();
    }

    public void assertNotBanned(Long telegramId, String rawEmail) {
        findBan(telegramId, rawEmail).ifPresent(ban -> {
            String detail = (ban.getReason() != null && !ban.getReason().isBlank())
                    ? " Причина: " + ban.getReason() + "."
                    : "";
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "BANNED_STUDENT",
                    "Регистрация на Winter Ball для вас ограничена." + detail
                            + " Если вы считаете, что это ошибка, свяжитесь с поддержкой."
            );
        });
    }
}
