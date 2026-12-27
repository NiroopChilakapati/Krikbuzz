package com.krikbuzz.websocket;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.krikbuzz.dto.BallResponse;
import com.krikbuzz.dto.ChatMessageResponse;
import com.krikbuzz.service.MatchService;

import tools.jackson.databind.ObjectMapper;

@Component
public class MatchWebSocketHandler extends TextWebSocketHandler {

    private static final String MATCH_KEY = "matchKey";
    private static final String LAST_SEQUENCE = "lastSequence";

    private final MatchService matchService;
    private final ObjectMapper objectMapper;
    private final RedisEventPublisher redisEventPublisher;

    private final Map<String, Set<WebSocketSession>> sessions =
            new ConcurrentHashMap<>();

    public MatchWebSocketHandler(
            MatchService matchService,
            ObjectMapper objectMapper,
            RedisEventPublisher redisEventPublisher) {
        this.matchService = matchService;
        this.objectMapper = objectMapper;
        this.redisEventPublisher = redisEventPublisher;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session)
            throws Exception {

        Map<String, String> parameters = getQueryParameters(session);

        String matchKey = parameters.get("matchId");

        if (matchKey == null || matchKey.isBlank()) {
            session.close(CloseStatus.BAD_DATA);
            return;
        }

        long since;

        try {
            since = Long.parseLong(parameters.getOrDefault("since", "0"));

            if (since < 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException exception) {
            session.close(CloseStatus.BAD_DATA);
            return;
        }

        session.getAttributes().put(MATCH_KEY, matchKey);
        session.getAttributes().put(LAST_SEQUENCE, since);

        sessions.computeIfAbsent(
                matchKey,
                key -> ConcurrentHashMap.newKeySet());

        synchronized (session) {
            sessions.get(matchKey).add(session);

            try {
                for (BallResponse ball :
                        matchService.getBallsSince(matchKey, since)) {
                    sendBall(session, ball);
                }
            } catch (Exception exception) {
                removeSession(session, matchKey);
                session.close(CloseStatus.SERVER_ERROR);
            }
        }
    }

    public void broadcast(String matchKey, BallResponse ball) {
        redisEventPublisher.publish(
                matchKey,
                "ball",
                ball.seq(),
                BallEvent.from(ball));
    }

    public void broadcastChat(String matchKey, ChatMessageResponse chat) {
        redisEventPublisher.publish(
                matchKey,
                "chat",
                null,
                ChatEvent.of(chat));
    }

    public void broadcastCommentary(String matchKey, Long seq, String commentary) {
        redisEventPublisher.publish(
                matchKey,
                "commentary",
                seq,
                CommentaryEvent.of(seq, commentary));
    }
    public void broadcastInningsSummary(
            String matchKey,
            Integer inningsNumber,
            String headline,
            java.util.List<String> highlights) {
        redisEventPublisher.publish(
                matchKey,
                "innings_summary",
                null,
                InningsSummaryEvent.of(inningsNumber, headline, highlights));
    }

    public void deliverLocal(
            String matchKey,
            String eventType,
            Long seq,
            String json) throws Exception {

        Set<WebSocketSession> matchSessions = sessions.get(matchKey);

        if (matchSessions == null || matchSessions.isEmpty()) {
            return;
        }

        for (WebSocketSession session : matchSessions) {
            synchronized (session) {
                if (!session.isOpen()) {
                    removeSession(session, matchKey);
                    continue;
                }

                if ("ball".equals(eventType) && seq != null) {
                    Long lastSequence = (Long) session.getAttributes()
                            .getOrDefault(LAST_SEQUENCE, 0L);

                    if (seq <= lastSequence) {
                        continue;
                    }

                    session.sendMessage(new TextMessage(json));

                    session.getAttributes().put(
                            LAST_SEQUENCE,
                            seq);
                } else {
                    session.sendMessage(new TextMessage(json));
                }
            }
        }
    }

    private void sendBall(
            WebSocketSession session,
            BallResponse ball) throws Exception {

        Long lastSequence = (Long) session.getAttributes()
                .getOrDefault(LAST_SEQUENCE, 0L);

        if (ball.seq() <= lastSequence) {
            return;
        }

        String json = objectMapper.writeValueAsString(
                BallEvent.from(ball));

        session.sendMessage(new TextMessage(json));

        session.getAttributes().put(
                LAST_SEQUENCE,
                ball.seq());
    }

    private Map<String, String> getQueryParameters(
            WebSocketSession session) {

        Map<String, String> parameters = new ConcurrentHashMap<>();

        if (session.getUri() == null
                || session.getUri().getQuery() == null) {
            return parameters;
        }

        for (String pair : session.getUri().getQuery().split("&")) {
            String[] parts = pair.split("=", 2);

            String key = URLDecoder.decode(
                    parts[0],
                    StandardCharsets.UTF_8);

            String value = parts.length > 1
                    ? URLDecoder.decode(
                            parts[1],
                            StandardCharsets.UTF_8)
                    : "";

            parameters.put(key, value);
        }

        return parameters;
    }

    @Override
    public void afterConnectionClosed(
            WebSocketSession session,
            CloseStatus status) {
        Object matchKey = session.getAttributes().get(MATCH_KEY);

        if (matchKey != null) {
            removeSession(session, matchKey.toString());
        }
    }

    @Override
    public void handleTransportError(
            WebSocketSession session,
            Throwable exception) throws Exception {

        Object matchKey = session.getAttributes().get(MATCH_KEY);

        if (matchKey != null) {
            removeSession(session, matchKey.toString());
        }

        if (session.isOpen()) {
            session.close(CloseStatus.SERVER_ERROR);
        }
    }

    private void removeSession(
            WebSocketSession session,
            String matchKey) {

        Set<WebSocketSession> matchSessions = sessions.get(matchKey);

        if (matchSessions != null) {
            matchSessions.remove(session);

            if (matchSessions.isEmpty()) {
                sessions.remove(matchKey, matchSessions);
            }
        }
    }
}