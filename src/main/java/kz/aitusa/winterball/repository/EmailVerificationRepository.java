package kz.aitusa.winterball.repository;

import kz.aitusa.winterball.model.EmailVerification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {

    Optional<EmailVerification> findTopByTelegramIdAndEmailOrderByCreatedAtDesc(Long telegramId, String email);

    List<EmailVerification> findTop10ByTelegramIdAndEmailOrderByCreatedAtDesc(Long telegramId, String email);

    boolean existsByTelegramIdAndEmailAndVerifiedAtIsNotNullAndVerifiedAtAfter(
            Long telegramId, String email, Instant after);
}
