package exam_portal.exam_portal.security;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;

class JwtConfigurationTests {
    @Test void exampleSecretIsRejectedAtStartup() {
        var jwt = configured("CHANGE_ME_generate_a_random_secret_at_least_32_bytes", 3600000L);
        assertThatThrownBy(jwt::initialize).isInstanceOf(IllegalStateException.class);
    }

    @Test void invalidSessionLifetimeIsRejectedAtStartup() {
        var jwt = configured("test-only-value-never-use-in-production-0123456789", 0L);
        assertThatThrownBy(jwt::initialize).isInstanceOf(IllegalStateException.class);
    }

    @Test void validConfigurationIssuesAndReadsTokensUsingTheLibrary() {
        var jwt = configured("test-only-value-never-use-in-production-0123456789", 3600000L);
        jwt.initialize();
        String token = jwt.generateToken("student@example.test", "ROLE_STUDENT", 1L);
        assertThat(jwt.isTokenValid(token)).isTrue();
        assertThat(jwt.extractEmail(token)).isEqualTo("student@example.test");
        assertThat(jwt.extractRole(token)).isEqualTo("ROLE_STUDENT");
    }

    private JwtUtil configured(String secret, long expiration) {
        var jwt = new JwtUtil();
        ReflectionTestUtils.setField(jwt, "jwtSecret", secret);
        ReflectionTestUtils.setField(jwt, "jwtExpirationMs", expiration);
        return jwt;
    }
}
