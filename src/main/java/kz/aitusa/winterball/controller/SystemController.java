package kz.aitusa.winterball.controller;

import jakarta.servlet.http.HttpServletRequest;
import kz.aitusa.winterball.config.AppProperties;
import kz.aitusa.winterball.exception.ApiException;
import kz.aitusa.winterball.model.Registration;
import kz.aitusa.winterball.repository.RegistrationRepository;
import kz.aitusa.winterball.security.TelegramAuthInterceptor;
import kz.aitusa.winterball.security.TelegramUser;
import kz.aitusa.winterball.service.QrCodeService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class SystemController {

    private final AppProperties props;
    private final RegistrationRepository registrationRepo;
    private final QrCodeService qrCodeService;

    public SystemController(AppProperties props,
                            RegistrationRepository registrationRepo,
                            QrCodeService qrCodeService) {
        this.props = props;
        this.registrationRepo = registrationRepo;
        this.qrCodeService = qrCodeService;
    }

    @GetMapping("/public/config")
    public Map<String, Object> publicConfig() {
        long registered = registrationRepo.count();
        int max = props.event().maxRegistrations();
        boolean limited = props.event().hasLimit();
        long spotsLeft = limited ? Math.max(0L, max - registered) : -1L;

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("event", "Winter Ball — AITUSA");
        result.put("supportTelegram", props.supportTelegram());
        result.put("emailPattern", "^\\d{6}@astanait\\.edu\\.kz$");
        result.put("maxRegistrations", max);
        result.put("registeredCount", registered);
        result.put("spotsLeft", spotsLeft);
        result.put("registrationFull", limited && spotsLeft == 0L);
        return result;
    }

    @GetMapping(value = "/public/qr/{qrToken}.png", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> downloadQr(@PathVariable String qrToken) {
        Registration reg = registrationRepo.findByQrToken(qrToken.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QR_NOT_FOUND", "QR-код не найден."));

        byte[] png = qrCodeService.generatePng(reg.getQrToken(), 512);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_PNG);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("winter-ball-" + reg.getQrToken() + ".png")
                .build());
        return ResponseEntity.ok().headers(headers).body(png);
    }

    @GetMapping("/me/ping")
    public TelegramUser me(HttpServletRequest request) {
        return (TelegramUser) request.getAttribute(TelegramAuthInterceptor.TG_USER_ATTR);
    }
}
