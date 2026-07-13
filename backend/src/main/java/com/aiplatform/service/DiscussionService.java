package com.aiplatform.service;

import com.aiplatform.security.CurrentUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class DiscussionService {
    private final JdbcTemplate jdbc;

    public DiscussionService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> topics(Long courseId) {
        String sql = """
                SELECT t.id, t.course_id, c.title AS course_title, t.user_id, u.nickname AS author,
                       t.title, t.content, t.pinned, t.reply_count, t.last_reply_at, t.created_at, t.updated_at
                FROM discussion_topic t
                JOIN sys_user u ON u.id = t.user_id
                JOIN course c ON c.id = t.course_id
                WHERE (? IS NULL OR t.course_id = ?)
                ORDER BY t.pinned DESC, COALESCE(t.last_reply_at, t.created_at) DESC, t.id DESC
                """;
        return jdbc.query(sql, (rs, rowNum) -> {
            Map<String, Object> row = new HashMap<>();
            row.put("id", rs.getLong("id"));
            row.put("courseId", rs.getLong("course_id"));
            row.put("courseTitle", rs.getString("course_title"));
            row.put("userId", rs.getLong("user_id"));
            row.put("author", rs.getString("author"));
            row.put("title", rs.getString("title"));
            row.put("content", rs.getString("content"));
            row.put("pinned", rs.getBoolean("pinned"));
            row.put("replyCount", rs.getInt("reply_count"));
            row.put("lastReplyAt", timestampValue(rs.getTimestamp("last_reply_at")));
            row.put("createdAt", timestampValue(rs.getTimestamp("created_at")));
            row.put("updatedAt", timestampValue(rs.getTimestamp("updated_at")));
            return row;
        }, courseId, courseId);
    }

    public Map<String, Object> topic(Long id) {
        List<Map<String, Object>> rows = jdbc.query("""
                        SELECT t.id, t.course_id, c.title AS course_title, t.user_id, u.nickname AS author,
                               t.title, t.content, t.pinned, t.reply_count, t.last_reply_at, t.created_at, t.updated_at
                        FROM discussion_topic t
                        JOIN sys_user u ON u.id = t.user_id
                        JOIN course c ON c.id = t.course_id
                        WHERE t.id = ?
                        """,
                (rs, rowNum) -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("courseId", rs.getLong("course_id"));
                    row.put("courseTitle", rs.getString("course_title"));
                    row.put("userId", rs.getLong("user_id"));
                    row.put("author", rs.getString("author"));
                    row.put("title", rs.getString("title"));
                    row.put("content", rs.getString("content"));
                    row.put("pinned", rs.getBoolean("pinned"));
                    row.put("replyCount", rs.getInt("reply_count"));
                    row.put("lastReplyAt", timestampValue(rs.getTimestamp("last_reply_at")));
                    row.put("createdAt", timestampValue(rs.getTimestamp("created_at")));
                    row.put("updatedAt", timestampValue(rs.getTimestamp("updated_at")));
                    return row;
                },
                id
        );
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("讨论主题不存在");
        }
        Map<String, Object> topic = rows.get(0);
        topic.put("replies", replies(id));
        return topic;
    }

    @Transactional
    public Map<String, Object> createTopic(TopicRequest request) {
        Long userId = currentUserId();
        validateTopic(request);
        jdbc.update("""
                        INSERT INTO discussion_topic(course_id, user_id, title, content, pinned, reply_count, created_at, updated_at)
                        VALUES(?, ?, ?, ?, FALSE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """,
                request.courseId,
                userId,
                request.title.trim(),
                request.content.trim()
        );
        Long id = jdbc.queryForObject("SELECT MAX(id) FROM discussion_topic WHERE user_id = ?", Long.class, userId);
        return topic(id);
    }

    @Transactional
    public Map<String, Object> reply(Long topicId, ReplyRequest request) {
        Long userId = currentUserId();
        if (request.content == null || request.content.isBlank()) {
            throw new IllegalArgumentException("回复内容不能为空");
        }
        Long topicCount = jdbc.queryForObject("SELECT COUNT(*) FROM discussion_topic WHERE id = ?", Long.class, topicId);
        if (topicCount == null || topicCount == 0) {
            throw new IllegalArgumentException("讨论主题不存在");
        }
        jdbc.update("""
                        INSERT INTO discussion_reply(topic_id, user_id, content, created_at)
                        VALUES(?, ?, ?, CURRENT_TIMESTAMP)
                        """,
                topicId,
                userId,
                request.content.trim()
        );
        jdbc.update("""
                        UPDATE discussion_topic
                        SET reply_count = reply_count + 1,
                            last_reply_at = CURRENT_TIMESTAMP,
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                topicId
        );
        return topic(topicId);
    }

    private List<Map<String, Object>> replies(Long topicId) {
        return jdbc.query("""
                        SELECT r.id, r.topic_id, r.user_id, u.nickname AS author, r.content, r.created_at
                        FROM discussion_reply r
                        JOIN sys_user u ON u.id = r.user_id
                        WHERE r.topic_id = ?
                        ORDER BY r.created_at ASC, r.id ASC
                        """,
                (rs, rowNum) -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("topicId", rs.getLong("topic_id"));
                    row.put("userId", rs.getLong("user_id"));
                    row.put("author", rs.getString("author"));
                    row.put("content", rs.getString("content"));
                    row.put("createdAt", timestampValue(rs.getTimestamp("created_at")));
                    return row;
                },
                topicId
        );
    }

    private Long currentUserId() {
        return CurrentUser.id().orElseThrow(() -> new IllegalStateException("请先登录"));
    }

    private void validateTopic(TopicRequest request) {
        if (request.courseId == null) {
            throw new IllegalArgumentException("请选择课程");
        }
        if (request.title == null || request.title.isBlank()) {
            throw new IllegalArgumentException("标题不能为空");
        }
        if (request.content == null || request.content.isBlank()) {
            throw new IllegalArgumentException("内容不能为空");
        }
        Long courseCount = jdbc.queryForObject("SELECT COUNT(*) FROM course WHERE id = ?", Long.class, request.courseId);
        if (courseCount == null || courseCount == 0) {
            throw new IllegalArgumentException("课程不存在");
        }
    }

    private String timestampValue(Timestamp timestamp) {
        return timestamp == null ? "" : timestamp.toString();
    }

    public static class TopicRequest {
        public Long courseId;
        public String title;
        public String content;
    }

    public static class ReplyRequest {
        public String content;
    }
}
