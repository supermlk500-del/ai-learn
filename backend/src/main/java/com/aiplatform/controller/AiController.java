package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.security.CurrentUser;
import com.aiplatform.service.AiChatService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ai")
public class AiController {
    private final AiChatService aiChatService;

    public AiController(AiChatService aiChatService) {
        this.aiChatService = aiChatService;
    }

    @GetMapping("/conversations")
    public ApiResponse<List<Map<String, Object>>> conversations() {
        return ApiResponse.ok(aiChatService.conversations(currentUserId()));
    }

    @PostMapping("/conversations")
    public ApiResponse<Map<String, Object>> createConversation(@RequestBody Map<String, String> request) {
        return ApiResponse.ok(aiChatService.createConversation(currentUserId(), request.getOrDefault("title", "新的 AI 学习对话")));
    }

    @GetMapping("/conversations/{id}/messages")
    public ApiResponse<List<Map<String, Object>>> messages(@PathVariable Long id) {
        return ApiResponse.ok(aiChatService.messages(id, currentUserId()));
    }

    @PostMapping("/conversations/{id}/messages")
    public ApiResponse<List<Map<String, Object>>> send(@PathVariable Long id, @RequestBody Map<String, String> request) {
        return ApiResponse.ok(aiChatService.chat(id, currentUserId(), request.getOrDefault("content", "")));
    }

    @DeleteMapping("/conversations/{id}")
    public ApiResponse<Map<String, Object>> deleteConversation(@PathVariable Long id) {
        return ApiResponse.ok(aiChatService.deleteConversation(id, currentUserId()));
    }

    private Long currentUserId() {
        return CurrentUser.id().orElseThrow(() -> new IllegalStateException("请先登录"));
    }
}
