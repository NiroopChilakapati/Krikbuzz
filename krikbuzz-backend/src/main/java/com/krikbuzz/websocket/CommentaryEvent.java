package com.krikbuzz.websocket;

public record CommentaryEvent(
        String type,
        Long seq,
        String commentary
) {
    public static CommentaryEvent of(Long seq, String commentary) {
        return new CommentaryEvent("commentary", seq, commentary);
    }
}