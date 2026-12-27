package com.krikbuzz.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import com.krikbuzz.entity.ChatMessage;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findTop50ByMatchIdOrderByCreatedAtDesc(Long matchId);

    @Transactional
    void deleteByMatchId(Long matchId);
}