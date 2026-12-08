package kz.aitusa.winterball.config;

import kz.aitusa.winterball.security.TelegramAuthInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final TelegramAuthInterceptor telegramAuthInterceptor;

    public WebConfig(TelegramAuthInterceptor telegramAuthInterceptor) {
        this.telegramAuthInterceptor = telegramAuthInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(telegramAuthInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/public/**", "/api/scanner/**");
    }
}
