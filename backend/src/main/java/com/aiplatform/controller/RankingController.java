package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.service.PlatformService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ranking")
public class RankingController {
    private final PlatformService service;

    public RankingController(PlatformService service) {
        this.service = service;
    }

    @GetMapping("/experience")
    public ApiResponse<List<Map<String, Object>>> experienceRanking() {
        return ApiResponse.ok(service.ranking());
    }
}
