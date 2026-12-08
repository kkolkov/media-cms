package com.cms.media.dto;

import com.cms.media.entity.ContentType;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;

public record ContentRequest(
        @NotNull ContentType type,
        @NotBlank @Size(max = 255) String title,
        String text,
        @Size(max = 255) String author,
        LocalDate publicationDate,
        @Size(max = 255) String url,
        @Positive Integer duration,
        List<@NotBlank @Size(max = 255) String> episodes) {
}
