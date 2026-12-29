package exam_portal.exam_portal.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import java.time.Instant;
import static org.assertj.core.api.Assertions.*;

class AuthRateLimitTests {
    @Test void limitsRequestsAndResetsAtWindowBoundary() {
        var filter = new AuthRateLimitFilter(2);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        assertThat(filter.allow("client", now)).isTrue();
        assertThat(filter.allow("client", now)).isTrue();
        assertThat(filter.allow("client", now)).isFalse();
        assertThat(filter.allow("different-client", now)).isTrue();
        assertThat(filter.allow("client", now.plusSeconds(60))).isTrue();
    }

    @Test void clientTrackingIsBoundedAndExpiredEntriesAreReclaimed() {
        var filter = new AuthRateLimitFilter(1);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        for (int i = 0; i < 10000; i++) assertThat(filter.allow("client-" + i, now)).isTrue();
        assertThat(filter.allow("new-client", now)).isFalse();
        assertThat(filter.allow("new-client", now.plusSeconds(60))).isTrue();
    }

    @Test void respondsWith429AndDoesNotTrustForwardedClientIp() throws Exception {
        var filter = new AuthRateLimitFilter(1);
        var request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setServletPath("/api/auth/login");
        request.setRemoteAddr("192.0.2.1");
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {});
        request.addHeader("X-Forwarded-For", "198.51.100.1");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> { throw new AssertionError("Must be limited"); });
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("60");
    }
}
