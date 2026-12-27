package com.krikbuzz.service.impl;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.krikbuzz.dto.BallCreateRequest;
import com.krikbuzz.dto.BallResponse;
import com.krikbuzz.dto.SimulatorStatusResponse;
import com.krikbuzz.entity.Ball;
import com.krikbuzz.repository.BallRepository;
import com.krikbuzz.repository.ChatMessageRepository;
import com.krikbuzz.repository.InningsRepository;
import com.krikbuzz.repository.MatchRepository;
import com.krikbuzz.service.AiMatchService;
import com.krikbuzz.service.BallService;
import com.krikbuzz.service.MatchSimulatorService;
import com.krikbuzz.service.PredictionService;
import com.krikbuzz.websocket.MatchWebSocketHandler;

@Service
public class MatchSimulatorServiceImpl implements MatchSimulatorService {

    private static final Logger logger =
            LoggerFactory.getLogger(MatchSimulatorServiceImpl.class);

    private static final String DEMO_MATCH_KEY = "demo";
    private static final int MAX_LEGAL_BALLS = 120; // 20 overs per innings

    private static final List<String> IND_BATTERS = List.of(
            "Rohit Sharma", "Shubman Gill", "Virat Kohli", "Shreyas Iyer",
            "KL Rahul", "Hardik Pandya", "Ravindra Jadeja", "Axar Patel",
            "Kuldeep Yadav", "Jasprit Bumrah", "Mohammed Siraj"
    );

    private static final List<String> AUS_BOWLERS = List.of(
            "Pat Cummins", "Mitchell Starc", "Josh Hazlewood", "Adam Zampa", "Glenn Maxwell"
    );

    private static final List<String> AUS_BATTERS = List.of(
            "Travis Head", "Mitchell Marsh", "Steve Smith", "Marnus Labuschagne",
            "Josh Inglis", "Glenn Maxwell", "Marcus Stoinis", "Pat Cummins",
            "Mitchell Starc", "Adam Zampa", "Josh Hazlewood"
    );

    private static final List<String> IND_BOWLERS = List.of(
            "Jasprit Bumrah", "Mohammed Siraj", "Hardik Pandya", "Kuldeep Yadav", "Ravindra Jadeja"
    );

    private static class MatchState {
        int currentInnings = 1;
        int innings1Runs = 0;
        int innings2Runs = 0;
        int target = 0;

        int strikerIdx = 0;
        int nonStrikerIdx = 1;
        int nextBatterIdx = 2;
        int bowlerIdx = 0;
        int legalBallsInOver = 0;
        int totalLegalBalls = 0;

        boolean inningsJustEnded = false;
        int endedInningsNumber = 0;
        boolean matchEnded = false;

        List<String> currentBatters() {
            return currentInnings == 1 ? IND_BATTERS : AUS_BATTERS;
        }

        List<String> currentBowlers() {
            return currentInnings == 1 ? AUS_BOWLERS : IND_BOWLERS;
        }

        void swapStrike() {
            int temp = strikerIdx;
            strikerIdx = nonStrikerIdx;
            nonStrikerIdx = temp;
        }

        void startSecondInnings() {
            target = innings1Runs + 1;
            currentInnings = 2;
            strikerIdx = 0;
            nonStrikerIdx = 1;
            nextBatterIdx = 2;
            bowlerIdx = 0;
            legalBallsInOver = 0;
            totalLegalBalls = 0;
        }
    }

    private final BallService ballService;
    private final MatchWebSocketHandler webSocketHandler;
    private final PredictionService predictionService;
    private final AiMatchService aiMatchService;
    private final MatchRepository matchRepository;
    private final BallRepository ballRepository;
    private final InningsRepository inningsRepository;
    private final ChatMessageRepository chatMessageRepository;

    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor();

    private final ConcurrentHashMap<String, ScheduledFuture<?>> runningSimulators =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, MatchState> matchStates =
            new ConcurrentHashMap<>();

