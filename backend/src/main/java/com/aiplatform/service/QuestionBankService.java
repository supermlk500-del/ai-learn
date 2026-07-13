package com.aiplatform.service;

import com.aiplatform.security.CurrentUser;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class QuestionBankService {
    private static final Set<String> QUESTION_TYPES = Set.of("SINGLE", "MULTIPLE", "TRUE_FALSE", "FILL_BLANK");
    private static final Set<String> SET_MODES = Set.of("ORDERED", "RANDOM");
    private static final Set<String> STATUSES = Set.of("DRAFT", "PUBLISHED", "DISABLED");

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final AiChatService aiChatService;

    public QuestionBankService(JdbcTemplate jdbc, ObjectMapper objectMapper, AiChatService aiChatService) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.aiChatService = aiChatService;
    }

    public List<Map<String, Object>> questions(Long courseId, Long chapterId, String type, String status, String keyword) {
        StringBuilder sql = new StringBuilder("""
                SELECT q.*, c.title AS course_title, ch.title AS chapter_title
                FROM question_bank q
                LEFT JOIN course c ON c.id = q.course_id
                LEFT JOIN course_chapter ch ON ch.id = q.chapter_id
                WHERE 1 = 1
                """);
        List<Object> args = new ArrayList<>();
        if (courseId != null) {
            sql.append(" AND q.course_id = ?");
            args.add(courseId);
        }
        if (chapterId != null) {
            sql.append(" AND q.chapter_id = ?");
            args.add(chapterId);
        }
        if (type != null && !type.isBlank()) {
            sql.append(" AND q.question_type = ?");
            args.add(normalizeType(type));
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND q.status = ?");
            args.add(normalizeStatus(status));
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(q.question_code) LIKE ? OR LOWER(q.stem) LIKE ? OR LOWER(q.knowledge_points) LIKE ?)");
            String value = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
            args.add(value);
            args.add(value);
            args.add(value);
        }
        sql.append(" ORDER BY q.course_id, q.chapter_id, q.id");
        return jdbc.query(sql.toString(), (rs, rowNum) -> mapQuestion(rs, true), args.toArray());
    }

    public Map<String, Object> question(Long id) {
        List<Map<String, Object>> rows = jdbc.query(
                "SELECT * FROM question_bank WHERE id = ?",
                (rs, rowNum) -> mapQuestion(rs, true),
                id
        );
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("题目不存在");
        }
        return rows.get(0);
    }

    @Transactional
    public Map<String, Object> createQuestion(QuestionRequest request) {
        ValidatedQuestion q = validateQuestion(request);
        jdbc.update("""
                        INSERT INTO question_bank(
                            question_code, course_id, chapter_id, question_type, stem, options_json,
                            correct_answer, explanation, difficulty, experience, knowledge_points,
                            status, created_by, created_at, updated_at
                        ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """,
                q.code(), q.courseId(), q.chapterId(), q.type(), q.stem(), q.optionsJson(),
                q.correctAnswer(), q.explanation(), q.difficulty(), q.experience(), q.knowledgePoints(),
                q.status(), CurrentUser.id().orElse(null)
        );
        Long id = jdbc.queryForObject("SELECT MAX(id) FROM question_bank", Long.class);
        return question(id);
    }

    @Transactional
    public Map<String, Object> updateQuestion(Long id, QuestionRequest request) {
        question(id);
        ValidatedQuestion q = validateQuestion(request);
        jdbc.update("""
                        UPDATE question_bank
                        SET question_code = ?, course_id = ?, chapter_id = ?, question_type = ?, stem = ?,
                            options_json = ?, correct_answer = ?, explanation = ?, difficulty = ?, experience = ?,
                            knowledge_points = ?, status = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                q.code(), q.courseId(), q.chapterId(), q.type(), q.stem(), q.optionsJson(), q.correctAnswer(),
                q.explanation(), q.difficulty(), q.experience(), q.knowledgePoints(), q.status(), id
        );
        return question(id);
    }

    @Transactional
    public Map<String, Object> deleteQuestion(Long id) {
        question(id);
        jdbc.update("DELETE FROM question_session_item WHERE question_id = ?", id);
        jdbc.update("DELETE FROM question_set_question WHERE question_id = ?", id);
        jdbc.update("DELETE FROM question_attempt WHERE question_id = ?", id);
        jdbc.update("DELETE FROM experience_log WHERE source_type = 'QUESTION_ITEM' AND source_id = ?", id);
        jdbc.update("DELETE FROM question_bank WHERE id = ?", id);
        return Map.of("deleted", true, "id", id);
    }

    public List<Map<String, Object>> questionSets() {
        return jdbc.query("""
                        SELECT qs.*, c.title AS course_title, ch.title AS chapter_title,
                               COUNT(qsq.question_id) AS question_count
                        FROM question_set qs
                        JOIN course c ON c.id = qs.course_id
                        LEFT JOIN course_chapter ch ON ch.id = qs.chapter_id
                        LEFT JOIN question_set_question qsq ON qsq.question_set_id = qs.id
                        GROUP BY qs.id, qs.set_code, qs.resource_id, qs.course_id, qs.chapter_id, qs.title,
                                 qs.mode, qs.draw_count, qs.pass_score, qs.status, qs.sort_order,
                                 qs.created_by, qs.created_at, qs.updated_at, c.title, ch.title
                        ORDER BY qs.course_id, qs.sort_order, qs.id
                        """,
                (rs, rowNum) -> mapQuestionSet(rs)
        );
    }

    public Map<String, Object> questionSet(Long id) {
        List<Map<String, Object>> rows = jdbc.query("""
                        SELECT qs.*, c.title AS course_title, ch.title AS chapter_title,
                               COUNT(qsq.question_id) AS question_count
                        FROM question_set qs
                        JOIN course c ON c.id = qs.course_id
                        LEFT JOIN course_chapter ch ON ch.id = qs.chapter_id
                        LEFT JOIN question_set_question qsq ON qsq.question_set_id = qs.id
                        WHERE qs.id = ?
                        GROUP BY qs.id, qs.set_code, qs.resource_id, qs.course_id, qs.chapter_id, qs.title,
                                 qs.mode, qs.draw_count, qs.pass_score, qs.status, qs.sort_order,
                                 qs.created_by, qs.created_at, qs.updated_at, c.title, ch.title
                        """,
                (rs, rowNum) -> mapQuestionSet(rs), id);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("题组不存在");
        }
        Map<String, Object> result = new LinkedHashMap<>(rows.get(0));
        result.put("questionIds", jdbc.queryForList(
                "SELECT question_id FROM question_set_question WHERE question_set_id = ? ORDER BY sort_order, id",
                Long.class,
                id
        ));
        return result;
    }

    @Transactional
    public Map<String, Object> createQuestionSet(QuestionSetRequest request) {
        ValidatedSet set = validateSet(request);
        Long resourceId = createQuestionResource(set.chapterId(), set.title(), set.sortOrder());
        jdbc.update("""
                        INSERT INTO question_set(
                            set_code, resource_id, course_id, chapter_id, title, mode, draw_count,
                            pass_score, status, sort_order, created_by, created_at, updated_at
                        ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """,
                set.code(), resourceId, set.courseId(), set.chapterId(), set.title(), set.mode(),
                set.drawCount(), set.passScore(), set.status(), set.sortOrder(), CurrentUser.id().orElse(null)
        );
        Long id = jdbc.queryForObject("SELECT MAX(id) FROM question_set", Long.class);
        replaceSetQuestions(id, set.questionIds());
        publishLinkedQuestionsIfNeeded(id, set.status());
        return questionSet(id);
    }

    @Transactional
    public Map<String, Object> updateQuestionSet(Long id, QuestionSetRequest request) {
        Map<String, Object> current = questionSet(id);
        ValidatedSet set = validateSet(request);
        Long resourceId = number(current.get("resourceId"));
        jdbc.update("""
                        UPDATE question_set
                        SET set_code = ?, course_id = ?, chapter_id = ?, title = ?, mode = ?, draw_count = ?,
                            pass_score = ?, status = ?, sort_order = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                set.code(), set.courseId(), set.chapterId(), set.title(), set.mode(), set.drawCount(),
                set.passScore(), set.status(), set.sortOrder(), id
        );
        if (resourceId != null) {
            jdbc.update("""
                            UPDATE learning_resource
                            SET chapter_id = ?, title = ?, sort_order = ?, updated_at = CURRENT_TIMESTAMP
                            WHERE id = ?
                            """, set.chapterId(), set.title(), set.sortOrder(), resourceId);
        }
        replaceSetQuestions(id, set.questionIds());
        publishLinkedQuestionsIfNeeded(id, set.status());
        return questionSet(id);
    }

    @Transactional
    public Map<String, Object> deleteQuestionSet(Long id) {
        Map<String, Object> set = questionSet(id);
        Long resourceId = number(set.get("resourceId"));
        List<String> sessions = jdbc.queryForList("SELECT id FROM question_session WHERE question_set_id = ?", String.class, id);
        for (String session : sessions) {
            jdbc.update("DELETE FROM question_session_item WHERE session_id = ?", session);
        }
        jdbc.update("DELETE FROM question_session WHERE question_set_id = ?", id);
        jdbc.update("DELETE FROM question_set_question WHERE question_set_id = ?", id);
        jdbc.update("DELETE FROM question_set WHERE id = ?", id);
        if (resourceId != null) {
            jdbc.update("DELETE FROM user_resource_progress WHERE resource_id = ?", resourceId);
            jdbc.update("DELETE FROM learning_resource WHERE id = ?", resourceId);
        }
        return Map.of("deleted", true, "id", id);
    }

    @Transactional
    public Map<String, Object> startSession(SessionRequest request) {
        Long userId = CurrentUser.id().orElse(null);
        List<Map<String, Object>> selected;
        Long setId = request.questionSetId;
        Long resourceId = request.resourceId;
        String sourceType = "RANDOM";
        int passScore = 60;

        if (resourceId != null || setId != null) {
            Map<String, Object> set = findPublishedSet(resourceId, setId);
            setId = number(set.get("id"));
            resourceId = number(set.get("resourceId"));
            passScore = intValue(set.get("passScore"), 60);
            sourceType = "QUESTION_SET";
            selected = questionsForSet(setId);
            String mode = String.valueOf(set.get("mode"));
            int drawCount = intValue(set.get("drawCount"), 0);
            if ("RANDOM".equals(mode)) {
                Collections.shuffle(selected);
            }
            if (drawCount > 0 && selected.size() > drawCount) {
                selected = new ArrayList<>(selected.subList(0, drawCount));
            }
        } else {
            selected = randomQuestions(request);
            Collections.shuffle(selected);
            int count = Math.max(1, Math.min(request.count == null ? 10 : request.count, 100));
            if (selected.size() > count) {
                selected = new ArrayList<>(selected.subList(0, count));
            }
        }

        if (selected.isEmpty()) {
            throw new IllegalArgumentException("当前筛选条件下没有已发布题目");
        }

        String sessionId = UUID.randomUUID().toString().replace("-", "");
        jdbc.update("""
                        INSERT INTO question_session(
                            id, user_id, question_set_id, resource_id, source_type, total_count,
                            answered_count, correct_count, pass_score, completed, passed, started_at, expires_at
                        ) VALUES(?, ?, ?, ?, ?, ?, 0, 0, ?, FALSE, FALSE, CURRENT_TIMESTAMP, ?)
                        """,
                sessionId, userId, setId, resourceId, sourceType, selected.size(), passScore,
                LocalDateTime.now().plusHours(24)
        );
        int order = 1;
        for (Map<String, Object> question : selected) {
            jdbc.update("""
                            INSERT INTO question_session_item(session_id, question_id, sort_order)
                            VALUES(?, ?, ?)
                            """, sessionId, question.get("id"), order++);
        }
        return session(sessionId);
    }

    public Map<String, Object> session(String sessionId) {
        Map<String, Object> session = sessionRow(sessionId);
        ensureSessionAccess(session);
        if (LocalDateTime.now().isAfter((LocalDateTime) session.get("expiresAt"))) {
            throw new IllegalStateException("本次答题会话已过期，请重新开始");
        }
        List<Map<String, Object>> questions = jdbc.query("""
                        SELECT q.*, i.submitted_answer, i.correct AS item_correct, i.answered_at, i.sort_order AS item_order
                        FROM question_session_item i
                        JOIN question_bank q ON q.id = i.question_id
                        WHERE i.session_id = ?
                        ORDER BY i.sort_order, i.id
                        """,
                (rs, rowNum) -> mapSessionQuestion(rs), sessionId);
        Map<String, Object> result = new LinkedHashMap<>(session);
        result.put("questions", questions);
        return result;
    }

    @Transactional
    public Map<String, Object> submit(String sessionId, Long questionId, AnswerRequest request) {
        Map<String, Object> session = sessionRow(sessionId);
        ensureSessionAccess(session);
        if (Boolean.TRUE.equals(session.get("completed"))) {
            throw new IllegalStateException("本次答题已经完成");
        }
        if (LocalDateTime.now().isAfter((LocalDateTime) session.get("expiresAt"))) {
            throw new IllegalStateException("本次答题会话已过期，请重新开始");
        }
        List<Map<String, Object>> rows = jdbc.query("""
                        SELECT q.*, i.submitted_answer, i.correct AS item_correct, i.answered_at
                        FROM question_session_item i
                        JOIN question_bank q ON q.id = i.question_id
                        WHERE i.session_id = ? AND i.question_id = ?
                        """, (rs, rowNum) -> mapAnswerRow(rs), sessionId, questionId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("题目不属于本次答题会话");
        }
        Map<String, Object> question = rows.get(0);
        if (question.get("answeredAt") != null) {
            return answerResult(sessionId, question, intValue(Boolean.TRUE.equals(question.get("correct")) ? 1 : 0, 0), 0);
        }

        String submitted = request == null || request.answer == null ? "" : request.answer;
        String type = String.valueOf(question.get("questionType"));
        String correctAnswer = String.valueOf(question.get("correctAnswer"));
        boolean correct = isCorrect(type, submitted, correctAnswer);
        jdbc.update("""
                        UPDATE question_session_item
                        SET submitted_answer = ?, correct = ?, answered_at = CURRENT_TIMESTAMP
                        WHERE session_id = ? AND question_id = ?
                        """, submitted, correct, sessionId, questionId);
        jdbc.update("""
                        UPDATE question_session
                        SET answered_count = answered_count + 1,
                            correct_count = correct_count + ?
                        WHERE id = ?
                        """, correct ? 1 : 0, sessionId);

        Long userId = number(session.get("userId"));
        Long resourceId = number(session.get("resourceId"));
        Long questionSetId = number(session.get("questionSetId"));
        if (userId != null) {
            jdbc.update("""
                            INSERT INTO question_attempt(
                                user_id, resource_id, question_id, question_set_id, submitted_answer,
                                correct_answer, correct, score, created_at
                            ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                            """,
                    userId, resourceId == null ? questionId : resourceId, questionId, questionSetId,
                    submitted, correctAnswer, correct, correct ? 100 : 0
            );
        }
        int gained = rewardQuestion(userId, questionId, intValue(question.get("experience"), 0), correct);
        finishSessionIfNeeded(sessionId);
        return answerResult(sessionId, question, correct ? 1 : 0, gained);
    }

    public Map<String, Object> aiExplanation(String sessionId, Long questionId) {
        Long userId = CurrentUser.id().orElseThrow(() -> new IllegalStateException("登录后才能获取 AI 解析"));
        Map<String, Object> session = sessionRow(sessionId);
        ensureSessionAccess(session);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                        SELECT q.stem, q.correct_answer, q.explanation, i.submitted_answer, i.answered_at
                        FROM question_session_item i
                        JOIN question_bank q ON q.id = i.question_id
                        WHERE i.session_id = ? AND i.question_id = ?
                        """, sessionId, questionId);
        if (rows.isEmpty() || value(rows.get(0), "ANSWERED_AT", "answered_at") == null) {
            throw new IllegalStateException("请先提交答案，再获取 AI 解析");
        }
        Map<String, Object> row = rows.get(0);
        return aiChatService.explainQuestion(
                userId,
                questionId,
                stringValue(row, "STEM", "stem"),
                stringValue(row, "SUBMITTED_ANSWER", "submitted_answer"),
                stringValue(row, "CORRECT_ANSWER", "correct_answer"),
                stringValue(row, "EXPLANATION", "explanation")
        );
    }

    private Map<String, Object> answerResult(String sessionId, Map<String, Object> question, int correct, int gained) {
        Map<String, Object> latest = sessionRow(sessionId);
        boolean complete = Boolean.TRUE.equals(latest.get("completed"));
        int total = intValue(latest.get("totalCount"), 1);
        int correctCount = intValue(latest.get("correctCount"), 0);
        int score = Math.round(correctCount * 100f / Math.max(1, total));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("correct", correct == 1);
        result.put("correctAnswer", question.get("correctAnswer"));
        result.put("explanation", question.get("explanation"));
        result.put("experienceGained", gained);
        result.put("answeredCount", latest.get("answeredCount"));
        result.put("totalCount", total);
        result.put("score", score);
        result.put("sessionCompleted", complete);
        result.put("passed", latest.get("passed"));
        result.put("authRequiredForReward", latest.get("userId") == null);
        return result;
    }

    private void finishSessionIfNeeded(String sessionId) {
        Map<String, Object> row = sessionRow(sessionId);
        int answered = intValue(row.get("answeredCount"), 0);
        int total = intValue(row.get("totalCount"), 0);
        int correct = intValue(row.get("correctCount"), 0);
        int passScore = intValue(row.get("passScore"), 60);
        int score = Math.round(correct * 100f / Math.max(1, total));
        boolean finished = answered >= total;
        boolean passed = finished && score >= passScore;
        jdbc.update("""
                        UPDATE question_session
                        SET completed = ?, passed = ?, completed_at = CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE completed_at END
                        WHERE id = ?
                        """, finished, passed, finished, sessionId);

        Long userId = number(row.get("userId"));
        Long resourceId = number(row.get("resourceId"));
        if (userId == null || resourceId == null) {
            return;
        }
        int progress = Math.min(100, Math.round(answered * 100f / Math.max(1, total)));
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user_resource_progress WHERE user_id = ? AND resource_id = ?",
                Long.class, userId, resourceId);
        if (count == null || count == 0) {
            jdbc.update("""
                            INSERT INTO user_resource_progress(
                                user_id, resource_id, progress_percent, completed, rewarded, last_score,
                                completed_at, created_at, updated_at
                            ) VALUES(?, ?, ?, ?, FALSE, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                            """, userId, resourceId, progress, passed, score, passed ? LocalDateTime.now() : null);
        } else {
            jdbc.update("""
                            UPDATE user_resource_progress
                            SET progress_percent = GREATEST(progress_percent, ?),
                                completed = CASE WHEN completed = TRUE THEN TRUE ELSE ? END,
                                last_score = GREATEST(COALESCE(last_score, 0), ?),
                                completed_at = CASE WHEN ? THEN COALESCE(completed_at, CURRENT_TIMESTAMP) ELSE completed_at END,
                                updated_at = CURRENT_TIMESTAMP
                            WHERE user_id = ? AND resource_id = ?
                            """, progress, passed, score, passed, userId, resourceId);
        }
    }

    private int rewardQuestion(Long userId, Long questionId, int configuredExperience, boolean correct) {
        if (!correct || userId == null) {
            return 0;
        }
        Long rewarded = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM experience_log
                        WHERE user_id = ? AND source_type = 'QUESTION_ITEM' AND source_id = ?
                        """, Long.class, userId, questionId);
        if (rewarded != null && rewarded > 0) {
            return 0;
        }
        int amount = configuredExperience;
        if (amount <= 0) {
            List<Integer> values = jdbc.queryForList("""
                            SELECT default_experience FROM experience_reward_rule
                            WHERE resource_type = 'QUESTION' AND enabled = TRUE
                            LIMIT 1
                            """, Integer.class);
            amount = values.isEmpty() ? 10 : values.get(0);
        }
        jdbc.update("""
                        INSERT INTO experience_log(user_id, source_type, source_id, amount, description, created_at)
                        VALUES(?, 'QUESTION_ITEM', ?, ?, '题目首次答对奖励', CURRENT_TIMESTAMP)
                        """, userId, questionId, amount);
        jdbc.update("UPDATE sys_user SET experience = experience + ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?", amount, userId);
        refreshUserLevel(userId);
        return amount;
    }

    private void refreshUserLevel(Long userId) {
        List<Map<String, Object>> levels = jdbc.queryForList("""
                SELECT level, level_name, min_experience
                FROM level_config
                ORDER BY min_experience DESC, level DESC
                """);
        Integer experience = jdbc.queryForObject("SELECT experience FROM sys_user WHERE id = ?", Integer.class, userId);
        int current = experience == null ? 0 : experience;
        for (Map<String, Object> level : levels) {
            if (current >= intValue(value(level, "MIN_EXPERIENCE", "min_experience"), 0)) {
                jdbc.update("UPDATE sys_user SET level = ?, level_name = ? WHERE id = ?",
                        intValue(value(level, "LEVEL", "level"), 1),
                        stringValue(level, "LEVEL_NAME", "level_name"),
                        userId);
                return;
            }
        }
    }

    private Map<String, Object> findPublishedSet(Long resourceId, Long setId) {
        String sql = resourceId != null
                ? "SELECT * FROM question_set WHERE resource_id = ? AND status = 'PUBLISHED'"
                : "SELECT * FROM question_set WHERE id = ? AND status = 'PUBLISHED'";
        Object id = resourceId != null ? resourceId : setId;
        List<Map<String, Object>> rows = jdbc.query(sql, (rs, rowNum) -> mapQuestionSet(rs), id);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("题组不存在或尚未发布");
        }
        return rows.get(0);
    }

    private List<Map<String, Object>> questionsForSet(Long setId) {
        return jdbc.query("""
                        SELECT q.*
                        FROM question_set_question qsq
                        JOIN question_bank q ON q.id = qsq.question_id
                        WHERE qsq.question_set_id = ? AND q.status = 'PUBLISHED'
                        ORDER BY qsq.sort_order, qsq.id
                        """, (rs, rowNum) -> mapQuestion(rs, true), setId);
    }

    private List<Map<String, Object>> randomQuestions(SessionRequest request) {
        StringBuilder sql = new StringBuilder("SELECT * FROM question_bank WHERE status = 'PUBLISHED'");
        List<Object> args = new ArrayList<>();
        if (request.courseId != null) {
            sql.append(" AND course_id = ?");
            args.add(request.courseId);
        }
        if (request.chapterId != null) {
            sql.append(" AND chapter_id = ?");
            args.add(request.chapterId);
        }
        if (request.difficulty != null) {
            sql.append(" AND difficulty = ?");
            args.add(request.difficulty);
        }
        if (request.questionTypes != null && !request.questionTypes.isEmpty()) {
            List<String> types = request.questionTypes.stream().map(this::normalizeType).distinct().toList();
            sql.append(" AND question_type IN (").append(String.join(",", Collections.nCopies(types.size(), "?"))).append(")");
            args.addAll(types);
        }
        return jdbc.query(sql.toString(), (rs, rowNum) -> mapQuestion(rs, true), args.toArray());
    }

    private Map<String, Object> sessionRow(String sessionId) {
        List<Map<String, Object>> rows = jdbc.query("SELECT * FROM question_session WHERE id = ?", (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", rs.getString("id"));
            row.put("userId", nullableLong(rs, "user_id"));
            row.put("questionSetId", nullableLong(rs, "question_set_id"));
            row.put("resourceId", nullableLong(rs, "resource_id"));
            row.put("sourceType", rs.getString("source_type"));
            row.put("totalCount", rs.getInt("total_count"));
            row.put("answeredCount", rs.getInt("answered_count"));
            row.put("correctCount", rs.getInt("correct_count"));
            row.put("passScore", rs.getInt("pass_score"));
            row.put("completed", rs.getBoolean("completed"));
            row.put("passed", rs.getBoolean("passed"));
            row.put("startedAt", rs.getTimestamp("started_at").toLocalDateTime());
            row.put("completedAt", rs.getTimestamp("completed_at") == null ? null : rs.getTimestamp("completed_at").toLocalDateTime());
            row.put("expiresAt", rs.getTimestamp("expires_at").toLocalDateTime());
            return row;
        }, sessionId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("答题会话不存在");
        }
        return rows.get(0);
    }

    private void ensureSessionAccess(Map<String, Object> session) {
        Long owner = number(session.get("userId"));
        Long current = CurrentUser.id().orElse(null);
        if (owner != null && !owner.equals(current)) {
            throw new IllegalStateException("无权访问其他用户的答题会话");
        }
    }

    private Map<String, Object> mapQuestion(ResultSet rs, boolean includeSolution) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getLong("id"));
        row.put("questionCode", rs.getString("question_code"));
        row.put("courseId", nullableLong(rs, "course_id"));
        row.put("chapterId", nullableLong(rs, "chapter_id"));
        row.put("questionType", rs.getString("question_type"));
        row.put("stem", rs.getString("stem"));
        row.put("options", parseOptions(rs.getString("options_json")));
        if (includeSolution) {
            row.put("correctAnswer", rs.getString("correct_answer"));
            row.put("explanation", rs.getString("explanation"));
        }
        row.put("difficulty", rs.getInt("difficulty"));
        row.put("experience", rs.getInt("experience"));
        row.put("knowledgePoints", rs.getString("knowledge_points"));
        row.put("status", rs.getString("status"));
        return row;
    }

    private Map<String, Object> mapSessionQuestion(ResultSet rs) throws SQLException {
        boolean answered = rs.getTimestamp("answered_at") != null;
        Map<String, Object> row = mapQuestion(rs, answered);
        row.put("answered", answered);
        row.put("submittedAnswer", answered ? rs.getString("submitted_answer") : null);
        row.put("correct", answered ? rs.getBoolean("item_correct") : null);
        row.put("blankCount", "FILL_BLANK".equals(row.get("questionType"))
                ? Math.max(1, rs.getString("correct_answer").split(";;", -1).length)
                : 0);
        return row;
    }

    private Map<String, Object> mapAnswerRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = mapQuestion(rs, true);
        row.put("answeredAt", rs.getTimestamp("answered_at"));
        row.put("submittedAnswer", rs.getString("submitted_answer"));
        row.put("correct", rs.getTimestamp("answered_at") == null ? null : rs.getBoolean("item_correct"));
        return row;
    }

    private Map<String, Object> mapQuestionSet(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getLong("id"));
        row.put("setCode", rs.getString("set_code"));
        row.put("resourceId", nullableLong(rs, "resource_id"));
        row.put("courseId", rs.getLong("course_id"));
        row.put("chapterId", nullableLong(rs, "chapter_id"));
        row.put("title", rs.getString("title"));
        row.put("mode", rs.getString("mode"));
        row.put("drawCount", rs.getInt("draw_count"));
        row.put("passScore", rs.getInt("pass_score"));
        row.put("status", rs.getString("status"));
        row.put("sortOrder", rs.getInt("sort_order"));
        try {
            row.put("questionCount", rs.getInt("question_count"));
        } catch (SQLException ignored) {
            // Runtime queries do not include the aggregate column.
        }
        return row;
    }

    private ValidatedQuestion validateQuestion(QuestionRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("题目参数不能为空");
        }
        String code = requiredCode(request.questionCode, "题目编码");
        String type = normalizeType(request.questionType);
        String stem = required(request.stem, "题干");
        String status = normalizeStatus(request.status == null ? "DRAFT" : request.status);
        List<QuestionOption> options = request.options == null ? List.of() : request.options.stream()
                .filter(option -> option != null && option.key != null && option.label != null && !option.label.isBlank())
                .map(option -> new QuestionOption(option.key.trim().toUpperCase(Locale.ROOT), option.label.trim()))
                .toList();
        if (("SINGLE".equals(type) || "MULTIPLE".equals(type)) && options.size() < 2) {
            throw new IllegalArgumentException("单选题和多选题至少需要两个选项");
        }
        String answer = required(request.correctAnswer, "正确答案");
        validateAnswer(type, answer, options);
        try {
            String optionsJson = options.isEmpty() ? null : objectMapper.writeValueAsString(options);
            return new ValidatedQuestion(
                    code, request.courseId, request.chapterId, type, stem, optionsJson, answer.trim(),
                    request.explanation == null ? "" : request.explanation.trim(),
                    clamp(request.difficulty, 1, 5, 1), Math.max(0, request.experience == null ? 0 : request.experience),
                    request.knowledgePoints == null ? "" : request.knowledgePoints.trim(), status
            );
        } catch (Exception ex) {
            throw new IllegalArgumentException("题目选项无法序列化");
        }
    }

    private ValidatedSet validateSet(QuestionSetRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("题组参数不能为空");
        }
        String code = requiredCode(request.setCode, "题组编码");
        if (request.courseId == null || request.chapterId == null) {
            throw new IllegalArgumentException("课程题组必须选择课程和章节");
        }
        String mode = request.mode == null ? "ORDERED" : request.mode.trim().toUpperCase(Locale.ROOT);
        if (!SET_MODES.contains(mode)) {
            throw new IllegalArgumentException("题组模式仅支持 ORDERED 或 RANDOM");
        }
        String status = normalizeStatus(request.status == null ? "DRAFT" : request.status);
        List<Long> ids = request.questionIds == null ? List.of() : request.questionIds.stream().filter(id -> id != null).distinct().toList();
        return new ValidatedSet(
                code, request.courseId, request.chapterId, required(request.title, "题组名称"), mode,
                Math.max(0, request.drawCount == null ? 0 : request.drawCount),
                clamp(request.passScore, 0, 100, 60), status,
                request.sortOrder == null ? 0 : request.sortOrder, ids
        );
    }

    private void validateAnswer(String type, String answer, List<QuestionOption> options) {
        String normalized = answer.trim().toUpperCase(Locale.ROOT);
        Set<String> keys = options.stream().map(option -> option.key).collect(LinkedHashSet::new, Set::add, Set::addAll);
        if ("SINGLE".equals(type) && !keys.contains(normalized)) {
            throw new IllegalArgumentException("单选题正确答案必须是有效选项键");
        }
        if ("MULTIPLE".equals(type)) {
            Set<String> answers = splitSet(normalized, "\\|");
            if (answers.size() < 2 || !keys.containsAll(answers)) {
                throw new IllegalArgumentException("多选题答案使用 A|C 格式，且至少包含两个有效选项");
            }
        }
        if ("TRUE_FALSE".equals(type) && !Set.of("TRUE", "FALSE").contains(normalized)) {
            throw new IllegalArgumentException("判断题答案只能是 TRUE 或 FALSE");
        }
    }

    private boolean isCorrect(String type, String submitted, String correct) {
        if ("MULTIPLE".equals(type)) {
            return splitSet(submitted.toUpperCase(Locale.ROOT), "\\|")
                    .equals(splitSet(correct.toUpperCase(Locale.ROOT), "\\|"));
        }
        if ("FILL_BLANK".equals(type)) {
            String[] submittedBlanks = submitted.split(";;", -1);
            String[] correctBlanks = correct.split(";;", -1);
            if (submittedBlanks.length != correctBlanks.length) {
                return false;
            }
            for (int i = 0; i < correctBlanks.length; i++) {
                String actual = normalizeText(submittedBlanks[i]);
                boolean matched = false;
                for (String alternative : correctBlanks[i].split("\\|")) {
                    if (actual.equals(normalizeText(alternative))) {
                        matched = true;
                        break;
                    }
                }
                if (!matched) {
                    return false;
                }
            }
            return true;
        }
        return normalizeText(submitted).equals(normalizeText(correct));
    }

    private Long createQuestionResource(Long chapterId, String title, int sortOrder) {
        jdbc.update("""
                        INSERT INTO learning_resource(
                            chapter_id, type, title, difficulty, experience, completed, rewarded,
                            sort_order, created_at, updated_at
                        ) VALUES(?, 'QUESTION', ?, 1, 0, FALSE, FALSE, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """, chapterId, title, sortOrder);
        return jdbc.queryForObject("SELECT MAX(id) FROM learning_resource", Long.class);
    }

    private void replaceSetQuestions(Long setId, List<Long> questionIds) {
        jdbc.update("DELETE FROM question_set_question WHERE question_set_id = ?", setId);
        int order = 1;
        for (Long questionId : questionIds) {
            Long count = jdbc.queryForObject("SELECT COUNT(*) FROM question_bank WHERE id = ?", Long.class, questionId);
            if (count == null || count == 0) {
                throw new IllegalArgumentException("题目不存在：" + questionId);
            }
            jdbc.update("""
                            INSERT INTO question_set_question(question_set_id, question_id, sort_order, created_at)
                            VALUES(?, ?, ?, CURRENT_TIMESTAMP)
                            """, setId, questionId, order++);
        }
    }

    private void publishLinkedQuestionsIfNeeded(Long setId, String status) {
        if ("PUBLISHED".equals(status)) {
            jdbc.update("""
                            UPDATE question_bank SET status = 'PUBLISHED', updated_at = CURRENT_TIMESTAMP
                            WHERE id IN (SELECT question_id FROM question_set_question WHERE question_set_id = ?)
                            """, setId);
        }
    }

    private List<QuestionOption> parseOptions(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<QuestionOption>>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String normalizeType(String type) {
        String value = required(type, "题型").toUpperCase(Locale.ROOT);
        if (!QUESTION_TYPES.contains(value)) {
            throw new IllegalArgumentException("题型仅支持 SINGLE、MULTIPLE、TRUE_FALSE、FILL_BLANK");
        }
        return value;
    }

    private String normalizeStatus(String status) {
        String value = required(status, "状态").toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(value)) {
            throw new IllegalArgumentException("状态仅支持 DRAFT、PUBLISHED、DISABLED");
        }
        return value;
    }

    private String requiredCode(String value, String label) {
        String code = required(value, label);
        if (!code.matches("[A-Za-z0-9][A-Za-z0-9._-]{1,99}")) {
            throw new IllegalArgumentException(label + "只能包含字母、数字、点、下划线和短横线");
        }
        return code;
    }

    private String required(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        return value.trim();
    }

    private int clamp(Integer value, int min, int max, int fallback) {
        if (value == null) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    private String normalizeText(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private Set<String> splitSet(String value, String delimiter) {
        Set<String> result = new LinkedHashSet<>();
        if (value == null) {
            return result;
        }
        for (String item : value.split(delimiter)) {
            if (!item.isBlank()) {
                result.add(item.trim());
            }
        }
        return result;
    }

    private Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private Long number(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private int intValue(Object value, int fallback) {
        return value instanceof Number number ? number.intValue() : fallback;
    }

    private Object value(Map<String, Object> row, String upper, String lower) {
        return row.get(upper) == null ? row.get(lower) : row.get(upper);
    }

    private String stringValue(Map<String, Object> row, String upper, String lower) {
        Object value = value(row, upper, lower);
        return value == null ? "" : String.valueOf(value);
    }

    public static class QuestionRequest {
        public String questionCode;
        public Long courseId;
        public Long chapterId;
        public String questionType;
        public String stem;
        public List<QuestionOption> options;
        public String correctAnswer;
        public String explanation;
        public Integer difficulty;
        public Integer experience;
        public String knowledgePoints;
        public String status;
    }

    public static class QuestionOption {
        public String key;
        public String label;

        public QuestionOption() {}

        public QuestionOption(String key, String label) {
            this.key = key;
            this.label = label;
        }
    }

    public static class QuestionSetRequest {
        public String setCode;
        public Long courseId;
        public Long chapterId;
        public String title;
        public String mode;
        public Integer drawCount;
        public Integer passScore;
        public String status;
        public Integer sortOrder;
        public List<Long> questionIds;
    }

    public static class SessionRequest {
        public Long resourceId;
        public Long questionSetId;
        public Long courseId;
        public Long chapterId;
        public List<String> questionTypes;
        public Integer difficulty;
        public Integer count;
    }

    public static class AnswerRequest {
        public String answer;
    }

    private record ValidatedQuestion(
            String code, Long courseId, Long chapterId, String type, String stem, String optionsJson,
            String correctAnswer, String explanation, int difficulty, int experience,
            String knowledgePoints, String status
    ) {}

    private record ValidatedSet(
            String code, Long courseId, Long chapterId, String title, String mode, int drawCount,
            int passScore, String status, int sortOrder, List<Long> questionIds
    ) {}
}
