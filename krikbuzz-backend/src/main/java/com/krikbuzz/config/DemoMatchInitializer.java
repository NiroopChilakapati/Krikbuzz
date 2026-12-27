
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
                .orElseGet(() -> createDemoMatch());

        if (inningsRepository
                .findByMatch_MatchKeyAndInningsNumber("demo", 1)
                .isEmpty()) {

            Innings innings = new Innings();
            innings.setMatch(match);
            innings.setInningsNumber(1);
            innings.setBattingTeam(match.getTeamA());
            innings.setBowlingTeam(match.getTeamB());

            inningsRepository.save(innings);
        }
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
