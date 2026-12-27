package com.krikbuzz.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PredictionRequest(
        @NotNull @Min(1) Integer innings,
        @NotNull @Min(0) Integer over,
        @NotBlank String bucket
) {}