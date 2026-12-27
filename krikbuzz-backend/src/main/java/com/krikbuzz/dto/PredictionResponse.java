package com.krikbuzz.dto;

public record PredictionResponse(
        Long id,
        String matchKey,
        Integer innings,
        Integer over,
        String bucket,
        Integer pointsAwarded,
        Boolean scored
) {}