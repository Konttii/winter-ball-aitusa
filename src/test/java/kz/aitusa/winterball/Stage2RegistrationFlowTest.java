package kz.aitusa.winterball;

import kz.aitusa.winterball.dto.RegistrationDtos.RegisterRequest;
import kz.aitusa.winterball.dto.RegistrationDtos.RegistrationView;
import kz.aitusa.winterball.exception.ApiException;
import kz.aitusa.winterball.model.BannedStudent;
import kz.aitusa.winterball.repository.BannedStudentRepository;
import kz.aitusa.winterball.security.TelegramUser;
import kz.aitusa.winterball.service.EmailVerificationService;
import kz.aitusa.winterball.service.RegistrationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

@SpringBootTest
@ActiveProfiles("test")
class Stage2RegistrationFlowTest {

    @Autowired
    EmailVerificationService emailService;

    @Autowired
    RegistrationService registrationService;

    @Autowired
    BannedStudentRepository bannedRepo;

    @MockitoBean
    JavaMailSender mailSender;

    @Test
    void fullOtpAndSingleRegistrationAndBanFlow() {
        TelegramUser user = new TelegramUser(10001L, "ali_aitu", "Ali", "K");
        String email = "254298@astanait.edu.kz";

        emailService.sendCode(user, email);

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, atLeastOnce()).send(captor.capture());
        String body = captor.getValue().getText();
        Matcher m = Pattern.compile("\\b(\\d{6})\\b").matcher(body);
        assertThat(m.find()).isTrue();
        String code = m.group(1);

        emailService.verifyCode(user, email, code);

        // Валидация ФИО и группы
        assertThatThrownBy(() -> registrationService.register(
                user, new RegisterRequest(email, "Али", "SE-2301")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("фамилию и имя");

        assertThatThrownBy(() -> registrationService.register(
                user, new RegisterRequest(email, "Али Касымов", "   ")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Заполните учебную группу");

        assertThatThrownBy(() -> registrationService.register(
                user, new RegisterRequest(email, "Али Касымов", "непонятно123")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("формате AITU");

        RegistrationView reg = registrationService.register(
                user, new RegisterRequest(email, "Али Касымов", "se 2301"));
        assertThat(reg.studentGroup()).isEqualTo("SE-2301");
        assertThat(reg.qrToken()).startsWith("WB-");
        assertThat(reg.qrImageDataUrl()).startsWith("data:image/png;base64,");
        assertThat(reg.checkedIn()).isFalse();

        // 1 TG account = 1 registration
        assertThatThrownBy(() -> registrationService.register(
                user, new RegisterRequest("254299@astanait.edu.kz", "Другой", "SE-2302")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("1 Telegram-аккаунт");

        // Banned student blocked
        BannedStudent ban = new BannedStudent();
        ban.setEmail("250001@astanait.edu.kz");
        ban.setReason("Нарушение правил мероприятия");
        bannedRepo.save(ban);

        TelegramUser bannedUser = new TelegramUser(20002L, "bad_user", "Bad", "User");
        assertThatThrownBy(() -> emailService.sendCode(bannedUser, "250001@astanait.edu.kz"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("ограничена");
    }

    @Test
    void hourlyLimitDoesNotBanNormalUserButMultiEmailSpamAutoBans() {
        // Обычный студент 3 раза отправляет код на свою почту (или с 1 опечаткой) — на 4-й раз только лимит 429, без бана
        TelegramUser normal = new TelegramUser(30003L, "normal_user", "Normal", "Student");
        emailService.sendCode(normal, "251001@astanait.edu.kz");
        emailService.sendCode(normal, "251002@astanait.edu.kz"); // 1 опечатка — не банит
        emailService.sendCode(normal, "251002@astanait.edu.kz"); // повтор на ту же почту

        assertThatThrownBy(() -> emailService.sendCode(normal, "251002@astanait.edu.kz"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("лимит отправки писем");
        assertThat(bannedRepo.existsByTelegramId(normal.id())).isFalse();

        // Спамер пытается подтвердить 4 разные почты — на 4-й уходит в автобан с причиной "Спам"
        TelegramUser spammer = new TelegramUser(40004L, "spam_user", "Spam", "Bot");
        emailService.sendCode(spammer, "252001@astanait.edu.kz");
        emailService.sendCode(spammer, "252002@astanait.edu.kz");
        emailService.sendCode(spammer, "252003@astanait.edu.kz");

        assertThatThrownBy(() -> emailService.sendCode(spammer, "252004@astanait.edu.kz"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Спам");
        assertThat(bannedRepo.existsByTelegramId(spammer.id())).isTrue();
    }
}
