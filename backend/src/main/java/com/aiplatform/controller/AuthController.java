package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.security.JwtTokenService;
import com.aiplatform.service.AccountService;
import com.aiplatform.service.JdbcPlatformService;
import com.aiplatform.service.PlatformService;
import io.jsonwebtoken.Claims;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final PlatformService service;
    private final JwtTokenService jwtTokenService;
    private final JdbcPlatformService jdbcPlatformService;
    private final AccountService accountService;

    public AuthController(
            PlatformService service,
            JwtTokenService jwtTokenService,
            JdbcPlatformService jdbcPlatformService,
            AccountService accountService
    ) {
        this.service = service;
        this.jwtTokenService = jwtTokenService;
        this.jdbcPlatformService = jdbcPlatformService;
        this.accountService = accountService;
    }

    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@Valid @RequestBody LoginRequest request) {
        if (!jdbcPlatformService.passwordMatches(request.account, request.password)) {
            return ApiResponse.fail("账号或密码错误");
        }
        return ApiResponse.ok(service.login(request.account));
    }

    @PostMapping("/send-email-code")
    public ApiResponse<Map<String, Object>> sendEmailCode(@RequestBody Map<String, String> request) {
        return ApiResponse.ok(accountService.sendEmailCode(
                request.getOrDefault("qq", ""),
                request.getOrDefault("purpose", "REGISTER")
        ));
    }

    @PostMapping("/register")
    public ApiResponse<Map<String, Object>> register(@RequestBody AccountService.RegisterRequest request) {
        return ApiResponse.ok(accountService.register(request));
    }

    @PostMapping("/reset-password")
    public ApiResponse<Map<String, Object>> resetPassword(@RequestBody AccountService.ResetPasswordRequest request) {
        return ApiResponse.ok(accountService.resetPassword(request));
    }

    @PostMapping("/refresh")
    public ApiResponse<Map<String, Object>> refresh(@RequestBody Map<String, String> request) {
        String refreshToken = request.getOrDefault("refreshToken", "");
        Claims claims = jwtTokenService.parse(refreshToken);
        if (!"refresh".equals(String.valueOf(claims.get("tokenType")))) {
            return ApiResponse.fail("refreshToken 无效");
        }
        Long userId = Long.valueOf(claims.getSubject());
        return ApiResponse.ok(Map.of(
                "accessToken", jwtTokenService.createAccessToken(jdbcPlatformService.findUserById(userId)),
                "expiresIn", jwtTokenService.accessTokenSeconds()
        ));
    }

    @GetMapping("/me")
    public ApiResponse<Object> me() {
        return ApiResponse.ok(service.currentUser());
    }

    @PostMapping("/logout")
    public ApiResponse<Map<String, Object>> logout() {
        return ApiResponse.ok(Map.of("logout", true));
    }

    public static class LoginRequest {
        @NotBlank
        public String account;
        @NotBlank
        public String password;
    }
}
