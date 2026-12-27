package com.krikbuzz.websocket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

@Component
public class RedisEventSubscriber implements MessageListener {

    private static final Logger logger = LoggerFactory.getLogger(RedisEventSubscriber.class);

    private final ObjectMapper objectMapper;
    private final MatchWebSocketHandler webSocketHandler;

    public RedisEventSubscriber(ObjectMapper objectMapper, MatchWebSocketHandler webSocketHandler) {
        this.objectMapper = objectMapper;
        this.webSocketHandler = webSocketHandler;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            RedisMatchEnvelope envelope = objectMapper.readValue(message.getBody(), RedisMatchEnvelope.class);
            webSocketHandler.deliverLocal(
                    envelope.matchKey(),
                    envelope.eventType(),
                    envelope.seq(),
                    envelope.payloadJson()
            );
        } catch (Exception e) {
            logger.error("Failed to process Redis pub/sub message", e);
        }
    }
}