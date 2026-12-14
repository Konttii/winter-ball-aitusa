package kz.aitusa.winterball.repository;

import kz.aitusa.winterball.model.BannedStudent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BannedStudentRepository extends JpaRepository<BannedStudent, Long> {
    Optional<BannedStudent> findByTelegramId(Long telegramId);
    Optional<BannedStudent> findByEmail(String email);
    boolean existsByTelegramId(Long telegramId);
    boolean existsByEmail(String email);
    List<BannedStudent> findAllByOrderByIdDesc();
}
