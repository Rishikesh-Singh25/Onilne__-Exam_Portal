package exam_portal.exam_portal.config;

import exam_portal.exam_portal.entity.Role;
import exam_portal.exam_portal.entity.User;
import exam_portal.exam_portal.repository.UserRepository;
import exam_portal.exam_portal.exception.InvalidExamException;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterAll;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminBootstrapTests {
    private static final jakarta.validation.ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    @AfterAll static void closeFactory() { FACTORY.close(); }
    @Test void createsFirstAdminOnlyFromExplicitCredentials() throws Exception {
        var users = mock(UserRepository.class);
        var encoder = mock(PasswordEncoder.class);
        when(encoder.encode("Bootstrap-password-123")).thenReturn("encoded-test-value");
        var bootstrap = bootstrap(users, encoder, "ADMIN@example.test", "Bootstrap-password-123");
        bootstrap.run(null);
        verify(users).save(argThat(user -> user.getRole() == Role.ROLE_ADMIN
                && user.getEmail().equals("admin@example.test") && user.getPassword().equals("encoded-test-value")));
    }

    @Test void doesNotResetAnExistingAdmin() throws Exception {
        var users = mock(UserRepository.class);
        when(users.existsByRole(Role.ROLE_ADMIN)).thenReturn(true);
        bootstrap(users, mock(PasswordEncoder.class), "", "").run(null);
        verify(users, never()).save(any(User.class));
    }

    @Test void neverPromotesAnExistingStudent() {
        var users = mock(UserRepository.class);
        when(users.existsByEmail("existing@example.test")).thenReturn(true);
        var bootstrap = bootstrap(users, mock(PasswordEncoder.class), "existing@example.test", "Bootstrap-password-123");
        assertThatThrownBy(() -> bootstrap.run(null)).isInstanceOf(IllegalStateException.class);
        verify(users, never()).save(any(User.class));
    }

    @Test void refusesInvalidBootstrapEmail() {
        var users = mock(UserRepository.class);
        var bootstrap = bootstrap(users, mock(PasswordEncoder.class), "not-an-email", "Bootstrap-password-123");
        assertThatThrownBy(() -> bootstrap.run(null)).isInstanceOf(IllegalStateException.class);
        verify(users, never()).save(any(User.class));
    }

    @Test void refusesMissingBootstrapPassword() {
        var users = mock(UserRepository.class);
        var bootstrap = bootstrap(users, mock(PasswordEncoder.class), "admin@example.test", "");
        assertThatThrownBy(() -> bootstrap.run(null)).isInstanceOf(InvalidExamException.class);
        verify(users, never()).save(any(User.class));
    }

    private AdminBootstrap bootstrap(UserRepository users, PasswordEncoder encoder, String email, String password) {
        var bootstrap = new AdminBootstrap(users, encoder, FACTORY.getValidator());
        ReflectionTestUtils.setField(bootstrap, "email", email);
        ReflectionTestUtils.setField(bootstrap, "password", password);
        return bootstrap;
    }
}
