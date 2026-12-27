package com.krikbuzz.dto;

import java.time.LocalDateTime;

public record ChatMessageResponse(
        Long id,
        String matchKey,
        Long userId,
        String senderName,
        String text,
        LocalDateTime createdAt
) {}