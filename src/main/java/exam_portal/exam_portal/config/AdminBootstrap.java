package exam_portal.exam_portal.config;

import exam_portal.exam_portal.entity.Role;
import exam_portal.exam_portal.entity.User;
import exam_portal.exam_portal.repository.UserRepository;
import exam_portal.exam_portal.security.PasswordPolicy;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.bootstrap-admin.enabled", havingValue = "true")
public class AdminBootstrap implements ApplicationRunner {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final Validator validator;

    @Value("${app.bootstrap-admin.email}")
    private String email;
    @Value("${app.bootstrap-admin.password}")
    private String password;

    private record AdminEmail(@NotBlank @Email String value) {}

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.existsByRole(Role.ROLE_ADMIN)) return;
        email = email.strip().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !validator.validate(new AdminEmail(email)).isEmpty()) {
            throw new IllegalStateException("A valid BOOTSTRAP_ADMIN_EMAIL is required");
        }
        PasswordPolicy.validate(password);
        if (users.existsByEmail(email)) {
            throw new IllegalStateException("Bootstrap email belongs to an existing account; no role was changed");
        }
        users.save(User.builder().name("Administrator").email(email)
                .password(encoder.encode(password)).role(Role.ROLE_ADMIN).build());
    }
}
