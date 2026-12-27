package com.krikbuzz.websocket;

import java.util.List;

public record InningsSummaryEvent(
        String type,
        Integer inningsNumber,
        String headline,
        List<String> highlights
) {
    public static InningsSummaryEvent of(Integer inningsNumber, String headline, List<String> highlights) {
        return new InningsSummaryEvent("innings_summary", inningsNumber, headline, highlights);
    }
}