    public MatchSimulatorServiceImpl(
            BallService ballService,
            MatchWebSocketHandler webSocketHandler,
            PredictionService predictionService,
            AiMatchService aiMatchService,
            MatchRepository matchRepository,
            BallRepository ballRepository,
            InningsRepository inningsRepository,
            ChatMessageRepository chatMessageRepository) {
        this.ballService = ballService;
        this.webSocketHandler = webSocketHandler;
        this.predictionService = predictionService;
        this.aiMatchService = aiMatchService;
        this.matchRepository = matchRepository;
        this.ballRepository = ballRepository;
        this.inningsRepository = inningsRepository;
        this.chatMessageRepository = chatMessageRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void autoStartDemoMatch() {
        try {
            start(DEMO_MATCH_KEY);
            logger.info("Auto-started demo match simulator on application startup.");
        } catch (Exception e) {
            logger.error("Failed to auto-start demo match simulator", e);
        }
    }

    @Override
    public synchronized SimulatorStatusResponse start(String matchKey) {
        validateMatchKey(matchKey);

        ScheduledFuture<?> existing = runningSimulators.get(matchKey);
        if (existing != null && !existing.isDone() && !existing.isCancelled()) {
            return new SimulatorStatusResponse(matchKey, true, "Simulator is already running");
        }

        MatchState state = matchStates.computeIfAbsent(matchKey, this::rebuildStateFromDb);
        if (state.matchEnded) {
            matchRepository.findByMatchKey(matchKey).ifPresent(m -> {
                ballRepository.deleteByMatchId(m.getId());
                inningsRepository.resetInningsByMatchId(m.getId());
                chatMessageRepository.deleteByMatchId(m.getId());
            });
            state = new MatchState();
            matchStates.put(matchKey, state);
            logger.info("Previous match ended. Resetting {} (balls, innings, chat) for a fresh simulation.", matchKey);
        }

        ScheduledFuture<?> task = scheduler.scheduleAtFixedRate(
                () -> generateDelivery(matchKey),
                3,
                3,
                TimeUnit.SECONDS
        );

        runningSimulators.put(matchKey, task);
        logger.info("Simulator started for match: {} (Innings {})", matchKey, state.currentInnings);

        return new SimulatorStatusResponse(
                matchKey,
                true,
                "Simulator started. A delivery will be generated every 3 seconds.");
    }

    @Override
    public synchronized SimulatorStatusResponse stop(String matchKey) {
        validateMatchKey(matchKey);

        ScheduledFuture<?> task = runningSimulators.remove(matchKey);
        if (task == null || task.isDone() || task.isCancelled()) {
            return new SimulatorStatusResponse(matchKey, false, "Simulator is not running");
        }

        task.cancel(false);
        logger.info("Simulator stopped for match: {}", matchKey);

        return new SimulatorStatusResponse(matchKey, false, "Simulator stopped");
    }

    @Override
    public SimulatorStatusResponse getStatus(String matchKey) {
        validateMatchKey(matchKey);

        ScheduledFuture<?> task = runningSimulators.get(matchKey);
        boolean running = task != null && !task.isDone() && !task.isCancelled();

        return new SimulatorStatusResponse(
                matchKey,
                running,
                running ? "Simulator is running" : "Simulator is stopped");
    }

    private MatchState rebuildStateFromDb(String matchKey) {
        MatchState state = new MatchState();
        var matchOpt = matchRepository.findByMatchKey(matchKey);
        if (matchOpt.isEmpty()) {
            return state;
        }

        List<Ball> existingBalls =
                ballRepository.findByMatchIdOrderBySeqAsc(matchOpt.get().getId());

        for (Ball b : existingBalls) {
            int ballInnings = AUS_BATTERS.contains(b.getBatter()) ? 2 : 1;
            if (ballInnings == 2 && state.currentInnings == 1) {
                state.startSecondInnings();
            }

            int totalRuns = b.getTotalRuns() != null ? b.getTotalRuns() : 0;
            if (state.currentInnings == 1) {
                state.innings1Runs += totalRuns;
            } else {
                state.innings2Runs += totalRuns;
            }

            if (Boolean.TRUE.equals(b.getWicket())) {
                if (state.nextBatterIdx < state.currentBatters().size()) {
                    state.strikerIdx = state.nextBatterIdx++;
                } else if (state.currentInnings == 1) {
                    state.startSecondInnings();
                    continue;
                } else {
                    state.matchEnded = true;
                }
            } else if (b.getRunsOffBat() != null && b.getRunsOffBat() % 2 == 1) {
                state.swapStrike();
            }

            if (Boolean.TRUE.equals(b.getLegalDelivery())) {
                state.legalBallsInOver++;
                state.totalLegalBalls++;
                if (state.totalLegalBalls >= MAX_LEGAL_BALLS) {
                    if (state.currentInnings == 1) {
                        state.startSecondInnings();
                    } else {
                        state.matchEnded = true;
                    }
                } else if (state.legalBallsInOver == 6) {
                    state.legalBallsInOver = 0;
                    state.swapStrike();
                    state.bowlerIdx = (state.bowlerIdx + 1) % state.currentBowlers().size();
                }
            }

            if (state.currentInnings == 2 && state.innings2Runs >= state.target) {
                state.matchEnded = true;
            }
        }
        return state;
    }

    private void generateDelivery(String matchKey) {
        try {
            MatchState state = matchStates.computeIfAbsent(matchKey, this::rebuildStateFromDb);
            if (state.matchEnded) {
                stop(matchKey);
                return;
            }

            int inningsForThisBall = state.currentInnings;
            BallCreateRequest request = createRealisticDelivery(state);

            BallResponse response = ballService.recordBall(
                    matchKey,
                    inningsForThisBall,
                    request);

            logger.info(
                    "Simulated ball generated. Match: {}, Innings: {}, Seq: {}, Runs: {}",
                    matchKey,
                    inningsForThisBall,
                    response.seq(),
                    response.totalRuns());

            try {
                predictionService.scoreOverIfCompleted(
                        matchKey,
                        inningsForThisBall,
                        response.overNumber());
            } catch (Exception exception) {
                logger.error("Prediction scoring failed", exception);
            }

            try {
                webSocketHandler.broadcast(matchKey, response);
            } catch (Exception exception) {
                logger.error("WebSocket broadcast failed", exception);
            }

            try {
                aiMatchService.generateBallCommentaryAsync(matchKey, response);
            } catch (Exception exception) {
                logger.error("Async AI commentary failed", exception);
            }

            if (state.inningsJustEnded) {
                try {
                    aiMatchService.generateInningsSummaryAsync(matchKey, state.endedInningsNumber);
                } catch (Exception exception) {
                    logger.error("AI innings summary failed", exception);
                }
                if (state.matchEnded) {
                    logger.info("Full match completed for {}. Restarting a fresh match in 30 seconds...", matchKey);
                    stop(matchKey);
                    scheduler.schedule(() -> start(matchKey), 30, TimeUnit.SECONDS);
                }
            }

        } catch (Exception exception) {
            logger.error("Could not generate simulated delivery for match {}", matchKey, exception);
        }
    }

    private BallCreateRequest createRealisticDelivery(MatchState state) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        state.inningsJustEnded = false;
        state.endedInningsNumber = 0;

        List<String> batters = state.currentBatters();
        List<String> bowlers = state.currentBowlers();

        String batter = batters.get(state.strikerIdx);
        String bowler = bowlers.get(state.bowlerIdx);

        boolean legalDelivery = random.nextInt(10) != 0;
        boolean wicket = legalDelivery && random.nextInt(20) == 0;

        int runsOffBat = 0;
        int extras = 0;
        String wicketType = null;

        if (legalDelivery) {
            int[] possibleRuns = {0, 0, 1, 1, 1, 2, 2, 3, 4, 4, 6};
            runsOffBat = possibleRuns[random.nextInt(possibleRuns.length)];
        } else {
            extras = 1;
        }

        if (wicket) {
            runsOffBat = 0;
            wicketType = "BOWLED";
        }

        int totalRuns = runsOffBat + extras;
        if (state.currentInnings == 1) {
            state.innings1Runs += totalRuns;
        } else {
            state.innings2Runs += totalRuns;
        }

        String commentary = wicket
                ? batter + " is out!"
                : runsOffBat + " run(s) scored.";

        boolean allOut = false;
        if (wicket) {
            if (state.nextBatterIdx < batters.size()) {
                state.strikerIdx = state.nextBatterIdx++;
            } else {
                allOut = true;
            }
        } else if (runsOffBat % 2 == 1) {
            state.swapStrike();
        }

        boolean oversDone = false;
        if (legalDelivery) {
            state.legalBallsInOver++;
            state.totalLegalBalls++;
            if (state.totalLegalBalls >= MAX_LEGAL_BALLS) {
                oversDone = true;
            } else if (state.legalBallsInOver == 6) {
                state.legalBallsInOver = 0;
                state.swapStrike();
                state.bowlerIdx = (state.bowlerIdx + 1) % bowlers.size();
            }
        }

        boolean targetChased = state.currentInnings == 2 && state.innings2Runs >= state.target;

        if (allOut || oversDone || targetChased) {
            state.inningsJustEnded = true;
            state.endedInningsNumber = state.currentInnings;
            if (state.currentInnings == 1) {
                state.startSecondInnings();
            } else {
                state.matchEnded = true;
            }
        }

        return new BallCreateRequest(
                batter,
                bowler,
                runsOffBat,
                extras,
                wicket,
                legalDelivery,
                wicketType,
                commentary
        );
    }

    private void validateMatchKey(String matchKey) {
        if (!DEMO_MATCH_KEY.equals(matchKey)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "The simulator currently supports only the demo match");
        }
    }

    @PreDestroy
    public void shutdown() {
        for (ScheduledFuture<?> task : runningSimulators.values()) {
            task.cancel(false);
        }
        runningSimulators.clear();
        scheduler.shutdownNow();
        logger.info("Match simulator scheduler shut down");
    }
}