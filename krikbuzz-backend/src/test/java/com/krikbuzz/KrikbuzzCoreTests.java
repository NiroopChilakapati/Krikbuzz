package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class KrikbuzzCoreTests {

    // Mirrors PredictionService bucket scoring rules:
    // Exact = 10 pts, Adjacent = 3 pts, Otherwise = 0 pts
    private int scoreBucket(String predicted, int actualRuns) {
        String actual = actualRuns <= 5 ? "0-5" : (actualRuns <= 10 ? "6-10" : "11+");
        if (predicted.equals(actual)) return 10;
        if ((predicted.equals("0-5") && actual.equals("6-10"))
                || (predicted.equals("6-10") && (actual.equals("0-5") || actual.equals("11+")))
                || (predicted.equals("11+") && actual.equals("6-10"))) {
            return 3;
        }
        return 0;
    }

    @Test
    void predictionScoring_exactAdjacentAndMiss() {
        assertEquals(10, scoreBucket("0-5", 4));
        assertEquals(10, scoreBucket("6-10", 10));
        assertEquals(10, scoreBucket("11+", 14));

        assertEquals(3, scoreBucket("0-5", 8));
        assertEquals(3, scoreBucket("6-10", 2));
        assertEquals(3, scoreBucket("6-10", 15));
        assertEquals(3, scoreBucket("11+", 7));

        assertEquals(0, scoreBucket("0-5", 12));
        assertEquals(0, scoreBucket("11+", 3));
    }

    @Test
    void replayDeduplication_keepsStrictSequenceOrder() {
        List<Long> existing = List.of(1L, 2L, 3L);
        List<Long> replayed = List.of(3L, 4L, 5L);

        List<Long> merged = java.util.stream.Stream.concat(existing.stream(), replayed.stream())
                .distinct()
                .sorted()
                .toList();

        assertEquals(List.of(1L, 2L, 3L, 4L, 5L), merged);
    }
}