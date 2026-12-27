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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.krikbuzz.dto.BallCreateRequest;
import com.krikbuzz.dto.BallResponse;
import com.krikbuzz.dto.SimulatorStatusResponse;
import com.krikbuzz.entity.Ball;
import com.krikbuzz.entity.Innings;
import com.krikbuzz.entity.Match;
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
    private static final long RESTART_DELAY_SECONDS = 30L;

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

        boolean matchEnded = false;

        MatchState copy() {
            MatchState c = new MatchState();
            c.currentInnings = this.currentInnings;
            c.innings1Runs = this.innings1Runs;
            c.innings2Runs = this.innings2Runs;
            c.target = this.target;
            c.strikerIdx = this.strikerIdx;
            c.nonStrikerIdx = this.nonStrikerIdx;
            c.nextBatterIdx = this.nextBatterIdx;
            c.bowlerIdx = this.bowlerIdx;
            c.legalBallsInOver = this.legalBallsInOver;
            c.totalLegalBalls = this.totalLegalBalls;
            c.matchEnded = this.matchEnded;
            return c;
        }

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

    private record PlannedDelivery(
            int inningsNumber,
            BallCreateRequest request,
            MatchState nextState,
            boolean inningsJustEnded,
            int endedInningsNumber) {}

    private final BallService ballService;
    private final MatchWebSocketHandler webSocketHandler;
    private final PredictionService predictionService;
    private final AiMatchService aiMatchService;
    private final MatchRepository matchRepository;
    private final BallRepository ballRepository;
    private final InningsRepository inningsRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final TransactionTemplate transactionTemplate;

    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor();

    private final ConcurrentHashMap<String, ScheduledFuture<?>> runningSimulators =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, ScheduledFuture<?>> pendingRestarts =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, MatchState> matchStates =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, Object> matchLocks =
            new ConcurrentHashMap<>();

    public MatchSimulatorServiceImpl(
            BallService ballService,
            MatchWebSocketHandler webSocketHandler,
            PredictionService predictionService,
            AiMatchService aiMatchService,
            MatchRepository matchRepository,
            BallRepository ballRepository,
            InningsRepository inningsRepository,
            ChatMessageRepository chatMessageRepository,
            PlatformTransactionManager transactionManager) {
        this.ballService = ballService;
        this.webSocketHandler = webSocketHandler;
        this.predictionService = predictionService;
        this.aiMatchService = aiMatchService;
        this.matchRepository = matchRepository;
        this.ballRepository = ballRepository;
        this.inningsRepository = inningsRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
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
    public SimulatorStatusResponse start(String matchKey) {
        validateMatchKey(matchKey);

        synchronized (getLock(matchKey)) {
            ScheduledFuture<?> existing = runningSimulators.get(matchKey);
            if (existing != null && !existing.isDone() && !existing.isCancelled()) {
                return new SimulatorStatusResponse(matchKey, true, "Simulator is already running");
            }

            cancelPendingRestart(matchKey);

            MatchState state = matchStates.computeIfAbsent(matchKey, this::rebuildStateFromDb);
            if (state.matchEnded) {
                transactionTemplate.executeWithoutResult(status ->
                        matchRepository.findByMatchKey(matchKey).ifPresent(m -> {
                            ballRepository.deleteByMatchId(m.getId());
                            inningsRepository.resetInningsByMatchId(m.getId());
                            chatMessageRepository.deleteByMatchId(m.getId());
                            ensureBothInningsExist(m, matchKey);
                            m.setCurrentInnings(1);
                            matchRepository.save(m);
                        }));
                state = new MatchState();
                matchStates.put(matchKey, state);
                logger.info("Previous match ended. Resetting {} (balls, innings, chat) for a fresh simulation.", matchKey);
            } else {
                transactionTemplate.executeWithoutResult(status ->
                        matchRepository.findByMatchKey(matchKey)
                                .ifPresent(m -> ensureBothInningsExist(m, matchKey)));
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
    }

    @Override
    public SimulatorStatusResponse stop(String matchKey) {
        validateMatchKey(matchKey);

        synchronized (getLock(matchKey)) {
            boolean cancelledRestart = cancelPendingRestart(matchKey);
            boolean cancelledRun = cancelRunningTask(matchKey);

            if (!cancelledRun && !cancelledRestart) {
                return new SimulatorStatusResponse(matchKey, false, "Simulator is not running");
            }

            logger.info("Simulator stopped for match: {}", matchKey);
            return new SimulatorStatusResponse(matchKey, false, "Simulator stopped");
        }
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

    private Object getLock(String matchKey) {
        return matchLocks.computeIfAbsent(matchKey, k -> new Object());
    }

    private boolean cancelRunningTask(String matchKey) {
        ScheduledFuture<?> task = runningSimulators.remove(matchKey);
        if (task != null && !task.isDone() && !task.isCancelled()) {
            task.cancel(false);
            return true;
        }
        return false;
    }

    private boolean cancelPendingRestart(String matchKey) {
        ScheduledFuture<?> restart = pendingRestarts.remove(matchKey);
        if (restart != null && !restart.isDone() && !restart.isCancelled()) {
            restart.cancel(false);
            return true;
        }
        return false;
    }

    private void scheduleAutoRestart(String matchKey) {
        ScheduledFuture<?> restartTask = scheduler.schedule(() -> {
            try {
                start(matchKey);
            } catch (Exception e) {
                logger.error("Failed to auto-restart simulator for match {}", matchKey, e);
            }
        }, RESTART_DELAY_SECONDS, TimeUnit.SECONDS);

        ScheduledFuture<?> previous = pendingRestarts.put(matchKey, restartTask);
        if (previous != null && !previous.isDone() && !previous.isCancelled()) {
            previous.cancel(false);
        }
    }

    private void ensureBothInningsExist(Match match, String matchKey) {
        if (inningsRepository.findByMatch_IdAndInningsNumber(match.getId(), 1).isEmpty()) {
            Innings first = new Innings();
            first.setMatch(match);
            first.setInningsNumber(1);
            first.setBattingTeam(match.getTeamA());
            first.setBowlingTeam(match.getTeamB());
            first.setCompleted(false);
            inningsRepository.save(first);
            logger.info("Created missing Innings 1 row for match {}", matchKey);
        }

        if (inningsRepository.findByMatch_IdAndInningsNumber(match.getId(), 2).isEmpty()) {
            Innings second = new Innings();
            second.setMatch(match);
            second.setInningsNumber(2);
            second.setBattingTeam(match.getTeamB());
            second.setBowlingTeam(match.getTeamA());
            second.setCompleted(false);
            inningsRepository.save(second);
            logger.info("Created missing Innings 2 row for match {}", matchKey);
        }
    }

    private MatchState rebuildStateFromDb(String matchKey) {
        MatchState rebuilt = transactionTemplate.execute(status -> {
            MatchState state = new MatchState();
            var matchOpt = matchRepository.findByMatchKey(matchKey);
            if (matchOpt.isEmpty()) {
                return state;
            }

            List<Ball> existingBalls =
                    ballRepository.findByMatchIdOrderBySeqAsc(matchOpt.get().getId());

            for (Ball b : existingBalls) {
                int ballInnings = b.getInnings().getInningsNumber();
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
        });

        return rebuilt != null ? rebuilt : new MatchState();
    }

    private void generateDelivery(String matchKey) {
        try {
            PlannedDelivery plan;
            BallResponse response;
            boolean shouldRestart;

            synchronized (getLock(matchKey)) {
                MatchState current = matchStates.computeIfAbsent(matchKey, this::rebuildStateFromDb);
                if (current.matchEnded) {
                    cancelRunningTask(matchKey);
                    scheduleAutoRestart(matchKey);
                    return;
                }

                plan = planDelivery(current);
                response = ballService.recordBall(
                        matchKey,
                        plan.inningsNumber(),
                        plan.request());

                // Only commit the updated state once persistence succeeds
                matchStates.put(matchKey, plan.nextState());
                shouldRestart = plan.inningsJustEnded() && plan.nextState().matchEnded;

                if (shouldRestart) {
                    cancelRunningTask(matchKey);
                    scheduleAutoRestart(matchKey);
                }
            }

            logger.info(
                    "Simulated ball generated. Match: {}, Innings: {}, Seq: {}, Runs: {}",
                    matchKey,
                    plan.inningsNumber(),
                    response.seq(),
                    response.totalRuns());

            try {
                predictionService.scoreOverIfCompleted(
                        matchKey,
                        plan.inningsNumber(),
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

            if (plan.inningsJustEnded()) {
                try {
                    aiMatchService.generateInningsSummaryAsync(matchKey, plan.endedInningsNumber());
                } catch (Exception exception) {
                    logger.error("AI innings summary failed", exception);
                }
                if (shouldRestart) {
                    logger.info("Full match completed for {}. Restarting a fresh match in {} seconds...",
                            matchKey, RESTART_DELAY_SECONDS);
                }
            }

        } catch (Exception exception) {
            logger.error("Could not generate simulated delivery for match {}", matchKey, exception);
        }
    }

    private PlannedDelivery planDelivery(MatchState current) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        MatchState next = current.copy();
        int inningsForThisBall = next.currentInnings;

        List<String> batters = next.currentBatters();
        List<String> bowlers = next.currentBowlers();

        String batter = batters.get(next.strikerIdx);
        String bowler = bowlers.get(next.bowlerIdx);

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
        if (next.currentInnings == 1) {
            next.innings1Runs += totalRuns;
        } else {
            next.innings2Runs += totalRuns;
        }

        String commentary = wicket
                ? batter + " is out!"
                : runsOffBat + " run(s) scored.";

        boolean allOut = false;
        if (wicket) {
            if (next.nextBatterIdx < batters.size()) {
                next.strikerIdx = next.nextBatterIdx++;
            } else {
                allOut = true;
            }
        } else if (runsOffBat % 2 == 1) {
            next.swapStrike();
        }

        boolean oversDone = false;
        if (legalDelivery) {
            next.legalBallsInOver++;
            next.totalLegalBalls++;
            if (next.totalLegalBalls >= MAX_LEGAL_BALLS) {
                oversDone = true;
            } else if (next.legalBallsInOver == 6) {
                next.legalBallsInOver = 0;
                next.swapStrike();
                next.bowlerIdx = (next.bowlerIdx + 1) % bowlers.size();
            }
        }

        boolean targetChased = next.currentInnings == 2 && next.innings2Runs >= next.target;
        boolean inningsJustEnded = false;
        int endedInningsNumber = 0;

        if (allOut || oversDone || targetChased) {
            inningsJustEnded = true;
            endedInningsNumber = next.currentInnings;
            if (next.currentInnings == 1) {
                next.startSecondInnings();
            } else {
                next.matchEnded = true;
            }
        }

        BallCreateRequest request = new BallCreateRequest(
                batter,
                bowler,
                runsOffBat,
                extras,
                wicket,
                legalDelivery,
                wicketType,
                commentary
        );

        return new PlannedDelivery(inningsForThisBall, request, next, inningsJustEnded, endedInningsNumber);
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

        for (ScheduledFuture<?> restart : pendingRestarts.values()) {
            restart.cancel(false);
        }
        pendingRestarts.clear();

        scheduler.shutdownNow();
        logger.info("Match simulator scheduler shut down");
    }
}