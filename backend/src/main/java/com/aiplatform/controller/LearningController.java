package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.common.ResourceNotFoundException;
import com.aiplatform.model.CourseModels;
import com.aiplatform.service.FileStorageService;
import com.aiplatform.service.PlatformService;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.net.URLEncoder;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/learning")
public class LearningController {
    private final PlatformService service;
    private final FileStorageService fileStorageService;

    public LearningController(PlatformService service, FileStorageService fileStorageService) {
        this.service = service;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping("/dashboard")
    public ApiResponse<Map<String, Object>> dashboard() {
        return ApiResponse.ok(service.dashboard());
    }

    @GetMapping("/categories")
    public ApiResponse<List<CourseModels.Category>> categories() {
        return ApiResponse.ok(service.categories());
    }

    @GetMapping("/courses")
    public ApiResponse<List<CourseModels.Course>> courses() {
        return ApiResponse.ok(service.courses());
    }

    @GetMapping("/courses/{id}")
    public ApiResponse<CourseModels.Course> course(@PathVariable Long id) {
        CourseModels.Course course = service.course(id);
        if (course == null) {
            throw new ResourceNotFoundException("课程不存在");
        }
        return ApiResponse.ok(course);
    }

    @GetMapping("/chapters/{id}")
    public ApiResponse<CourseModels.Chapter> chapter(@PathVariable Long id) {
        return ApiResponse.ok(service.chapter(id));
    }

    @GetMapping("/videos/{id}")
    public ApiResponse<CourseModels.Resource> video(@PathVariable Long id) {
        return typedResource(id, "VIDEO");
    }

    @GetMapping("/games")
    public ApiResponse<List<CourseModels.Resource>> games() {
        return ApiResponse.ok(service.resourcesByType("GAME"));
    }

    @GetMapping("/games/{id}")
    public ApiResponse<CourseModels.Resource> game(@PathVariable Long id) {
        return typedResource(id, "GAME");
    }

    @GetMapping("/codes")
    public ApiResponse<List<CourseModels.Resource>> codes() {
        return ApiResponse.ok(service.resourcesByType("CODE"));
    }

    @GetMapping("/codes/{id}")
    public ApiResponse<CourseModels.Resource> code(@PathVariable Long id) {
        return typedResource(id, "CODE");
    }

    @GetMapping("/labs")
    public ApiResponse<List<CourseModels.Resource>> labs() {
        return ApiResponse.ok(service.resourcesByType("LAB"));
    }

    @GetMapping("/questions")
    public ApiResponse<List<CourseModels.Resource>> questions() {
        return ApiResponse.ok(service.resourcesByType("QUESTION"));
    }

    @GetMapping("/questions/{id}")
    public ApiResponse<CourseModels.Resource> question(@PathVariable Long id) {
        return typedResource(id, "QUESTION");
    }

    @PostMapping("/resources/{id}/complete")
    public ApiResponse<Map<String, Object>> complete(@PathVariable Long id) {
        return ApiResponse.ok(service.completeResource(id));
    }

    @GetMapping({"/resources/{id}/file", "/videos/{id}/stream", "/codes/{id}/download"})
    public ResponseEntity<Resource> resourceFile(@PathVariable Long id, @RequestHeader(value = HttpHeaders.RANGE, required = false) String rangeHeader) throws Exception {
        FileStorageService.StoredFile file = fileStorageService.resourceFile(id);
        String filename = URLEncoder.encode(file.originalName(), StandardCharsets.UTF_8).replace("+", "%20");
        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            return partialContent(file, filename, rangeHeader);
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mimeType()))
                .contentLength(file.size())
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + filename)
                .body(file.resource());
    }

    private ResponseEntity<Resource> partialContent(FileStorageService.StoredFile file, String filename, String rangeHeader) throws Exception {
        long fileSize = file.size();
        long start = 0;
        long end = fileSize - 1;
        String range = rangeHeader.substring("bytes=".length()).trim();
        int dash = range.indexOf('-');
        if (dash >= 0) {
            String startValue = range.substring(0, dash).trim();
            String endValue = range.substring(dash + 1).trim();
            if (!startValue.isBlank()) {
                start = Long.parseLong(startValue);
            }
            if (!endValue.isBlank()) {
                end = Long.parseLong(endValue);
            }
        }
        if (start < 0 || start >= fileSize || end < start) {
            return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                    .header(HttpHeaders.CONTENT_RANGE, "bytes */" + fileSize)
                    .build();
        }
        end = Math.min(end, fileSize - 1);
        long contentLength = end - start + 1;
        InputStream inputStream = Files.newInputStream(file.path());
        long skipped = inputStream.skip(start);
        while (skipped < start) {
            long next = inputStream.skip(start - skipped);
            if (next <= 0) {
                break;
            }
            skipped += next;
        }
        Resource body = new InputStreamResource(inputStream);
        return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                .contentType(MediaType.parseMediaType(file.mimeType()))
                .contentLength(contentLength)
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + fileSize)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + filename)
                .body(body);
    }

    @PostMapping("/questions/{id}/submit")
    public ApiResponse<Map<String, Object>> submitQuestion(@PathVariable Long id, @RequestBody Map<String, String> request) {
        return ApiResponse.ok(service.submitQuestion(id, request.getOrDefault("answer", "")));
    }

    @PostMapping("/questions/{id}/ai-explanation")
    public ApiResponse<Map<String, Object>> questionExplanation(@PathVariable Long id) {
        return ApiResponse.ok(service.questionExplanation(id));
    }

    @GetMapping("/videos/{id}/progress")
    public ApiResponse<Map<String, Object>> getVideoProgress(@PathVariable Long id) {
        return ApiResponse.ok(service.videoProgress(id));
    }

    @PostMapping("/videos/{id}/progress")
    public ApiResponse<Map<String, Object>> videoProgress(@PathVariable Long id, @RequestBody Map<String, Object> request) {
        Object progressValue = request.containsKey("progressPercent") ? request.get("progressPercent") : request.getOrDefault("progress", 0);
        int progress = progressValue instanceof Number number ? number.intValue() : 0;
        int currentSeconds = request.get("currentSeconds") instanceof Number number ? number.intValue() : 0;
        int durationSeconds = request.get("durationSeconds") instanceof Number number ? number.intValue() : 0;
        return ApiResponse.ok(service.updateVideoProgress(id, progress, currentSeconds, durationSeconds));
    }

    @PostMapping("/games/{id}/complete")
    public ApiResponse<Map<String, Object>> completeGame(@PathVariable Long id, @RequestBody Map<String, Object> request) {
        int score = ((Number) request.getOrDefault("score", 100)).intValue();
        int durationSeconds = ((Number) request.getOrDefault("durationSeconds", 0)).intValue();
        return ApiResponse.ok(service.completeGame(id, score, durationSeconds));
    }

    @PostMapping("/codes/{id}/complete")
    public ApiResponse<Map<String, Object>> completeCode(@PathVariable Long id) {
        return typedCompletion(id, "CODE");
    }

    @GetMapping("/ranking")
    public ApiResponse<List<Map<String, Object>>> ranking() {
        return ApiResponse.ok(service.ranking());
    }

    private ApiResponse<CourseModels.Resource> typedResource(Long id, String expectedType) {
        CourseModels.Resource resource = service.resource(id);
        if (resource == null || !expectedType.equals(resource.type)) {
            throw new IllegalArgumentException("资源不存在");
        }
        return ApiResponse.ok(resource);
    }

    private ApiResponse<Map<String, Object>> typedCompletion(Long id, String expectedType) {
        CourseModels.Resource resource = service.resource(id);
        if (resource == null || !expectedType.equals(resource.type)) {
            throw new IllegalArgumentException("资源不存在");
        }
        return ApiResponse.ok(service.completeResource(id));
    }
}
