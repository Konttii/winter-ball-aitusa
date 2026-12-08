package kz.aitusa.winterball.controller;

import jakarta.servlet.http.HttpServletRequest;
import kz.aitusa.winterball.config.AppProperties;
import kz.aitusa.winterball.repository.RegistrationRepository;
import kz.aitusa.winterball.security.TelegramAuthInterceptor;
import kz.aitusa.winterball.security.TelegramUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class SystemController {

    private final AppProperties props;
    private final RegistrationRepository registrationRepo;

    public SystemController(AppProperties props, RegistrationRepository registrationRepo) {
        this.props = props;
        this.registrationRepo = registrationRepo;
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

    @GetMapping("/me/ping")
    public TelegramUser me(HttpServletRequest request) {
        return (TelegramUser) request.getAttribute(TelegramAuthInterceptor.TG_USER_ATTR);
    }
}
