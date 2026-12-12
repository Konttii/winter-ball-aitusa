package kz.aitusa.winterball;

import kz.aitusa.winterball.dto.ScannerDtos.CheckInResponse;
import kz.aitusa.winterball.dto.ScannerDtos.ParticipantInfo;
import kz.aitusa.winterball.exception.ApiException;
import kz.aitusa.winterball.model.Registration;
import kz.aitusa.winterball.repository.RegistrationRepository;
import kz.aitusa.winterball.service.ScannerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class Stage3ScannerFlowTest {

    @Autowired
    ScannerService scannerService;

    @Autowired
    RegistrationRepository registrationRepo;

    @MockitoBean
    JavaMailSender mailSender;

    @Test
    void scannerTokenAuthAndCheckInFlow() {
        Registration reg = new Registration();
        reg.setTelegramId(99001L);
        reg.setTelegramUsername("dana_aitu");
        reg.setEmail("254321@astanait.edu.kz");
        reg.setFullName("Дана Серикова");
        reg.setStudentGroup("CS-2304");
        reg.setQrToken("WB-TESTSCANNER01");
        registrationRepo.save(reg);

        assertThatThrownBy(() -> scannerService.lookupByQr("wrong-token", "WB-TESTSCANNER01"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Неверный токен");

        ParticipantInfo info = scannerService.lookupByQr("test-scanner-token", "WB-TESTSCANNER01");
        assertThat(info.fullName()).isEqualTo("Дана Серикова");
        assertThat(info.studentGroup()).isEqualTo("CS-2304");
        assertThat(info.checkedIn()).isFalse();

        CheckInResponse first = scannerService.checkIn("test-scanner-token", "WB-TESTSCANNER01");
        assertThat(first.alreadyCheckedIn()).isFalse();
        assertThat(first.participant().checkedIn()).isTrue();
        assertThat(first.participant().checkedInAt()).isNotNull();

        CheckInResponse second = scannerService.checkIn("test-scanner-token", "WB-TESTSCANNER01");
        assertThat(second.alreadyCheckedIn()).isTrue();
    }
}
