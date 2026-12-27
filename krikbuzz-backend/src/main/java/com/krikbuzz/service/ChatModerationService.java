package com.krikbuzz.service;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ChatModerationService {

    private static final Logger logger = LoggerFactory.getLogger(ChatModerationService.class);

    private static final List<String> FALLBACK_BLOCKED_TERMS = List.of(
            "idiot", "stupid", "moron", "kill", "hate", "trash", "abuse"
    );

    private final RestClient restClient;
    private final String apiKey;
    private final String model;

    public ChatModerationService(
            @Value("${gemini.api.key:}") String apiKey,
            @Value("${gemini.api.model:gemini-3.5-flash-lite}") String model) {
        this.restClient = RestClient.create();
        this.apiKey = apiKey;
        this.model = model;
    }

    public void assertSafe(String text) {
        boolean abusive = (apiKey != null && !apiKey.isBlank())
                ? isAbusiveWithGemini(text)
                : isAbusiveFallback(text);

        if (abusive) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    "Message blocked by AI moderation for abusive or inappropriate content");
        }
    }

    private boolean isAbusiveWithGemini(String text) {
        try {
            String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + model + ":generateContent?key=" + apiKey;

            String prompt = """
                    You are a strict chat moderator for a live cricket fan chat.
                    Respond with ONLY one word: BLOCK if the message contains abuse, slurs, harassment, threats, hate speech, or profanity; otherwise respond with ALLOW.
                    Normal cricket banter (e.g., "what a six!", "terrible shot", "bowler is on fire") is ALLOW.
                    Message: "%s"
                    """.formatted(text.replace("\"", "'"));

            Map<String, Object> body = Map.of(
                    "contents", List.of(
                            Map.of("parts", List.of(Map.of("text", prompt)))
                    )
            );

            GeminiResponse response = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(GeminiResponse.class);

            if (response == null || response.candidates() == null || response.candidates().isEmpty()) {
                return isAbusiveFallback(text);
            }

            var content = response.candidates().get(0).content();
            if (content == null || content.parts() == null || content.parts().isEmpty()) {
                return isAbusiveFallback(text);
            }

            String verdict = content.parts().get(0).text();
            return verdict != null && verdict.trim().toUpperCase().startsWith("BLOCK");
        } catch (Exception e) {
            logger.warn("Gemini moderation call failed, falling back to local filter: {}", e.getMessage());
            return isAbusiveFallback(text);
        }
    }

    private boolean isAbusiveFallback(String text) {
        String lower = text.toLowerCase();
        return FALLBACK_BLOCKED_TERMS.stream().anyMatch(lower::contains);
    }

    private record GeminiResponse(List<Candidate> candidates) {}
    private record Candidate(Content content) {}
    private record Content(List<Part> parts) {}
    private record Part(String text) {}
}