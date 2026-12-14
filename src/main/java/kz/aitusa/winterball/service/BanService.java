package kz.aitusa.winterball.service;

import kz.aitusa.winterball.exception.ApiException;
import kz.aitusa.winterball.model.BannedStudent;
import kz.aitusa.winterball.repository.BannedStudentRepository;
import kz.aitusa.winterball.validation.AituEmailValidator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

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

    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = ApiException.class)
    public void assertNotBanned(Long telegramId, String rawEmail) {
        Optional<BannedStudent> found = findBan(telegramId, rawEmail);
        if (found.isEmpty()) {
            return;
        }
        BannedStudent ban = found.get();

        // Авто-привязка telegram_id к записи бана по почте, чтобы нельзя было обойти бан с чужой почтой
        if (telegramId != null && ban.getTelegramId() == null && !bannedRepo.existsByTelegramId(telegramId)) {
            ban.setTelegramId(telegramId);
            bannedRepo.save(ban);
        }

        String detail = (ban.getReason() != null && !ban.getReason().isBlank())
                ? " Причина: " + ban.getReason() + "."
                : "";
        throw new ApiException(
                HttpStatus.FORBIDDEN,
                "BANNED_STUDENT",
                "Регистрация на Winter Ball для вас ограничена." + detail
                        + " Если вы считаете, что это ошибка, свяжитесь с поддержкой."
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void banTelegramForSpam(long telegramId, String reason) {
        if (bannedRepo.existsByTelegramId(telegramId)) {
            return;
        }
        BannedStudent ban = new BannedStudent();
        ban.setTelegramId(telegramId);
        ban.setReason(reason);
        bannedRepo.saveAndFlush(ban);
    }
}
