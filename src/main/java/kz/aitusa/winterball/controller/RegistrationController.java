package kz.aitusa.winterball.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import kz.aitusa.winterball.dto.RegistrationDtos.MeStatusResponse;
import kz.aitusa.winterball.dto.RegistrationDtos.RegisterRequest;
import kz.aitusa.winterball.dto.RegistrationDtos.RegistrationView;
import kz.aitusa.winterball.security.TelegramAuthInterceptor;
import kz.aitusa.winterball.security.TelegramUser;
import kz.aitusa.winterball.service.RegistrationService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/registrations")
public class RegistrationController {

    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @GetMapping("/me")
    public MeStatusResponse me(HttpServletRequest request) {
        TelegramUser user = (TelegramUser) request.getAttribute(TelegramAuthInterceptor.TG_USER_ATTR);
        return registrationService.getStatus(user);
    }

    @PostMapping
    public RegistrationView register(HttpServletRequest request,
                                     @Valid @RequestBody RegisterRequest body) {
        TelegramUser user = (TelegramUser) request.getAttribute(TelegramAuthInterceptor.TG_USER_ATTR);
        return registrationService.register(user, body);
    }

    @GetMapping(value = "/me/qr.png", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> myQr(HttpServletRequest request) {
        TelegramUser user = (TelegramUser) request.getAttribute(TelegramAuthInterceptor.TG_USER_ATTR);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .body(registrationService.getMyQrPng(user));
    }

    @PostMapping("/me/send-qr")
    public java.util.Map<String, Boolean> sendQrToChat(HttpServletRequest request) {
        TelegramUser user = (TelegramUser) request.getAttribute(TelegramAuthInterceptor.TG_USER_ATTR);
        registrationService.sendMyQrToTelegram(user);
        return java.util.Map.of("sent", true);
    }
}
