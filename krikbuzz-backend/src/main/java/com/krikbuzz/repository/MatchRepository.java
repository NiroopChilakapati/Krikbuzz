
package com.krikbuzz.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.krikbuzz.entity.Match;
import com.krikbuzz.enums.MatchStatus;

import java.util.List;

public interface MatchRepository extends JpaRepository<Match, Long> {

    Optional<Match> findByMatchKey(String matchKey);

    boolean existsByMatchKey(String matchKey);

    List<Match> findByStatus(MatchStatus status);
}
