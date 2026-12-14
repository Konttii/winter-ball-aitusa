package kz.aitusa.winterball.repository;

import kz.aitusa.winterball.model.Registration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RegistrationRepository extends JpaRepository<Registration, Long> {
    Optional<Registration> findByTelegramId(Long telegramId);
    Optional<Registration> findByEmail(String email);
    Optional<Registration> findByQrToken(String qrToken);
    boolean existsByTelegramId(Long telegramId);
    boolean existsByEmail(String email);
    boolean existsByQrToken(String qrToken);
    long countByCheckedInTrue();
}
