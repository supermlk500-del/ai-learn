package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.service.LegacyContentMigrationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/migrations/legacy-content")
public class AdminLegacyContentMigrationController {
    private final LegacyContentMigrationService migrationService;

    public AdminLegacyContentMigrationController(LegacyContentMigrationService migrationService) {
        this.migrationService = migrationService;
    }

    @GetMapping("/preview")
    public ApiResponse<Map<String, Object>> preview() {
        return ApiResponse.ok(migrationService.preview());
    }

    @PostMapping
    public ApiResponse<Map<String, Object>> execute() {
        return ApiResponse.ok(migrationService.execute());
    }
}
