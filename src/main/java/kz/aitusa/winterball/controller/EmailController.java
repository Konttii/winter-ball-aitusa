package kz.aitusa.winterball.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import kz.aitusa.winterball.dto.RegistrationDtos.SendCodeRequest;
import kz.aitusa.winterball.dto.RegistrationDtos.SendCodeResponse;
import kz.aitusa.winterball.dto.RegistrationDtos.VerifyCodeRequest;
import kz.aitusa.winterball.dto.RegistrationDtos.VerifyCodeResponse;
import kz.aitusa.winterball.security.TelegramAuthInterceptor;
import kz.aitusa.winterball.security.TelegramUser;
import kz.aitusa.winterball.service.EmailVerificationService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/email")
public class EmailController {

    private final EmailVerificationService emailService;

    public EmailController(EmailVerificationService emailService) {
        this.emailService = emailService;
    }

    @PostMapping("/send-code")
    public SendCodeResponse sendCode(HttpServletRequest request,
                                     @Valid @RequestBody SendCodeRequest body) {
        TelegramUser user = (TelegramUser) request.getAttribute(TelegramAuthInterceptor.TG_USER_ATTR);
        return emailService.sendCode(user, body.email());
    }

    @PostMapping("/verify-code")
    public VerifyCodeResponse verifyCode(HttpServletRequest request,
                                         @Valid @RequestBody VerifyCodeRequest body) {
        TelegramUser user = (TelegramUser) request.getAttribute(TelegramAuthInterceptor.TG_USER_ATTR);
        return emailService.verifyCode(user, body.email(), body.code());
    }
}
