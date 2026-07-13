package com.aiplatform.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class AiChatService {
    private final JdbcTemplate jdbc;
    private final RestClient restClient;
    private final String apiKey;
    private final String model;

    public AiChatService(
            JdbcTemplate jdbc,
            @Value("${app.kimi.api-key:}") String apiKey,
            @Value("${app.kimi.base-url:https://api.moonshot.ai/v1}") String baseUrl,
            @Value("${app.kimi.model:moonshot-v1-8k}") String model
    ) {
        this.jdbc = jdbc;
        this.apiKey = apiKey;
        this.model = model;
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    public List<Map<String, Object>> chat(Long conversationId, Long userId, String content) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("消息内容不能为空");
        }
        if (content.length() > 4000) {
            throw new IllegalArgumentException("单条 AI 消息不能超过 4000 个字符");
        }
        ensureConversation(userId, conversationId);
        jdbc.update(
                "INSERT INTO ai_message(conversation_id, user_id, role, content) VALUES(?, ?, 'USER', ?)",
                conversationId,
                userId,
                content
        );

        Instant start = Instant.now();
        String status = "SUCCESS";
        String answer;
        String errorMessage = null;
        int promptTokens = estimateTokens(content);
        int completionTokens = 0;
        String activeModel = setting("ai.model", model);

        try {
            answer = callKimi(content);
            completionTokens = estimateTokens(answer);
        } catch (RuntimeException ex) {
            if (!settingBoolean("ai.fallback_enabled", true)) {
                throw ex;
            }
            status = "FALLBACK";
            errorMessage = truncate(ex.getMessage(), 500);
            answer = fallbackAnswer(content);
            completionTokens = estimateTokens(answer);
        }

        long latencyMs = Duration.between(start, Instant.now()).toMillis();
        updateConversationTitleIfNeeded(conversationId, content);
        jdbc.update(
                "INSERT INTO ai_message(conversation_id, user_id, role, content) VALUES(?, ?, 'ASSISTANT', ?)",
                conversationId,
                userId,
                answer
        );
        jdbc.update("""
                        INSERT INTO ai_call_log(user_id, conversation_id, feature, provider, model, request_preview, response_preview, status, latency_ms, prompt_tokens, completion_tokens, error_message)
                        VALUES(?, ?, 'CHAT', 'KIMI', ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                userId,
                conversationId,
                activeModel,
                truncate(content, 500),
                truncate(answer, 500),
                status,
                latencyMs,
                promptTokens,
                completionTokens,
                errorMessage
        );

        return messages(conversationId, userId);
    }

    public List<Map<String, Object>> conversations(Long userId) {
        ensureDefaultConversation(userId);
        return jdbc.query("""
                        SELECT id, title, updated_at
                        FROM ai_conversation
                        WHERE user_id = ?
                        ORDER BY updated_at DESC, id DESC
                        """,
                (rs, rowNum) -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("title", rs.getString("title"));
                    row.put("updatedAt", String.valueOf(rs.getTimestamp("updated_at")));
                    return row;
                },
                userId
        );
    }

    public Map<String, Object> createConversation(Long userId, String title) {
        String normalizedTitle = title == null || title.isBlank() ? "新的 AI 学习对话" : truncate(title.trim(), 80);
        jdbc.update("""
                        INSERT INTO ai_conversation(user_id, title, created_at, updated_at)
                        VALUES(?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """,
                userId,
                normalizedTitle
        );
        Long id = jdbc.queryForObject("SELECT MAX(id) FROM ai_conversation WHERE user_id = ?", Long.class, userId);
        return Map.of("id", id, "title", normalizedTitle);
    }

    public List<Map<String, Object>> messages(Long conversationId, Long userId) {
        ensureConversation(userId, conversationId);
        return jdbc.query(
                "SELECT role, content FROM ai_message WHERE conversation_id = ? AND user_id = ? ORDER BY id",
                (rs, rowNum) -> Map.of("role", rs.getString("role"), "content", rs.getString("content")),
                conversationId,
                userId
        );
    }

    @Transactional
    public Map<String, Object> deleteConversation(Long conversationId, Long userId) {
        ensureConversation(userId, conversationId);
        jdbc.update("DELETE FROM ai_message WHERE conversation_id = ? AND user_id = ?", conversationId, userId);
        jdbc.update("DELETE FROM ai_call_log WHERE conversation_id = ? AND user_id = ?", conversationId, userId);
        jdbc.update("DELETE FROM ai_conversation WHERE id = ? AND user_id = ?", conversationId, userId);
        return Map.of("deleted", true, "id", conversationId);
    }

    public Map<String, Object> explainQuestion(
            Long userId,
            Long resourceId,
            String questionStem,
            String submittedAnswer,
            String correctAnswer,
            String baseExplanation
    ) {
        Long conversationId = ensureDefaultConversation(userId);
        String prompt = "你是一名面向计算机初学者的 AI 教师。请用简洁中文解析下面的单选题，说明正确答案为什么成立，并指出学生答案的关键误区。"
                + "\n题目：" + questionStem
                + "\n学生答案：" + submittedAnswer
                + "\n正确答案：" + correctAnswer
                + "\n课程解析：" + (baseExplanation == null ? "" : baseExplanation);
        Instant start = Instant.now();
        String status = "SUCCESS";
        String answer;
        String errorMessage = null;
        String activeModel = setting("ai.model", model);
        try {
            answer = callKimi(prompt);
        } catch (RuntimeException ex) {
            if (!settingBoolean("ai.fallback_enabled", true)) {
                throw ex;
            }
            status = "FALLBACK";
            errorMessage = truncate(ex.getMessage(), 500);
            answer = "正确答案是 " + correctAnswer + "。"
                    + (baseExplanation == null || baseExplanation.isBlank()
                    ? "请结合本章视频和实验重新梳理这个知识点。"
                    : baseExplanation);
        }
        long latencyMs = Duration.between(start, Instant.now()).toMillis();
        jdbc.update("""
                        INSERT INTO ai_call_log(user_id, conversation_id, feature, provider, model, request_preview, response_preview, status, latency_ms, prompt_tokens, completion_tokens, error_message)
                        VALUES(?, ?, 'QUESTION_EXPLANATION', 'KIMI', ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                userId,
                conversationId,
                activeModel,
                truncate("题目#" + resourceId + " " + questionStem, 500),
                truncate(answer, 500),
                status,
                latencyMs,
                estimateTokens(prompt),
                estimateTokens(answer),
                errorMessage
        );
        return Map.of(
                "resourceId", resourceId,
                "correctAnswer", correctAnswer,
                "explanation", answer,
                "provider", "KIMI",
                "status", status
        );
    }

    public List<Map<String, Object>> logs() {
        return jdbc.query("""
                        SELECT l.*, u.nickname
                        FROM ai_call_log l
                        LEFT JOIN sys_user u ON u.id = l.user_id
                        ORDER BY l.created_at DESC, l.id DESC
                        LIMIT 100
                        """,
                (rs, rowNum) -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("user", rs.getString("nickname") == null ? "游客" : rs.getString("nickname"));
                    row.put("feature", rs.getString("feature"));
                    row.put("provider", rs.getString("provider"));
                    row.put("model", rs.getString("model"));
                    row.put("status", rs.getString("status"));
                    row.put("latencyMs", rs.getLong("latency_ms"));
                    row.put("tokens", rs.getInt("prompt_tokens") + rs.getInt("completion_tokens"));
                    row.put("requestPreview", rs.getString("request_preview"));
                    row.put("responsePreview", rs.getString("response_preview"));
                    row.put("errorMessage", rs.getString("error_message"));
                    return row;
                });
    }

    public Map<String, Object> summary() {
        Map<String, Object> result = new HashMap<>();
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM ai_call_log", Long.class);
        Long success = jdbc.queryForObject("SELECT COUNT(*) FROM ai_call_log WHERE status = 'SUCCESS'", Long.class);
        Long fallback = jdbc.queryForObject("SELECT COUNT(*) FROM ai_call_log WHERE status = 'FALLBACK'", Long.class);
        Double averageLatency = jdbc.queryForObject("SELECT COALESCE(AVG(latency_ms), 0) FROM ai_call_log", Double.class);
        Long tokenTotal = jdbc.queryForObject("SELECT COALESCE(SUM(prompt_tokens + completion_tokens), 0) FROM ai_call_log", Long.class);
        result.put("total", total == null ? 0 : total);
        result.put("success", success == null ? 0 : success);
        result.put("fallback", fallback == null ? 0 : fallback);
        result.put("averageLatencyMs", averageLatency == null ? 0 : Math.round(averageLatency));
        result.put("tokenTotal", tokenTotal == null ? 0 : tokenTotal);
        result.put("byFeature", jdbc.query("""
                        SELECT feature, COUNT(*) AS call_count
                        FROM ai_call_log
                        GROUP BY feature
                        ORDER BY call_count DESC
                        """, (rs, rowNum) -> Map.of(
                        "feature", rs.getString("feature"),
                        "count", rs.getLong("call_count")
                )));
        return result;
    }

    private Long ensureDefaultConversation(Long userId) {
        List<Long> ids = jdbc.queryForList(
                "SELECT id FROM ai_conversation WHERE user_id = ? ORDER BY updated_at DESC, id DESC LIMIT 1",
                Long.class,
                userId
        );
        if (!ids.isEmpty()) {
            return ids.get(0);
        }
        return ((Number) createConversation(userId, "课程 AI 助手").get("id")).longValue();
    }

    private void ensureConversation(Long userId, Long conversationId) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_conversation WHERE id = ? AND user_id = ?",
                Long.class,
                conversationId,
                userId
        );
        if (count == null || count == 0) {
            throw new IllegalArgumentException("AI 会话不存在或无权访问");
        }
    }

    private void updateConversationTitleIfNeeded(Long conversationId, String content) {
        Map<String, Object> row = jdbc.queryForMap("SELECT title FROM ai_conversation WHERE id = ?", conversationId);
        String currentTitle = String.valueOf(row.get("TITLE") == null ? row.get("title") : row.get("TITLE"));
        String nextTitle = truncate(content == null || content.isBlank() ? "新的 AI 学习对话" : content.trim(), 30);
        if ("课程 AI 助手".equals(currentTitle) || "新的 AI 学习对话".equals(currentTitle)) {
            jdbc.update("UPDATE ai_conversation SET title = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?", nextTitle, conversationId);
        } else {
            jdbc.update("UPDATE ai_conversation SET updated_at = CURRENT_TIMESTAMP WHERE id = ?", conversationId);
        }
    }

    private String callKimi(String content) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("KIMI_API_KEY 未配置，已使用本地教学兜底回复");
        }

        Map<String, Object> body = Map.of(
                "model", setting("ai.model", model),
                "messages", List.of(
                        Map.of(
                                "role", "system",
                                "content", "你是 Python AI 编程学习平台的教学助手。回答要面向初学者，优先结合课程、视频、题目、Notebook 实验和游戏化练习给出建议。"
                        ),
                        Map.of("role", "user", "content", content)
                ),
                "temperature", 0.3
        );

        try {
            Map<?, ?> response = restClient.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + apiKey)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            return extractContent(response);
        } catch (RestClientException ex) {
            throw new IllegalStateException("Kimi API 调用失败：" + ex.getMessage(), ex);
        }
    }

    private String extractContent(Map<?, ?> response) {
        if (response == null) {
            throw new IllegalStateException("Kimi API 返回为空");
        }
        Object choicesObject = response.get("choices");
        if (!(choicesObject instanceof List<?> choices) || choices.isEmpty()) {
            throw new IllegalStateException("Kimi API 返回缺少 choices");
        }
        Object firstObject = choices.get(0);
        if (!(firstObject instanceof Map<?, ?> first)) {
            throw new IllegalStateException("Kimi API 返回格式异常");
        }
        Object messageObject = first.get("message");
        if (!(messageObject instanceof Map<?, ?> message)) {
            throw new IllegalStateException("Kimi API 返回缺少 message");
        }
        Object content = message.get("content");
        if (content == null || String.valueOf(content).isBlank()) {
            throw new IllegalStateException("Kimi API 返回内容为空");
        }
        return String.valueOf(content);
    }

    private String fallbackAnswer(String content) {
        if (content.contains("CNN") || content.contains("卷积")) {
            return "可以把 CNN 理解成会自动找图像局部特征的模型。建议先看课程里的卷积与池化视频，再进入 CNNImage.ipynb 观察卷积核如何提取边缘和纹理，最后完成图像分类小游戏巩固概念。";
        }
        if (content.contains("损失") || content.contains("梯度")) {
            return "损失函数衡量预测和真实结果之间的差距，梯度下降负责沿着损失变小的方向调整参数。你可以先完成损失函数讲解视频，再用 gradient_descent.ipynb 观察参数如何一步步靠近更优解。";
        }
        return "建议按课程主线学习：先看配套视频建立直觉，再做题检查概念，接着进入 Notebook 运行代码，最后用小游戏完成巩固。当前环境未配置 KIMI_API_KEY，所以这里返回本地教学兜底回复。";
    }

    private int estimateTokens(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        return Math.max(1, text.length() / 2);
    }

    private String setting(String key, String fallback) {
        try {
            List<String> values = jdbc.queryForList(
                    "SELECT setting_value FROM system_setting WHERE setting_key = ?",
                    String.class,
                    key
            );
            return values.isEmpty() || values.get(0) == null || values.get(0).isBlank() ? fallback : values.get(0);
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private boolean settingBoolean(String key, boolean fallback) {
        return Boolean.parseBoolean(setting(key, String.valueOf(fallback)));
    }

    private String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength);
    }
}
