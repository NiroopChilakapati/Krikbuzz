package com.krikbuzz.service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import com.krikbuzz.dto.AskMatchResponse;
import com.krikbuzz.dto.BallResponse;
import com.krikbuzz.entity.Ball;
import com.krikbuzz.entity.Match;
import com.krikbuzz.repository.BallRepository;
import com.krikbuzz.repository.MatchRepository;
import com.krikbuzz.websocket.MatchWebSocketHandler;

@Service
public class AiMatchService {

    private static final Logger logger = LoggerFactory.getLogger(AiMatchService.class);

    private final MatchRepository matchRepository;
    private final BallRepository ballRepository;
    private final MatchWebSocketHandler webSocketHandler;
    private final RestClient restClient;
    private final String apiKey;
    private final String model;

    public AiMatchService(
            MatchRepository matchRepository,
            BallRepository ballRepository,
            MatchWebSocketHandler webSocketHandler,
            @Value("${gemini.api.key:}") String apiKey,
            @Value("${gemini.api.model:gemini-3.5-flash-lite}") String model) {
        this.matchRepository = matchRepository;
        this.ballRepository = ballRepository;
        this.webSocketHandler = webSocketHandler;
        this.restClient = RestClient.create();
        this.apiKey = apiKey;
        this.model = model;
    }

    @Async
    public void generateBallCommentaryAsync(String matchKey, BallResponse ball) {
        try {
            String commentary = buildAiBallCommentary(ball);
            if (commentary == null || commentary.isBlank()) {
                return;
            }

            Match match = matchRepository.findByMatchKey(matchKey).orElse(null);
            if (match == null) {
                return;
            }

            ballRepository.findByMatchIdAndSeq(match.getId(), ball.seq()).ifPresent(entity -> {
                entity.setCommentary(commentary);
                ballRepository.save(entity);
            });

            webSocketHandler.broadcastCommentary(matchKey, ball.seq(), commentary);
        } catch (Exception e) {
            logger.warn("Async AI commentary failed for match {} seq {}: {}",
                    matchKey, ball.seq(), e.getMessage());
        }
    }

    @Async
    public void generateInningsSummaryAsync(String matchKey, int inningsNumber) {
        try {
            Match match = matchRepository.findByMatchKey(matchKey).orElse(null);
            if (match == null) {
                return;
            }

            List<Ball> balls = ballRepository.findByMatchIdOrderBySeqAsc(match.getId());
            if (balls.isEmpty()) {
                return;
            }

            String statsContext = buildGroundedStatsContext(match, balls);
            String headline = "Innings " + inningsNumber + " Complete";
            List<String> highlights = buildInningsHighlights(statsContext, balls);

            webSocketHandler.broadcastInningsSummary(matchKey, inningsNumber, headline, highlights);
        } catch (Exception e) {
            logger.warn("Failed to generate innings summary for match {}: {}", matchKey, e.getMessage());
        }
    }

    private List<String> buildInningsHighlights(String statsContext, List<Ball> balls) {
        if (apiKey != null && !apiKey.isBlank()) {
            String prompt = """
                    Using ONLY the verified cricket innings data below, write exactly 3 short, punchy innings highlights (one per line, no numbering or bullet symbols).
                    Never invent any stat or player not in the data.

                    VERIFIED DATA:
                    %s
                    """.formatted(statsContext);

            String response = callGemini(prompt);
            if (response != null && !response.isBlank()) {
                List<String> lines = response.lines()
                        .map(String::trim)
                        .map(line -> line.replaceFirst("^[-*•0-9.]+\\s*", ""))
                        .filter(line -> !line.isBlank())
                        .limit(3)
                        .toList();
                if (lines.size() == 3) {
                    return lines;
                }
            }
        }

        // Deterministic fallback from stored balls
        int totalRuns = balls.stream().mapToInt(Ball::getTotalRuns).sum();
        long wickets = balls.stream().filter(b -> Boolean.TRUE.equals(b.getWicket())).count();
        long boundaries = balls.stream().filter(b -> b.getRunsOffBat() == 4 || b.getRunsOffBat() == 6).count();

        return List.of(
                "Innings finished at " + totalRuns + "/" + wickets + ".",
                "Batters struck " + boundaries + " boundaries across the innings.",
                "Total deliveries bowled: " + balls.size() + "."
        );
    }
    
