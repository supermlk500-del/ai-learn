package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.model.UserProfile;
import com.aiplatform.service.AccountService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final AccountService accountService;

    public UserController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/me")
    public ApiResponse<UserProfile> me() {
        return ApiResponse.ok(accountService.currentUser());
    }

    @PutMapping("/me")
    public ApiResponse<UserProfile> updateMe(@RequestBody AccountService.UpdateProfileRequest request) {
        return ApiResponse.ok(accountService.updateProfile(request));
    }

    @GetMapping("/me/progress")
    public ApiResponse<Map<String, Object>> progress() {
        return ApiResponse.ok(accountService.progress());
    }

    @GetMapping("/me/experience-logs")
    public ApiResponse<List<Map<String, Object>>> experienceLogs() {
        return ApiResponse.ok(accountService.experienceLogs());
    }

    @GetMapping("/me/question-attempts")
    public ApiResponse<List<Map<String, Object>>> questionAttempts(@RequestParam(defaultValue = "false") boolean wrongOnly) {
        return ApiResponse.ok(accountService.questionAttempts(wrongOnly));
    }
}
