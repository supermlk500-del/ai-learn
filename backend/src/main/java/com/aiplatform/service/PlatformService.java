package com.aiplatform.service;

import com.aiplatform.model.CourseModels;
import com.aiplatform.model.UserProfile;

import java.util.List;
import java.util.Map;

public interface PlatformService {
    Map<String, Object> login(String account);
    UserProfile currentUser();
    List<CourseModels.Category> categories();
    List<CourseModels.Course> courses();
    CourseModels.Course course(Long id);
    CourseModels.Chapter chapter(Long id);
    CourseModels.Resource resource(Long id);
    List<CourseModels.Resource> resourcesByType(String type);
    Map<String, Object> dashboard();
    Map<String, Object> videoProgress(Long resourceId);
    Map<String, Object> updateVideoProgress(Long resourceId, int progressPercent, int currentSeconds, int durationSeconds);
    Map<String, Object> completeResource(Long resourceId);
    Map<String, Object> submitQuestion(Long questionId, String answer);
    Map<String, Object> questionExplanation(Long questionId);
    Map<String, Object> launchLab(Long labId);
    Map<String, Object> completeLab(Long labId);
    Map<String, Object> completeGame(Long gameId, int score, int durationSeconds);
    Map<String, Object> completeGame(Long gameId, int score, int durationSeconds, int passScore, String gameSessionId, Long gameVersionId);
    List<Map<String, Object>> ranking();
    List<Map<String, Object>> chat(String content);
    Map<String, Object> adminSummary();
    List<Map<String, Object>> adminTrends();
    List<Map<String, Object>> aiLogs();
}
