package com.krikbuzz.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.krikbuzz.entity.Innings;
import com.krikbuzz.entity.Match;
import com.krikbuzz.enums.MatchStatus;
import com.krikbuzz.repository.InningsRepository;
import com.krikbuzz.repository.MatchRepository;

@Component
public class DemoMatchInitializer implements CommandLineRunner {

    private final MatchRepository matchRepository;
    private final InningsRepository inningsRepository;

    public DemoMatchInitializer(
            MatchRepository matchRepository,
            InningsRepository inningsRepository) {

        this.matchRepository = matchRepository;
        this.inningsRepository = inningsRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {

        Match match = matchRepository.findByMatchKey("demo")
                .orElseGet(this::createDemoMatch);

        Innings firstInnings = ensureInnings(
                match, 1, match.getTeamA(), match.getTeamB());

        // Mark an already-finished Innings 1 row as completed on boot
        int firstWickets = firstInnings.getWickets() == null ? 0 : firstInnings.getWickets();
        int firstLegalBalls = firstInnings.getLegalBalls() == null ? 0 : firstInnings.getLegalBalls();
        if (!Boolean.TRUE.equals(firstInnings.getCompleted())
                && (firstWickets >= 10 || firstLegalBalls >= 120)) {
            firstInnings.setCompleted(true);
            inningsRepository.save(firstInnings);
        }

        ensureInnings(match, 2, match.getTeamB(), match.getTeamA());
    }

    private Innings ensureInnings(
            Match match,
            int inningsNumber,
            String battingTeam,
            String bowlingTeam) {

        return inningsRepository
                .findByMatch_MatchKeyAndInningsNumber("demo", inningsNumber)
                .orElseGet(() -> {
                    Innings innings = new Innings();
                    innings.setMatch(match);
                    innings.setInningsNumber(inningsNumber);
                    innings.setBattingTeam(battingTeam);
                    innings.setBowlingTeam(bowlingTeam);
                    innings.setCompleted(false);
                    return inningsRepository.save(innings);
                });
    }

    private Match createDemoMatch() {

        Match match = new Match();
        match.setMatchKey("demo");
        match.setTeamA("India");
        match.setTeamB("Australia");
        match.setVenue("Demo Cricket Stadium");
        match.setStatus(MatchStatus.LIVE);
        match.setCurrentInnings(1);

        return matchRepository.save(match);
    }
}