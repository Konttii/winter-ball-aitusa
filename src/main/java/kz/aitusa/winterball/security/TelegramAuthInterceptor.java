package kz.aitusa.winterball.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kz.aitusa.winterball.config.AppProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class TelegramAuthInterceptor implements HandlerInterceptor {

    public static final String TG_USER_ATTR = "telegramUser";
    public static final String INIT_DATA_HEADER = "X-Telegram-Init-Data";
    public static final String DEV_USER_ID_HEADER = "X-Dev-Telegram-Id";

    private final TelegramInitDataValidator validator;
    private final AppProperties props;

    public TelegramAuthInterceptor(TelegramInitDataValidator validator, AppProperties props) {
        this.validator = validator;
        this.props = props;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String initData = request.getHeader(INIT_DATA_HEADER);
        if ((initData == null || initData.isBlank()) && props.telegram().allowDevMode()) {
            String devId = request.getHeader(DEV_USER_ID_HEADER);
            if (devId != null && !devId.isBlank()) {
                long id = Long.parseLong(devId.trim());
                request.setAttribute(TG_USER_ATTR, new TelegramUser(id, "dev_user_" + id, "Dev", "User"));
                return true;
            }
        }

        TelegramUser user = validator.validateAndParse(initData);
        request.setAttribute(TG_USER_ATTR, user);
        return true;
    }
}
