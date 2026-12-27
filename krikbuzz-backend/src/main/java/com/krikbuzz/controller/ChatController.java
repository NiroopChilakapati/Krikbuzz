package com.krikbuzz.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.krikbuzz.dto.ChatMessageRequest;
import com.krikbuzz.dto.ChatMessageResponse;
import com.krikbuzz.service.ChatService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/matches/{matchKey}/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ChatMessageResponse postMessage(
            @PathVariable String matchKey,
            @Valid @RequestBody ChatMessageRequest request,
            Authentication authentication) {
        return chatService.postMessage(matchKey, authentication.getName(), request);
    }

    @GetMapping
    public List<ChatMessageResponse> getRecentMessages(@PathVariable String matchKey) {
        return chatService.getRecentMessages(matchKey);
    }
}