package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.service.GamePackageService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/learning")
public class GameRuntimeController {
    private final GamePackageService gamePackageService;

    public GameRuntimeController(GamePackageService gamePackageService) {
        this.gamePackageService = gamePackageService;
    }

    @GetMapping("/games/{resourceId}/launch")
    public ApiResponse<Map<String, Object>> launch(@PathVariable Long resourceId) {
        return ApiResponse.ok(gamePackageService.launch(resourceId));
    }

    @PostMapping("/game-sessions/{sessionId}/complete")
    public ApiResponse<Map<String, Object>> complete(
            @PathVariable String sessionId,
            @RequestBody GamePackageService.GameCompletionRequest request
    ) {
        return ApiResponse.ok(gamePackageService.complete(sessionId, request));
    }
}
