package exam_portal.exam_portal.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoginRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be a valid email address")
    @jakarta.validation.constraints.Size(max = 254)
    private String email;

    @NotBlank(message = "Password is required")
    @jakarta.validation.constraints.Size(max = 72)
    private String password;
}
