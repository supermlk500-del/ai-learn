package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.service.GamePackageService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/game-packages")
public class AdminGamePackageController {
    private final GamePackageService gamePackageService;

    public AdminGamePackageController(GamePackageService gamePackageService) {
        this.gamePackageService = gamePackageService;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> definitions() {
        return ApiResponse.ok(gamePackageService.definitions());
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> importPackage(
            @RequestParam("file") MultipartFile file,
            @RequestParam("chapterId") Long chapterId
    ) throws IOException {
        return ApiResponse.ok(gamePackageService.importPackage(file, chapterId));
    }

    @PostMapping("/{definitionId}/versions/{versionId}/activate")
    public ApiResponse<Map<String, Object>> activate(
            @PathVariable Long definitionId,
            @PathVariable Long versionId
    ) {
        return ApiResponse.ok(gamePackageService.activate(definitionId, versionId));
    }

    @DeleteMapping("/{definitionId}/versions/{versionId}")
    public ApiResponse<Map<String, Object>> deleteVersion(
            @PathVariable Long definitionId,
            @PathVariable Long versionId
    ) {
        return ApiResponse.ok(gamePackageService.deleteVersion(definitionId, versionId));
    }

    @DeleteMapping("/{definitionId}")
    public ApiResponse<Map<String, Object>> deleteDefinition(@PathVariable Long definitionId) {
        return ApiResponse.ok(gamePackageService.deleteDefinition(definitionId));
    }
}
