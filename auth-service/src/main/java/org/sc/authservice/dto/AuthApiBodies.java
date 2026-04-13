package org.sc.authservice.dto;

import org.sc.authservice.dto.AuthDtos.AuthResponse;
import org.sc.authservice.dto.AuthDtos.CurrentUserResponse;
import org.sc.authservice.dto.AuthDtos.RegisterResponse;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Stable JSON shapes for auth REST responses (outer envelope message/code come from {@link org.sc.common.api.ApiSuccessMetadata}).
 */
public final class AuthApiBodies {

    private AuthApiBodies() {}

    public record TokenSuccessData(
            String accessToken, String refreshToken, String tokenType, Long expiresIn, UserRef user) {}

    public record UserRef(UUID id, String email, List<String> roles) {}

    public record RegisterSuccessData(String userId, String email, Set<String> roles) {}

    public record UsersListData(List<AuthResponse.UserDto> users) {}

    public record ProfileData(String userId, String email, String fullName, String phone, boolean enabled, Set<String> roles) {}

    public record PasswordChangeAck() {}

    public record LogoutAck() {}

    public static TokenSuccessData fromAuthResponse(AuthResponse r) {
        List<String> roles = new ArrayList<>(r.getRoles() != null ? r.getRoles() : Set.of());
        roles.sort(String::compareTo);
        return new TokenSuccessData(
                r.getAccessToken(),
                r.getRefreshToken(),
                r.getTokenType(),
                r.getExpiresIn(),
                new UserRef(UUID.fromString(r.getUserId()), r.getEmail(), roles));
    }

    public static RegisterSuccessData fromRegisterResponse(RegisterResponse r) {
        return new RegisterSuccessData(r.getUserId(), r.getEmail(), r.getRoles());
    }

    public static ProfileData fromCurrentUser(CurrentUserResponse c) {
        return new ProfileData(
                c.getUserId(),
                c.getEmail(),
                c.getFullName(),
                c.getPhone(),
                c.isEnabled(),
                c.getRoles());
    }
}
