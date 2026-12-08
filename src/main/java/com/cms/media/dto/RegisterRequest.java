package com.cms.media.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;

public record RegisterRequest(
        @NotBlank @Pattern(regexp = "[a-zA-Z0-9_]{3,30}") String username,
        @NotBlank @Size(min = 8, max = 72) String password) {
}