    public AskMatchResponse askTheMatch(String matchKey, String question) {
        Match match = matchRepository.findByMatchKey(matchKey)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));

        List<Ball> balls = ballRepository.findByMatchIdOrderBySeqAsc(match.getId());
        if (balls.isEmpty()) {
            return new AskMatchResponse("No deliveries have been bowled in this match yet, so I cannot answer that from match data.");
        }

        String statsContext = buildGroundedStatsContext(match, balls);

        if (apiKey == null || apiKey.isBlank()) {
            return new AskMatchResponse(
                    "Gemini API key is not configured. Here is the current match summary from stored data:\n" + statsContext);
        }

        String prompt = """
                You are Krikbuzz Live's match analyst. Answer the fan's question using ONLY the verified match data below.
                STRICT RULES:
                1. Never invent, estimate, or assume any number, player, or event not present in the data.
                2. If the data does not contain enough information to answer the question (e.g., weather, toss, pitch report, players not listed, future predictions), reply: "I can only answer based on the recorded match data, and that information is not available."
                3. Keep the answer concise (1-3 sentences).

                VERIFIED MATCH DATA:
                %s

                FAN QUESTION: %s
                """.formatted(statsContext, question.trim());

        String answer = callGemini(prompt);
        if (answer == null || answer.isBlank()) {
            return new AskMatchResponse("I could not generate an answer right now. Please try again.");
        }
        return new AskMatchResponse(answer.trim());
    }

    private String buildAiBallCommentary(BallResponse ball) {
        if (apiKey == null || apiKey.isBlank()) {
            return fallbackCommentary(ball);
        }

        String prompt = """
                Write ONE exciting, natural cricket commentary sentence (max 20 words) using ONLY these facts. Do not invent fielders, shot types not implied, or extra stats.
                Over: %d.%d | Bowler: %s | Batter: %s | Runs off bat: %d | Extras: %d | Legal: %s | Wicket: %s | Wicket type: %s
                """.formatted(
                ball.overNumber(),
                ball.ballNumber(),
                ball.bowler(),
                ball.batter(),
                ball.runsOffBat(),
                ball.extras(),
                ball.legalDelivery(),
                ball.wicket(),
                ball.wicketType() == null ? "none" : ball.wicketType()
        );

        String result = callGemini(prompt);
        return (result == null || result.isBlank()) ? fallbackCommentary(ball) : result.trim();
    }

    private String fallbackCommentary(BallResponse ball) {
        if (Boolean.TRUE.equals(ball.wicket())) {
            return ball.bowler() + " strikes! " + ball.batter() + " is out (" + ball.wicketType() + ").";
        }
        if (!Boolean.TRUE.equals(ball.legalDelivery())) {
            return "Extra delivery from " + ball.bowler() + ", " + ball.extras() + " run(s) added.";
        }
        if (ball.runsOffBat() == 6) {
            return "MASSIVE SIX! " + ball.batter() + " sends " + ball.bowler() + " into the stands!";
        }
        if (ball.runsOffBat() == 4) {
            return "FOUR! " + ball.batter() + " finds the boundary off " + ball.bowler() + ".";
        }
        return ball.batter() + " takes " + ball.runsOffBat() + " run(s) off " + ball.bowler() + ".";
    }

    private String buildGroundedStatsContext(Match match, List<Ball> balls) {
        int totalRuns = 0;
        int totalWickets = 0;
        int legalBalls = 0;

        Map<String, int[]> batterStats = new HashMap<>(); // [runs, ballsFaced, fours, sixes]
        Map<String, int[]> bowlerStats = new HashMap<>(); // [runsConceded, legalBalls, wickets]

        for (Ball b : balls) {
            totalRuns += b.getTotalRuns();
            if (Boolean.TRUE.equals(b.getWicket())) {
                totalWickets++;
            }
            if (Boolean.TRUE.equals(b.getLegalDelivery())) {
                legalBalls++;
            }

            if (b.getBatter() != null) {
                int[] bs = batterStats.computeIfAbsent(b.getBatter(), k -> new int[4]);
                bs[0] += b.getRunsOffBat();
                if (Boolean.TRUE.equals(b.getLegalDelivery())) {
                    bs[1]++;
                }
                if (b.getRunsOffBat() == 4) bs[2]++;
                if (b.getRunsOffBat() == 6) bs[3]++;
            }

            if (b.getBowler() != null) {
                int[] bw = bowlerStats.computeIfAbsent(b.getBowler(), k -> new int[3]);
                bw[0] += b.getTotalRuns();
                if (Boolean.TRUE.equals(b.getLegalDelivery())) {
                    bw[1]++;
                }
                if (Boolean.TRUE.equals(b.getWicket())) {
                    bw[2]++;
                }
            }
        }

        String overs = (legalBalls / 6) + "." + (legalBalls % 6);
        double runRate = legalBalls == 0 ? 0.0 : (totalRuns * 6.0) / legalBalls;

        StringBuilder sb = new StringBuilder();
        sb.append("Match: ").append(match.getTeamA()).append(" vs ").append(match.getTeamB()).append("\n");
        sb.append("Venue: ").append(match.getVenue()).append("\n");
        sb.append("Score: ").append(totalRuns).append("/").append(totalWickets)
          .append(" in ").append(overs).append(" overs (Run Rate: ")
          .append(String.format("%.2f", runRate)).append(")\n");

        sb.append("Batters:\n");
        batterStats.entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<String, int[]> e) -> e.getValue()[0]).reversed())
                .forEach(e -> sb.append(" - ").append(e.getKey())
                        .append(": ").append(e.getValue()[0]).append(" runs (")
                        .append(e.getValue()[1]).append(" balls, ")
                        .append(e.getValue()[2]).append(" fours, ")
                        .append(e.getValue()[3]).append(" sixes)\n"));

        sb.append("Bowlers:\n");
        bowlerStats.entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<String, int[]> e) -> e.getValue()[2]).reversed())
                .forEach(e -> {
                    int lb = e.getValue()[1];
                    String bOvers = (lb / 6) + "." + (lb % 6);
                    sb.append(" - ").append(e.getKey())
                      .append(": ").append(e.getValue()[2]).append(" wickets, ")
                      .append(e.getValue()[0]).append(" runs in ").append(bOvers).append(" overs\n");
                });

        return sb.toString();
    }

    private String callGemini(String prompt) {
        try {
            String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + model + ":generateContent?key=" + apiKey;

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
                return null;
            }
            var content = response.candidates().get(0).content();
            if (content == null || content.parts() == null || content.parts().isEmpty()) {
                return null;
            }
            return content.parts().get(0).text();
        } catch (Exception e) {
            logger.warn("Gemini API call failed: {}", e.getMessage());
            return null;
        }
    }

    private record GeminiResponse(List<Candidate> candidates) {}
    private record Candidate(Content content) {}
    private record Content(List<Part> parts) {}
    private record Part(String text) {}
}