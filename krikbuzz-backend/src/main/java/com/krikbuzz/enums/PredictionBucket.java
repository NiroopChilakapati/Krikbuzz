package com.krikbuzz.enums;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public enum PredictionBucket {
    ZERO_TO_FIVE("0-5"),
    SIX_TO_TEN("6-10"),
    ELEVEN_PLUS("11+");

    private final String label;

    PredictionBucket(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static PredictionBucket fromLabel(String value) {
        if (value == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bucket is required (0-5, 6-10, 11+)");
        }
        String normalized = value.trim();
        for (PredictionBucket bucket : values()) {
            if (bucket.label.equalsIgnoreCase(normalized) || bucket.name().equalsIgnoreCase(normalized)) {
                return bucket;
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid bucket. Use 0-5, 6-10, or 11+");
    }

    public static PredictionBucket fromRuns(int runs) {
        if (runs <= 5) {
            return ZERO_TO_FIVE;
        }
        if (runs <= 10) {
            return SIX_TO_TEN;
        }
        return ELEVEN_PLUS;
    }

    public int scoreAgainst(PredictionBucket actual) {
        int diff = Math.abs(this.ordinal() - actual.ordinal());
        if (diff == 0) {
            return 10;
        }
        if (diff == 1) {
            return 3;
        }
        return 0;
    }
}