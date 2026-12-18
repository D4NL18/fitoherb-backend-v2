package com.fitoherb.fitoherb_backend_v2.controllers;

import com.fitoherb.fitoherb_backend_v2.dtos.requests.LoginReq;
import com.fitoherb.fitoherb_backend_v2.dtos.requests.RegisterReq;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.LoginRes;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.MeRes;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.exceptions.InvalidTokenException;
import com.fitoherb.fitoherb_backend_v2.infra.exceptions.RestErrorMessage;
import com.fitoherb.fitoherb_backend_v2.infra.exceptions.RestValidationErrorMessage;
import com.fitoherb.fitoherb_backend_v2.infra.security.AuthCookieService;
import com.fitoherb.fitoherb_backend_v2.infra.security.AuthProperties;
import com.fitoherb.fitoherb_backend_v2.services.AuthSessionService;
import com.fitoherb.fitoherb_backend_v2.services.AuthorizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequiredArgsConstructor
@RequestMapping("/auth")
@Tag(name = "Auth", description = "Identity and Access Management (IAM). Sessão do hub por cookies HttpOnly (fh_access + fh_refresh), JWT RS256.")
public class AuthController {

    private static final String MSG_SESSION_MISSING = "Sessão expirada ou inválida. Faça login novamente.";

    private final AuthorizationService authService;
    private final AuthSessionService sessionService;
    private final AuthCookieService cookieService;
    private final AuthProperties authProperties;

    @Operation(summary = "Authenticate user", description = "Valida e-mail e senha e grava os cookies fh_access (JWT RS256, 15 min) e fh_refresh (rotativo). O campo token do corpo está depreciado.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Successfully authenticated", content = @Content(schema = @Schema(implementation = LoginRes.class))),
            @ApiResponse(responseCode = "401", description = "Invalid credentials", content = @Content(schema = @Schema(implementation = RestErrorMessage.class), examples = @ExampleObject(name = "Invalid Credentials", value = "{\"status\": \"UNAUTHORIZED\", \"message\": \"E-mail ou senha inválidos.\"}"))),
            @ApiResponse(responseCode = "400", description = "Validation failed", content = @Content(schema = @Schema(implementation = RestValidationErrorMessage.class), examples = @ExampleObject(name = "Field Validation Error", value = "{\"status\": \"BAD_REQUEST\", \"message\": \"Validation failed for one or more fields\", \"errors\": {\"email\": \"must be a well-formed email address\", \"password\": \"must not be blank\"}}")))
    })
    @PostMapping("/login")
    @SuppressWarnings("removal")
    public ResponseEntity<LoginRes> login(@RequestBody @Valid LoginReq loginReq, HttpServletResponse response) {
        AuthSessionService.SessionTokens session = sessionService.login(loginReq);
        writeSession(response, session);
        cookieService.clearLegacy(response);
        return ResponseEntity.ok(new LoginRes(session.accessToken()));
    }

    @Operation(summary = "Register new user", description = "Creates a new user account in the system database and returns the location URI of the newly created resource.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "User registered successfully"),
            @ApiResponse(responseCode = "409", description = "Conflict - Duplicate E-mail or seller code", content = @Content(schema = @Schema(implementation = RestErrorMessage.class), examples = @ExampleObject(name = "Email Conflict", value = "{\"status\": \"CONFLICT\", \"message\": \"E-mail já está em uso\"}"))),
            @ApiResponse(responseCode = "400", description = "Validation error", content = @Content(schema = @Schema(implementation = RestValidationErrorMessage.class), examples = @ExampleObject(name = "Registration Validation Error", value = "{\"status\": \"BAD_REQUEST\", \"message\": \"Falha na validação de um ou mais campos\", \"errors\": {\"codVendedor\": \"O código do vendedor (ERP) é obrigatório para o cargo Vendedor.\"}}"))),
            @ApiResponse(responseCode = "500", description = "Internal error", content = @Content(schema = @Schema(implementation = RestErrorMessage.class), examples = @ExampleObject(name = "Database Error", value = "{\"status\": \"INTERNAL_SERVER_ERROR\", \"message\": \"An unexpected error occurred. Please contact the administrator.\"}")))
    })
    @PreAuthorize("@authorizationService.isAdmin()")
    @PostMapping("/register")
    public ResponseEntity<Void> register(@RequestBody @Valid RegisterReq registerReq) {
        User savedUser = authService.register(registerReq);

        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(savedUser.getId())
                .toUri();

        return ResponseEntity.created(location).build();
    }

    @Operation(summary = "Refresh session", description = "Usa apenas o cookie fh_refresh (uso único): rotaciona fh_access e fh_refresh. Refresh inválido, expirado ou reutilizado → 401 e a família é revogada. JWT expirado nunca renova.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Sessão renovada", content = @Content(schema = @Schema(implementation = LoginRes.class))),
            @ApiResponse(responseCode = "401", description = "Refresh ausente, inválido, expirado ou reutilizado", content = @Content(schema = @Schema(implementation = RestErrorMessage.class)))
    })
    @PostMapping("/refresh")
    @SuppressWarnings("removal")
    public ResponseEntity<LoginRes> refresh(HttpServletRequest request, HttpServletResponse response) {
        String rawRefresh = cookieService.readRefresh(request).orElse(null);
        if (rawRefresh == null) {
            throw new InvalidTokenException(MSG_SESSION_MISSING);
        }
        try {
            AuthSessionService.SessionTokens session = sessionService.refresh(rawRefresh);
            writeSession(response, session);
            return ResponseEntity.ok(new LoginRes(session.accessToken()));
        } catch (InvalidTokenException e) {
            cookieService.clearSession(response);
            throw e;
        }
    }

    @Operation(summary = "Logout", description = "Revoga a família do refresh token e apaga os cookies novos (fh_access, fh_refresh) e antigos.")
    @ApiResponse(responseCode = "200", description = "Sessão encerrada")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        sessionService.logout(cookieService.readRefresh(request).orElse(null));
        cookieService.clearSession(response);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Sessão atual (hub)", description = "Retorna nome, e-mail, cargo, código do vendedor (só VENDEDOR) e os serviços do hub permitidos ao cargo, calculados pela matriz HubPermissions.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Sessão válida", content = @Content(schema = @Schema(implementation = MeRes.class))),
            @ApiResponse(responseCode = "401", description = "Sem sessão ou sessão expirada", content = @Content(schema = @Schema(implementation = RestErrorMessage.class))),
            @ApiResponse(responseCode = "403", description = "Credencial de serviço (API key) não tem sessão de usuário", content = @Content(schema = @Schema(implementation = RestErrorMessage.class)))
    })
    @GetMapping("/me")
    public ResponseEntity<MeRes> me() {
        return ResponseEntity.ok(sessionService.me(SecurityContextHolder.getContext().getAuthentication()));
    }

    private void writeSession(HttpServletResponse response, AuthSessionService.SessionTokens session) {
        var refreshTtl = session.rememberMe()
                ? authProperties.refresh().rememberMeTtl()
                : authProperties.refresh().sessionTtl();
        cookieService.writeSession(response, session.accessToken(), session.refreshToken(),
                session.rememberMe(), authProperties.accessTokenTtl(), refreshTtl);
    }
}
