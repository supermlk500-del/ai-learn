package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.service.QuestionBankService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/learning/question-sessions")
public class QuestionSessionController {
    private final QuestionBankService questionBankService;

    public QuestionSessionController(QuestionBankService questionBankService) {
        this.questionBankService = questionBankService;
    }

    @PostMapping
    public ApiResponse<Map<String, Object>> start(@RequestBody QuestionBankService.SessionRequest request) {
        return ApiResponse.ok(questionBankService.startSession(request));
    }

    @GetMapping("/{sessionId}")
    public ApiResponse<Map<String, Object>> session(@PathVariable String sessionId) {
        return ApiResponse.ok(questionBankService.session(sessionId));
    }

    @PostMapping("/{sessionId}/questions/{questionId}/submit")
    public ApiResponse<Map<String, Object>> submit(
            @PathVariable String sessionId,
            @PathVariable Long questionId,
            @RequestBody QuestionBankService.AnswerRequest request
    ) {
        return ApiResponse.ok(questionBankService.submit(sessionId, questionId, request));
    }

    @PostMapping("/{sessionId}/questions/{questionId}/ai-explanation")
    public ApiResponse<Map<String, Object>> explanation(
            @PathVariable String sessionId,
            @PathVariable Long questionId
    ) {
        return ApiResponse.ok(questionBankService.aiExplanation(sessionId, questionId));
    }
}
