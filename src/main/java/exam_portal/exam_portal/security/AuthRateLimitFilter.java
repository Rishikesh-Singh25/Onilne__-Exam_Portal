package exam_portal.exam_portal.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {
    private record Window(Instant expires, int count) {}
    private final Map<String, Window> clients = new HashMap<>();
    private final int limit;

    public AuthRateLimitFilter(@Value("${app.auth.requests-per-minute:30}") int limit) {
        if (limit < 1) throw new IllegalArgumentException("Auth rate limit must be positive");
        this.limit = limit;
    }

    // Bounded per-instance protection. The trusted edge must also limit requests across replicas.
    synchronized boolean allow(String ip, Instant now) {
        Window window = clients.get(ip);
        if (window == null || !now.isBefore(window.expires())) {
            if (clients.size() >= 10000) {
                clients.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().expires()));
                if (!clients.containsKey(ip) && clients.size() >= 10000) return false;
            }
            clients.put(ip, new Window(now.plusSeconds(60), 1));
            return true;
        }
        if (window.count() >= limit) return false;
        clients.put(ip, new Window(window.expires(), window.count() + 1));
        return true;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod()) || !(request.getServletPath().equals("/api/auth/login")
                || request.getServletPath().equals("/api/auth/register"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if (allow(request.getRemoteAddr(), Instant.now())) {
            chain.doFilter(request, response);
        } else {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType("application/json");
            response.getWriter().write("{\"success\":false,\"message\":\"Too many authentication attempts. Try again in one minute.\",\"data\":null}");
        }
    }
}
