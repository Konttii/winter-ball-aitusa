package kz.aitusa.winterball.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kz.aitusa.winterball.config.AppProperties;
import kz.aitusa.winterball.exception.GlobalExceptionHandler;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_SECONDS = 60L;

    private final AppProperties props;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, WindowCounter> buckets = new ConcurrentHashMap<>();
    private volatile long lastCleanupEpoch = 0L;

    public RateLimitFilter(AppProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        String method = request.getMethod();
        LimitTier tier = resolveTier(path, method);
        String ip = request.getRemoteAddr();
        String key = tier.name + ":" + ip;

        long now = Instant.now().getEpochSecond();
        maybeCleanup(now);

        WindowCounter counter = buckets.compute(key, (k, existing) -> {
            if (existing == null || now - existing.windowStart >= WINDOW_SECONDS) {
                return new WindowCounter(now);
            }
            return existing;
        });

        int count = counter.hits.incrementAndGet();
        if (count > tier.limit) {
            long retryAfter = Math.max(1L, WINDOW_SECONDS - (now - counter.windowStart));
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(retryAfter));
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            var body = new GlobalExceptionHandler.ErrorResponse(
                    "RATE_LIMITED",
                    "Слишком много запросов. Повторите через " + retryAfter + " сек.",
                    props.supportTelegram()
            );
            objectMapper.writeValue(response.getWriter(), body);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private LimitTier resolveTier(String path, String method) {
        AppProperties.RateLimit rl = props.rateLimit();
        if ("POST".equalsIgnoreCase(method) && path.startsWith("/api/email/send-code")) {
            return new LimitTier("email_send", rl.emailSendPerMinute());
        }
        if ("POST".equalsIgnoreCase(method) && path.startsWith("/api/registrations/me/send-qr")) {
            return new LimitTier("qr_send", rl.qrSendPerMinute());
        }
        if ("POST".equalsIgnoreCase(method) && (path.startsWith("/api/email/verify-code")
                || path.startsWith("/api/registrations"))) {
            return new LimitTier("auth", rl.authPerMinute());
        }
        return new LimitTier("general", rl.generalPerMinute());
    }

    private void maybeCleanup(long now) {
        if (buckets.size() > props.rateLimit().maxBuckets() || now - lastCleanupEpoch >= WINDOW_SECONDS) {
            lastCleanupEpoch = now;
            buckets.entrySet().removeIf(e -> now - e.getValue().windowStart >= WINDOW_SECONDS);
            if (buckets.size() > props.rateLimit().maxBuckets()) {
                buckets.clear();
            }
        }
    }

    private record LimitTier(String name, int limit) {}

    private static final class WindowCounter {
        final long windowStart;
        final AtomicInteger hits = new AtomicInteger(0);

        WindowCounter(long windowStart) {
            this.windowStart = windowStart;
        }
    }
}
