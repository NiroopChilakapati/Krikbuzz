
package com.krikbuzz.websocket;

import com.krikbuzz.dto.BallResponse;

public record BallEvent(
        String type,
        Long seq,
        BallResponse ball
) {
    public static BallEvent from(BallResponse ball) {
        return new BallEvent(
                "ball",
                ball.seq(),
                ball);
    }
}
