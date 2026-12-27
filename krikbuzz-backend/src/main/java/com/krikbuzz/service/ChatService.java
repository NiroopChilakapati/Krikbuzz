package com.krikbuzz.service;

import java.util.List;

import com.krikbuzz.dto.ChatMessageRequest;
import com.krikbuzz.dto.ChatMessageResponse;

public interface ChatService {
    ChatMessageResponse postMessage(String matchKey, String userEmail, ChatMessageRequest request);
    List<ChatMessageResponse> getRecentMessages(String matchKey);
}