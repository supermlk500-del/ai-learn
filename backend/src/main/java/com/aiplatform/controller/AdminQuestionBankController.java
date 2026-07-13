package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.service.QuestionBankService;
import com.aiplatform.service.QuestionImportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/question-bank")
public class AdminQuestionBankController {
    private final QuestionBankService questionBankService;
    private final QuestionImportService importService;

    public AdminQuestionBankController(
            QuestionBankService questionBankService,
            QuestionImportService importService
    ) {
        this.questionBankService = questionBankService;
        this.importService = importService;
    }

    @GetMapping("/questions")
    public ApiResponse<List<Map<String, Object>>> questions(
            @RequestParam(value = "courseId", required = false) Long courseId,
            @RequestParam(value = "chapterId", required = false) Long chapterId,
            @RequestParam(value = "type", required = false) String type,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "keyword", required = false) String keyword
    ) {
        return ApiResponse.ok(questionBankService.questions(courseId, chapterId, type, status, keyword));
    }

    @GetMapping("/questions/{id}")
    public ApiResponse<Map<String, Object>> question(@PathVariable Long id) {
        return ApiResponse.ok(questionBankService.question(id));
    }

    @PostMapping("/questions")
    public ApiResponse<Map<String, Object>> createQuestion(@RequestBody QuestionBankService.QuestionRequest request) {
        return ApiResponse.ok(questionBankService.createQuestion(request));
    }

    @PutMapping("/questions/{id}")
    public ApiResponse<Map<String, Object>> updateQuestion(
            @PathVariable Long id,
            @RequestBody QuestionBankService.QuestionRequest request
    ) {
        return ApiResponse.ok(questionBankService.updateQuestion(id, request));
    }

    @DeleteMapping("/questions/{id}")
    public ApiResponse<Map<String, Object>> deleteQuestion(@PathVariable Long id) {
        return ApiResponse.ok(questionBankService.deleteQuestion(id));
    }

    @GetMapping("/sets")
    public ApiResponse<List<Map<String, Object>>> sets() {
        return ApiResponse.ok(questionBankService.questionSets());
    }

    @GetMapping("/sets/{id}")
    public ApiResponse<Map<String, Object>> set(@PathVariable Long id) {
        return ApiResponse.ok(questionBankService.questionSet(id));
    }

    @PostMapping("/sets")
    public ApiResponse<Map<String, Object>> createSet(@RequestBody QuestionBankService.QuestionSetRequest request) {
        return ApiResponse.ok(questionBankService.createQuestionSet(request));
    }

    @PutMapping("/sets/{id}")
    public ApiResponse<Map<String, Object>> updateSet(
            @PathVariable Long id,
            @RequestBody QuestionBankService.QuestionSetRequest request
    ) {
        return ApiResponse.ok(questionBankService.updateQuestionSet(id, request));
    }

    @DeleteMapping("/sets/{id}")
    public ApiResponse<Map<String, Object>> deleteSet(@PathVariable Long id) {
        return ApiResponse.ok(questionBankService.deleteQuestionSet(id));
    }

    @GetMapping("/imports/template")
    public ResponseEntity<byte[]> template() throws IOException {
        byte[] content = importService.template();
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename("question-bank-template.xlsx", StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentLength(content.length)
                .body(content);
    }

    @PostMapping(value = "/imports/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Map<String, Object>> preview(@RequestParam("file") MultipartFile file) throws IOException {
        return ApiResponse.ok(importService.preview(file));
    }

    @GetMapping("/imports/{batchId}")
    public ApiResponse<Map<String, Object>> batch(@PathVariable String batchId) {
        return ApiResponse.ok(importService.batch(batchId));
    }

    @PostMapping("/imports/{batchId}/commit")
    public ApiResponse<Map<String, Object>> commit(
            @PathVariable String batchId,
            @RequestBody(required = false) Map<String, Object> request
    ) {
        boolean overwrite = request != null && Boolean.TRUE.equals(request.get("overwrite"));
        return ApiResponse.ok(importService.commit(batchId, overwrite));
    }
}
