
package com.krikbuzz.dto;

import com.krikbuzz.enums.Role;

public record UserResponse(
    Long id,
    String name,
    String email,
    Role role
) {
}
