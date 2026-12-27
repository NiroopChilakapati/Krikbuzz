package com.krikbuzz.websocket;

public record RedisMatchEnvelope(
        String matchKey,
        String eventType,
        Long seq,
        String payloadJson
) {}