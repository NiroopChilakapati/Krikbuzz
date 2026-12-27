package com.krikbuzz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AskMatchRequest(
        @NotBlank(message = "Question cannot be empty")
        @Size(max = 300, message = "Question cannot exceed 300 characters")
        String question
) {}