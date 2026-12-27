
package com.krikbuzz.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.krikbuzz.dto.BallCreateRequest;
import com.krikbuzz.dto.BallResponse;
import com.krikbuzz.service.BallService;
import com.krikbuzz.websocket.MatchWebSocketHandler;

@RestController
@RequestMapping("/api/matches")
public class BallController {

    private final BallService ballService;
    private final MatchWebSocketHandler webSocketHandler;

    public BallController(
            BallService ballService,
            MatchWebSocketHandler webSocketHandler) {
        this.ballService = ballService;
        this.webSocketHandler = webSocketHandler;
    }

    @PostMapping("/{id}/innings/{inningsNumber}/balls")
    @PreAuthorize("hasRole('ADMIN')")
    public BallResponse recordBall(
            @PathVariable String id,
            @PathVariable Integer inningsNumber,
            @RequestBody BallCreateRequest request) {

        BallResponse response = ballService.recordBall(
                id,
                inningsNumber,
                request);

        try {
            webSocketHandler.broadcast(id, response);
        } catch (Exception exception) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Ball was saved, but live broadcast failed");
        }

        return response;
    }
}
