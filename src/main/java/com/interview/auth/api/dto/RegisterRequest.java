package com.interview.auth.api.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class RegisterRequest {

    private String email;
    private String phone;

    @NotBlank(message = "Password is required")
    @Size(min = 8, message = "Password must be at least 8 characters")
    private String password;

    @AssertTrue(message = "Either email or phone must be provided")
    public boolean isIdentifierProvided() {
        return (email != null && !email.isBlank()) || (phone != null && !phone.isBlank());
    }
}
