package exam_portal.exam_portal.security;

import exam_portal.exam_portal.exception.InvalidExamException;
import java.nio.charset.StandardCharsets;

public final class PasswordPolicy {
    private PasswordPolicy() {}

    public static void validate(String password) {
        if (password == null || password.isBlank() || password.length() < 12
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidExamException("Password must have at least 12 characters and at most 72 UTF-8 bytes");
        }
    }
}
