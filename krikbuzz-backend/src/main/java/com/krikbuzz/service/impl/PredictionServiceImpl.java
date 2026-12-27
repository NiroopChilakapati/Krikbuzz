package com.krikbuzz.service.impl;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.krikbuzz.dto.LeaderboardEntryResponse;
import com.krikbuzz.dto.PredictionRequest;
import com.krikbuzz.dto.PredictionResponse;
import com.krikbuzz.entity.Ball;
import com.krikbuzz.entity.Match;
import com.krikbuzz.entity.Prediction;
import com.krikbuzz.entity.User;
import com.krikbuzz.enums.PredictionBucket;
import com.krikbuzz.repository.BallRepository;
import com.krikbuzz.repository.MatchRepository;
import com.krikbuzz.repository.PredictionRepository;
import com.krikbuzz.repository.UserRepository;
import com.krikbuzz.service.PredictionService;

@Service
public class PredictionServiceImpl implements PredictionService {

    private static final Logger logger = LoggerFactory.getLogger(PredictionServiceImpl.class);

    private final PredictionRepository predictionRepository;
    private final MatchRepository matchRepository;
    private final UserRepository userRepository;
    private final BallRepository ballRepository;

    public PredictionServiceImpl(
            PredictionRepository predictionRepository,
            MatchRepository matchRepository,
            UserRepository userRepository,
            BallRepository ballRepository) {
        this.predictionRepository = predictionRepository;
        this.matchRepository = matchRepository;
        this.userRepository = userRepository;
        this.ballRepository = ballRepository;
    }

    @Override
    @Transactional
    public PredictionResponse submitPrediction(String matchKey, String userEmail, PredictionRequest request) {
        Match match = matchRepository.findByMatchKey(matchKey)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        PredictionBucket bucket = PredictionBucket.fromLabel(request.bucket());

        // Lock rule: once any ball is bowled in the target over, predictions are locked
        boolean overStarted = ballRepository.existsByMatchIdAndInningsInningsNumberAndOverNumber(
                match.getId(), request.innings(), request.over());

        if (overStarted) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Predictions are locked because over " + request.over() + " has already started");
        }

        // Duplicate rule: one prediction per fan per over
        boolean alreadyPredicted = predictionRepository.existsByMatchIdAndUserIdAndInningsNumberAndOverNumber(
                match.getId(), user.getId(), request.innings(), request.over());

        if (alreadyPredicted) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "You have already submitted a prediction for over " + request.over());
        }

        Prediction prediction = new Prediction();
        prediction.setMatch(match);
        prediction.setUser(user);
        prediction.setInningsNumber(request.innings());
        prediction.setOverNumber(request.over());
        prediction.setBucket(bucket);

        Prediction saved = predictionRepository.save(prediction);

        return new PredictionResponse(
                saved.getId(),
                match.getMatchKey(),
                saved.getInningsNumber(),
                saved.getOverNumber(),
                saved.getBucket().getLabel(),
                saved.getPointsAwarded(),
                saved.getScored()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeaderboardEntryResponse> getLeaderboard(String matchKey) {
        Match match = matchRepository.findByMatchKey(matchKey)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));

        return predictionRepository.findLeaderboardByMatchId(match.getId());
    }

    @Override
    @Transactional
    public void scoreOverIfCompleted(String matchKey, Integer inningsNumber, Integer overNumber) {
        Match match = matchRepository.findByMatchKey(matchKey).orElse(null);
        if (match == null) {
            return;
        }

        List<Ball> ballsInOver = ballRepository.findByMatchIdAndInningsInningsNumberAndOverNumber(
                match.getId(), inningsNumber, overNumber);

        long legalBalls = ballsInOver.stream()
                .filter(b -> Boolean.TRUE.equals(b.getLegalDelivery()))
                .count();

        // Only score once all 6 legal deliveries of the over are bowled
        if (legalBalls < 6) {
            return;
        }

        int totalRunsInOver = ballsInOver.stream()
                .mapToInt(Ball::getTotalRuns)
                .sum();

        PredictionBucket actualBucket = PredictionBucket.fromRuns(totalRunsInOver);

        List<Prediction> pending = predictionRepository
                .findByMatchIdAndInningsNumberAndOverNumberAndScoredFalse(
                        match.getId(), inningsNumber, overNumber);

        if (pending.isEmpty()) {
            return;
        }

        for (Prediction prediction : pending) {
            int points = prediction.getBucket().scoreAgainst(actualBucket);
            prediction.setPointsAwarded(points);
            prediction.setScored(true);
        }

        predictionRepository.saveAll(pending);
        logger.info("Scored {} predictions for match {} innings {} over {} (runs={}, bucket={})",
                pending.size(), matchKey, inningsNumber, overNumber, totalRunsInOver, actualBucket.getLabel());
    }
}