package com.krikbuzz.service.impl;

import java.util.Collections;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.krikbuzz.dto.ChatMessageRequest;
import com.krikbuzz.dto.ChatMessageResponse;
import com.krikbuzz.entity.ChatMessage;
import com.krikbuzz.entity.Match;
import com.krikbuzz.entity.User;
import com.krikbuzz.repository.ChatMessageRepository;
import com.krikbuzz.repository.MatchRepository;
import com.krikbuzz.repository.UserRepository;
import com.krikbuzz.service.ChatModerationService;
import com.krikbuzz.service.ChatRateLimiter;
import com.krikbuzz.service.ChatService;
import com.krikbuzz.websocket.MatchWebSocketHandler;

@Service
public class ChatServiceImpl implements ChatService {

    private static final Logger logger = LoggerFactory.getLogger(ChatServiceImpl.class);

    private final ChatMessageRepository chatMessageRepository;
    private final MatchRepository matchRepository;
    private final UserRepository userRepository;
    private final ChatRateLimiter rateLimiter;
    private final ChatModerationService moderationService;
    private final MatchWebSocketHandler webSocketHandler;

    public ChatServiceImpl(
            ChatMessageRepository chatMessageRepository,
            MatchRepository matchRepository,
            UserRepository userRepository,
            ChatRateLimiter rateLimiter,
            ChatModerationService moderationService,
            MatchWebSocketHandler webSocketHandler) {
        this.chatMessageRepository = chatMessageRepository;
        this.matchRepository = matchRepository;
        this.userRepository = userRepository;
        this.rateLimiter = rateLimiter;
        this.moderationService = moderationService;
        this.webSocketHandler = webSocketHandler;
    }

    @Override
    @Transactional
    public ChatMessageResponse postMessage(String matchKey, String userEmail, ChatMessageRequest request) {
        Match match = matchRepository.findByMatchKey(matchKey)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        // 1. Rate limit: 5 messages per 10 seconds -> 429
        rateLimiter.checkRateLimit(user.getId());

        // 2. AI Moderation -> 422 if abusive
        String cleanedText = request.text().trim();
        moderationService.assertSafe(cleanedText);

        // 3. Persist message
        ChatMessage message = new ChatMessage();
        message.setMatch(match);
        message.setUser(user);
        message.setText(cleanedText);

        ChatMessage saved = chatMessageRepository.save(message);

        ChatMessageResponse response = new ChatMessageResponse(
                saved.getId(),
                match.getMatchKey(),
                user.getId(),
                user.getName(),
                saved.getText(),
                saved.getCreatedAt()
        );

        // 4. Broadcast in real time to all connected fans of this match
        try {
            webSocketHandler.broadcastChat(matchKey, response);
        } catch (Exception e) {
            logger.error("Chat saved but WebSocket broadcast failed for match {}", matchKey, e);
        }

        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChatMessageResponse> getRecentMessages(String matchKey) {
        Match match = matchRepository.findByMatchKey(matchKey)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));

        List<ChatMessage> recent = chatMessageRepository.findTop50ByMatchIdOrderByCreatedAtDesc(match.getId());
        Collections.reverse(recent);

        return recent.stream()
                .map(m -> new ChatMessageResponse(
                        m.getId(),
                        match.getMatchKey(),
                        m.getUser().getId(),
                        m.getUser().getName(),
                        m.getText(),
                        m.getCreatedAt()))
                .toList();
    }
}