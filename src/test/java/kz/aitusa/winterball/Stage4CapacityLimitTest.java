package kz.aitusa.winterball;

import kz.aitusa.winterball.exception.ApiException;
import kz.aitusa.winterball.model.Registration;
import kz.aitusa.winterball.repository.RegistrationRepository;
import kz.aitusa.winterball.security.TelegramUser;
import kz.aitusa.winterball.service.EmailVerificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "app.event.max-registrations=1")
class Stage4CapacityLimitTest {

    @Autowired
    RegistrationRepository registrationRepo;

    @Autowired
    EmailVerificationService emailService;

    @MockitoBean
    JavaMailSender mailSender;

    @Test
    void blocksNewRegistrationsWhenEventLimitReached() {
        registrationRepo.deleteAll();

        Registration reg = new Registration();
        reg.setTelegramId(77001L);
        reg.setEmail("254001@astanait.edu.kz");
        reg.setFullName("Первый Участник");
        reg.setStudentGroup("SE-2301");
        reg.setQrToken("WB-CAPTEST0001");
        registrationRepo.save(reg);

        TelegramUser second = new TelegramUser(77002L, "second_user", "Second", "User");
        assertThatThrownBy(() -> emailService.sendCode(second, "254002@astanait.edu.kz"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Лимит регистраций");
    }
}
