package com.krikbuzz.websocket;

import com.krikbuzz.dto.ChatMessageResponse;

public record ChatEvent(
        String type,
        ChatMessageResponse chat
) {
    public static ChatEvent of(ChatMessageResponse chat) {
        return new ChatEvent("chat", chat);
    }
}