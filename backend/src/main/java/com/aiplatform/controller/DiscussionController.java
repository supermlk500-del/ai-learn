package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.service.DiscussionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/discussions")
public class DiscussionController {
    private final DiscussionService discussionService;

    public DiscussionController(DiscussionService discussionService) {
        this.discussionService = discussionService;
    }

    @GetMapping("/topics")
    public ApiResponse<List<Map<String, Object>>> topics(@RequestParam(required = false) Long courseId) {
        return ApiResponse.ok(discussionService.topics(courseId));
    }

    @GetMapping("/topics/{id}")
    public ApiResponse<Map<String, Object>> topic(@PathVariable Long id) {
        return ApiResponse.ok(discussionService.topic(id));
    }

    @PostMapping("/topics")
    public ApiResponse<Map<String, Object>> createTopic(@RequestBody DiscussionService.TopicRequest request) {
        return ApiResponse.ok(discussionService.createTopic(request));
    }

    @PostMapping("/topics/{id}/replies")
    public ApiResponse<Map<String, Object>> reply(@PathVariable Long id, @RequestBody DiscussionService.ReplyRequest request) {
        return ApiResponse.ok(discussionService.reply(id, request));
    }
}
