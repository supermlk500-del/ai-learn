package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.service.AdminContentService;
import com.aiplatform.service.AiChatService;
import com.aiplatform.service.PlatformService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final PlatformService service;
    private final AdminContentService contentService;
    private final AiChatService aiChatService;

    public AdminController(PlatformService service, AdminContentService contentService, AiChatService aiChatService) {
        this.service = service;
        this.contentService = contentService;
        this.aiChatService = aiChatService;
    }

    @GetMapping("/dashboard/summary")
    public ApiResponse<Map<String, Object>> summary() {
        return ApiResponse.ok(service.adminSummary());
    }

    @GetMapping("/dashboard/trends")
    public ApiResponse<List<Map<String, Object>>> trends() {
        return ApiResponse.ok(service.adminTrends());
    }

    @GetMapping("/dashboard/ranking")
    public ApiResponse<List<Map<String, Object>>> dashboardRanking() {
        return ApiResponse.ok(service.ranking().stream().limit(10).toList());
    }

    @GetMapping("/users")
    public ApiResponse<List<Map<String, Object>>> users() {
        return ApiResponse.ok(contentService.users());
    }

    @GetMapping("/users/{id}/learning-detail")
    public ApiResponse<Map<String, Object>> userLearningDetail(@PathVariable Long id) {
        return ApiResponse.ok(contentService.userLearningDetail(id));
    }

    @GetMapping("/users/{id}")
    public ApiResponse<Map<String, Object>> userDetail(@PathVariable Long id) {
        return ApiResponse.ok(contentService.userLearningDetail(id));
    }

    @DeleteMapping("/users/{id}")
    public ApiResponse<Map<String, Object>> deleteUser(@PathVariable Long id) {
        return ApiResponse.ok(contentService.deleteUser(id));
    }

    @GetMapping("/categories")
    public ApiResponse<List<Map<String, Object>>> categories() {
        return ApiResponse.ok(contentService.categories());
    }

    @PostMapping("/categories")
    public ApiResponse<Map<String, Object>> createCategory(@RequestBody AdminContentService.CategoryRequest request) {
        return ApiResponse.ok(contentService.createCategory(request));
    }

    @PutMapping("/categories/{id}")
    public ApiResponse<Map<String, Object>> updateCategory(@PathVariable Long id, @RequestBody AdminContentService.CategoryRequest request) {
        return ApiResponse.ok(contentService.updateCategory(id, request));
    }

    @DeleteMapping("/categories/{id}")
    public ApiResponse<Map<String, Object>> deleteCategory(@PathVariable Long id) {
        return ApiResponse.ok(contentService.deleteCategory(id));
    }

    @GetMapping("/courses")
    public ApiResponse<Object> courses() {
        return ApiResponse.ok(service.courses());
    }

    @PostMapping("/courses")
    public ApiResponse<Map<String, Object>> createCourse(@RequestBody AdminContentService.CourseRequest request) {
        return ApiResponse.ok(contentService.createCourse(request));
    }

    @PutMapping("/courses/{id}")
    public ApiResponse<Map<String, Object>> updateCourse(@PathVariable Long id, @RequestBody AdminContentService.CourseRequest request) {
        return ApiResponse.ok(contentService.updateCourse(id, request));
    }

    @DeleteMapping("/courses/{id}")
    public ApiResponse<Map<String, Object>> deleteCourse(@PathVariable Long id) {
        return ApiResponse.ok(contentService.deleteCourse(id));
    }

    @GetMapping("/chapters")
    public ApiResponse<List<Map<String, Object>>> chapters(@RequestParam(value = "courseId", required = false) Long courseId) {
        return ApiResponse.ok(contentService.chapters(courseId));
    }

    @PostMapping("/chapters")
    public ApiResponse<Map<String, Object>> createChapter(@RequestBody AdminContentService.ChapterRequest request) {
        return ApiResponse.ok(contentService.createChapter(request));
    }

    @PutMapping("/chapters/{id}")
    public ApiResponse<Map<String, Object>> updateChapter(@PathVariable Long id, @RequestBody AdminContentService.ChapterRequest request) {
        return ApiResponse.ok(contentService.updateChapter(id, request));
    }

    @DeleteMapping("/chapters/{id}")
    public ApiResponse<Map<String, Object>> deleteChapter(@PathVariable Long id) {
        return ApiResponse.ok(contentService.deleteChapter(id));
    }

    @GetMapping("/resources")
    public ApiResponse<List<Map<String, Object>>> resources(
            @RequestParam(value = "type", required = false) String type,
            @RequestParam(value = "chapterId", required = false) Long chapterId
    ) {
        return ApiResponse.ok(contentService.resources(normalizeType(type), chapterId));
    }

    @PostMapping("/resources")
    public ApiResponse<Map<String, Object>> createResource(@RequestBody AdminContentService.ResourceRequest request) {
        return ApiResponse.ok(contentService.createResource(null, request));
    }

    @PutMapping("/resources/{id}")
    public ApiResponse<Map<String, Object>> updateResource(@PathVariable Long id, @RequestBody AdminContentService.ResourceRequest request) {
        return ApiResponse.ok(contentService.updateResource(id, null, request));
    }

    @DeleteMapping("/resources/{id}")
    public ApiResponse<Map<String, Object>> deleteResource(@PathVariable Long id) {
        return ApiResponse.ok(contentService.deleteResource(id));
    }

    @GetMapping("/levels")
    public ApiResponse<List<Map<String, Object>>> levels() {
        return ApiResponse.ok(contentService.levels());
    }

    @PostMapping("/levels")
    public ApiResponse<Map<String, Object>> createLevel(@RequestBody AdminContentService.LevelRequest request) {
        return ApiResponse.ok(contentService.createLevel(request));
    }

    @PutMapping("/levels/{id}")
    public ApiResponse<Map<String, Object>> updateLevel(@PathVariable Long id, @RequestBody AdminContentService.LevelRequest request) {
        return ApiResponse.ok(contentService.updateLevel(id, request));
    }

    @DeleteMapping("/levels/{id}")
    public ApiResponse<Map<String, Object>> deleteLevel(@PathVariable Long id) {
        return ApiResponse.ok(contentService.deleteLevel(id));
    }

    @GetMapping("/reward-rules")
    public ApiResponse<List<Map<String, Object>>> rewardRules() {
        return ApiResponse.ok(contentService.rewardRules());
    }

    @PostMapping("/reward-rules")
    public ApiResponse<Map<String, Object>> createRewardRule(@RequestBody AdminContentService.RewardRuleRequest request) {
        return ApiResponse.ok(contentService.createRewardRule(request));
    }

    @PutMapping("/reward-rules/{id}")
    public ApiResponse<Map<String, Object>> updateRewardRule(@PathVariable Long id, @RequestBody AdminContentService.RewardRuleRequest request) {
        return ApiResponse.ok(contentService.updateRewardRule(id, request));
    }

    @DeleteMapping("/reward-rules/{id}")
    public ApiResponse<Map<String, Object>> deleteRewardRule(@PathVariable Long id) {
        return ApiResponse.ok(contentService.deleteRewardRule(id));
    }

    @GetMapping("/settings")
    public ApiResponse<List<Map<String, Object>>> systemSettings() {
        return ApiResponse.ok(contentService.systemSettings());
    }

    @PutMapping("/settings")
    public ApiResponse<Map<String, Object>> updateSystemSettings(@RequestBody AdminContentService.SystemSettingBatchRequest request) {
        return ApiResponse.ok(contentService.updateSystemSettings(request));
    }

    @GetMapping("/{kind:videos|questions|games|codes|labs}")
    public ApiResponse<List<Map<String, Object>>> typedResources(@PathVariable String kind) {
        return ApiResponse.ok(contentService.resources(typeFromKind(kind), null));
    }

    @PostMapping("/{kind:videos|questions|games|codes|labs}")
    public ApiResponse<Map<String, Object>> createTypedResource(@PathVariable String kind, @RequestBody AdminContentService.ResourceRequest request) {
        return ApiResponse.ok(contentService.createResource(typeFromKind(kind), request));
    }

    @PutMapping("/{kind:videos|questions|games|codes|labs}/{id}")
    public ApiResponse<Map<String, Object>> updateTypedResource(@PathVariable String kind, @PathVariable Long id, @RequestBody AdminContentService.ResourceRequest request) {
        return ApiResponse.ok(contentService.updateResource(id, typeFromKind(kind), request));
    }

    @DeleteMapping("/{kind:videos|questions|games|codes|labs}/{id}")
    public ApiResponse<Map<String, Object>> deleteTypedResource(@PathVariable String kind, @PathVariable Long id) {
        return ApiResponse.ok(contentService.deleteResource(id));
    }

    @GetMapping("/ai/logs")
    public ApiResponse<List<Map<String, Object>>> aiLogs() {
        return ApiResponse.ok(service.aiLogs());
    }

    @GetMapping("/ai/summary")
    public ApiResponse<Map<String, Object>> aiSummary() {
        return ApiResponse.ok(aiChatService.summary());
    }

    private String normalizeType(String type) {
        return type == null || type.isBlank() ? null : type.toUpperCase();
    }

    private String typeFromKind(String kind) {
        return switch (kind) {
            case "videos" -> "VIDEO";
            case "questions" -> "QUESTION";
            case "games" -> "GAME";
            case "codes" -> "CODE";
            case "labs" -> "LAB";
            default -> throw new IllegalArgumentException("未知资源类型");
        };
    }
}
