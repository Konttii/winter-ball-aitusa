package kz.aitusa.winterball.repository;

import kz.aitusa.winterball.model.EmailVerification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {

    Optional<EmailVerification> findTopByTelegramIdAndEmailOrderByCreatedAtDesc(Long telegramId, String email);

    Optional<EmailVerification> findTopByTelegramIdOrderByCreatedAtDesc(Long telegramId);

    List<EmailVerification> findTop10ByTelegramIdAndEmailOrderByCreatedAtDesc(Long telegramId, String email);

    long countByTelegramIdAndCreatedAtAfter(Long telegramId, Instant after);

    @Query("""
            select count(distinct e.email)
            from EmailVerification e
            where e.telegramId = :tgId
              and e.email <> :email
              and e.createdAt > :after
            """)
    long countOtherDistinctEmails(@Param("tgId") Long telegramId,
                                  @Param("email") String email,
                                  @Param("after") Instant after);

    boolean existsByTelegramIdAndEmailAndVerifiedAtIsNotNullAndVerifiedAtAfter(
            Long telegramId, String email, Instant after);
}
