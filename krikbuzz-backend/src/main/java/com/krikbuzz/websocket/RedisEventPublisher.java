package com.krikbuzz.websocket;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;

@Service
public class RedisEventPublisher {

    public static final String CHANNEL = "krikbuzz:match-events";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisEventPublisher(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(String matchKey, String eventType, Long seq, Object event) {
        try {
            String payloadJson = objectMapper.writeValueAsString(event);
            RedisMatchEnvelope envelope = new RedisMatchEnvelope(matchKey, eventType, seq, payloadJson);
            redisTemplate.convertAndSend(CHANNEL, objectMapper.writeValueAsString(envelope));
        } catch (Exception e) {
            throw new RuntimeException("Failed to publish event to Redis", e);
        }
    }
}