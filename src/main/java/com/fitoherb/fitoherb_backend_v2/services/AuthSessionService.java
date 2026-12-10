package com.fitoherb.fitoherb_backend_v2.services;

import com.fitoherb.fitoherb_backend_v2.dtos.requests.LoginReq;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Orquestra a sessao do hub: login, renovacao rotativa e logout (P-503 a P-506).
 */
@Service
@RequiredArgsConstructor
public class AuthSessionService {

    public record SessionTokens(User user, String accessToken, String refreshToken, boolean rememberMe) {
    }

    private final AuthorizationService authorizationService;
    private final TokenService tokenService;
    private final RefreshTokenService refreshTokenService;

    public SessionTokens login(LoginReq loginReq) {
        User user = authorizationService.authenticate(loginReq);
        boolean rememberMe = Boolean.TRUE.equals(loginReq.getRememberMe());
        RefreshTokenService.Issued refresh = refreshTokenService.issue(user, rememberMe);
        return new SessionTokens(user, tokenService.generateToken(user), refresh.rawToken(), rememberMe);
    }

    /** P-505: so o refresh renova a sessao; JWT (expirado ou nao) nunca e aceito aqui. */
    public SessionTokens refresh(String rawRefreshToken) {
        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(rawRefreshToken);
        return new SessionTokens(rotation.user(), tokenService.generateToken(rotation.user()),
                rotation.rawToken(), rotation.rememberMe());
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }
}
