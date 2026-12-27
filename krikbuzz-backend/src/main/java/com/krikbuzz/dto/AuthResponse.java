
package com.krikbuzz.dto;

public record AuthResponse(
    String token,
    String tokenType,
    UserResponse user
) {
}
