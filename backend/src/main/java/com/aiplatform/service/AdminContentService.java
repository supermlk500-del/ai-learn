package com.aiplatform.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class AdminContentService {
    private final JdbcTemplate jdbc;

    public AdminContentService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> categories() {
        return jdbc.queryForList("SELECT * FROM tech_category ORDER BY sort_order, id");
    }

    public List<Map<String, Object>> users() {
        return jdbc.query("""
                        SELECT
                            u.id,
                            u.nickname,
                            u.phone,
                            u.qq,
                            u.school,
                            u.college,
                            u.role,
                            u.level,
                            u.level_name,
                            u.experience,
                            u.last_login_at,
                            (
                                SELECT COUNT(*)
                                FROM user_resource_progress p
                                WHERE p.user_id = u.id AND p.completed = TRUE
                            ) AS completed_resources,
                            (
                                SELECT COUNT(*)
                                FROM ai_call_log l
                                WHERE l.user_id = u.id
                            ) AS ai_calls,
                            (
                                SELECT c.title
                                FROM user_resource_progress p
                                JOIN learning_resource r ON r.id = p.resource_id
                                JOIN course_chapter ch ON ch.id = r.chapter_id
                                JOIN course c ON c.id = ch.course_id
                                WHERE p.user_id = u.id
                                ORDER BY p.updated_at DESC
                                LIMIT 1
                            ) AS last_course
                        FROM sys_user u
                        WHERE u.role = 'STUDENT'
                        ORDER BY u.experience DESC, u.id
                        """,
                (rs, rowNum) -> Map.ofEntries(
                        Map.entry("id", rs.getLong("id")),
                        Map.entry("nickname", rs.getString("nickname")),
                        Map.entry("phone", maskPhone(rs.getString("phone"))),
                        Map.entry("qq", safe(rs.getString("qq"))),
                        Map.entry("school", safe(rs.getString("school"))),
                        Map.entry("college", safe(rs.getString("college"))),
                        Map.entry("role", rs.getString("role")),
                        Map.entry("level", "Lv." + rs.getInt("level")),
                        Map.entry("levelName", safe(rs.getString("level_name"))),
                        Map.entry("experience", rs.getInt("experience")),
                        Map.entry("completedResources", rs.getLong("completed_resources")),
                        Map.entry("aiCalls", rs.getLong("ai_calls")),
                        Map.entry("lastCourse", safe(rs.getString("last_course"))),
                        Map.entry("lastLoginAt", safe(rs.getString("last_login_at")))
                )
        );
    }

    public Map<String, Object> userLearningDetail(Long userId) {
        Map<String, Object> result = new HashMap<>();
        Map<String, Object> user = jdbc.queryForMap("""
                        SELECT id, nickname, phone, qq, school, college, role, level, level_name, experience, last_login_at
                        FROM sys_user
                        WHERE id = ? AND role = 'STUDENT'
                        """,
                userId
        );
        result.put("user", Map.ofEntries(
                Map.entry("id", value(user, "ID", "id")),
                Map.entry("nickname", safe(String.valueOf(value(user, "NICKNAME", "nickname")))),
                Map.entry("phone", maskPhone(String.valueOf(value(user, "PHONE", "phone")))),
                Map.entry("qq", safe(String.valueOf(value(user, "QQ", "qq")))),
                Map.entry("school", safe(String.valueOf(value(user, "SCHOOL", "school")))),
                Map.entry("college", safe(String.valueOf(value(user, "COLLEGE", "college")))),
                Map.entry("role", safe(String.valueOf(value(user, "ROLE", "role")))),
                Map.entry("level", "Lv." + value(user, "LEVEL", "level")),
                Map.entry("levelName", safe(String.valueOf(value(user, "LEVEL_NAME", "level_name")))),
                Map.entry("experience", value(user, "EXPERIENCE", "experience")),
                Map.entry("lastLoginAt", safe(String.valueOf(value(user, "LAST_LOGIN_AT", "last_login_at"))))
        ));
        result.put("stats", Map.ofEntries(
                Map.entry("completedResources", countUser(userId, "SELECT COUNT(*) FROM user_resource_progress WHERE user_id = ? AND completed = TRUE")),
                Map.entry("rewardedResources", countUser(userId, "SELECT COUNT(*) FROM user_resource_progress WHERE user_id = ? AND rewarded = TRUE")),
                Map.entry("completedVideos", countCompletedType(userId, "VIDEO")),
                Map.entry("completedQuestions", countCompletedType(userId, "QUESTION")),
                Map.entry("completedLabs", countCompletedType(userId, "LAB")),
                Map.entry("completedGames", countCompletedType(userId, "GAME")),
                Map.entry("completedCodes", countCompletedType(userId, "CODE")),
                Map.entry("questionAttempts", countUser(userId, "SELECT COUNT(*) FROM question_attempt WHERE user_id = ?")),
                Map.entry("correctAnswers", countUser(userId, "SELECT COUNT(*) FROM question_attempt WHERE user_id = ? AND correct = TRUE")),
                Map.entry("gameAttempts", countUser(userId, "SELECT COUNT(*) FROM game_attempt WHERE user_id = ?")),
                Map.entry("aiCalls", countUser(userId, "SELECT COUNT(*) FROM ai_call_log WHERE user_id = ?"))
        ));
        result.put("courseProgress", courseProgress(userId));
        result.put("recentCompleted", recentCompleted(userId));
        result.put("experienceLogs", experienceLogs(userId));
        result.put("questionAttempts", questionAttempts(userId));
        result.put("gameAttempts", gameAttempts(userId));
        return result;
    }

    @Transactional
    public Map<String, Object> deleteUser(Long userId) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE id = ? AND role = 'STUDENT'", Long.class, userId);
        if (count == null || count == 0) {
            throw new IllegalArgumentException("学生用户不存在");
        }
        String qq = jdbc.queryForObject("SELECT qq FROM sys_user WHERE id = ?", String.class, userId);
        jdbc.update("DELETE FROM discussion_reply WHERE topic_id IN (SELECT id FROM discussion_topic WHERE user_id = ?)", userId);
        jdbc.update("DELETE FROM discussion_reply WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM discussion_topic WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM ai_message WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM ai_call_log WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM ai_conversation WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM jupyter_lab_session WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM question_session_item WHERE session_id IN (SELECT id FROM question_session WHERE user_id = ?)", userId);
        jdbc.update("DELETE FROM question_session WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM game_attempt WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM game_session WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM question_attempt WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM experience_log WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM user_resource_progress WHERE user_id = ?", userId);
        jdbc.update("UPDATE file_resource SET created_by = NULL WHERE created_by = ?", userId);
        if (qq != null && !qq.isBlank()) {
            jdbc.update("DELETE FROM email_verification_code WHERE qq = ?", qq);
        }
        jdbc.update("DELETE FROM sys_user WHERE id = ?", userId);
        return Map.of("deleted", true, "id", userId);
    }

    public Map<String, Object> createCategory(CategoryRequest request) {
        jdbc.update("""
                        INSERT INTO tech_category(name, parent_id, level_required, sort_order, created_at, updated_at)
                        VALUES(?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """,
                request.name,
                request.parentId,
                request.levelRequired == null ? 1 : request.levelRequired,
                request.sortOrder == null ? 0 : request.sortOrder
        );
        return latest("tech_category");
    }

    public Map<String, Object> updateCategory(Long id, CategoryRequest request) {
        jdbc.update("""
                        UPDATE tech_category
                        SET name = COALESCE(?, name),
                            parent_id = ?,
                            level_required = COALESCE(?, level_required),
                            sort_order = COALESCE(?, sort_order),
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                request.name,
                request.parentId,
                request.levelRequired,
                request.sortOrder,
                id
        );
        return byId("tech_category", id);
    }

    public List<Map<String, Object>> courses() {
        return jdbc.queryForList("SELECT * FROM course ORDER BY sort_order, id");
    }

    public Map<String, Object> createCourse(CourseRequest request) {
        String categoryName = categoryName(request.categoryId);
        String courseCode = requiredContentCode(request.courseCode, "课程编码");
        jdbc.update("""
                        INSERT INTO course(course_code, category_id, category_name, title, description, difficulty, progress, total_experience, sort_order, created_at, updated_at)
                        VALUES(?, ?, ?, ?, ?, ?, 0, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """,
                courseCode,
                request.categoryId,
                categoryName,
                request.title,
                request.description,
                request.difficulty == null ? 1 : request.difficulty,
                request.totalExperience == null ? 0 : request.totalExperience,
                request.sortOrder == null ? 0 : request.sortOrder
        );
        return latest("course");
    }

    public Map<String, Object> updateCourse(Long id, CourseRequest request) {
        Long categoryId = request.categoryId == null ? currentLong("course", id, "category_id") : request.categoryId;
        String categoryName = categoryName(categoryId);
        String courseCode = request.courseCode == null
                ? currentString("course", id, "course_code")
                : requiredContentCode(request.courseCode, "课程编码");
        jdbc.update("""
                        UPDATE course
                        SET course_code = ?,
                            category_id = ?,
                            category_name = ?,
                            title = COALESCE(?, title),
                            description = COALESCE(?, description),
                            difficulty = COALESCE(?, difficulty),
                            total_experience = COALESCE(?, total_experience),
                            sort_order = COALESCE(?, sort_order),
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                courseCode,
                categoryId,
                categoryName,
                request.title,
                request.description,
                request.difficulty,
                request.totalExperience,
                request.sortOrder,
                id
        );
        return byId("course", id);
    }

    public List<Map<String, Object>> chapters(Long courseId) {
        if (courseId == null) {
            return jdbc.queryForList("SELECT * FROM course_chapter ORDER BY course_id, sort_order, id");
        }
        return jdbc.queryForList("SELECT * FROM course_chapter WHERE course_id = ? ORDER BY sort_order, id", courseId);
    }

    public Map<String, Object> createChapter(ChapterRequest request) {
        String chapterCode = requiredContentCode(request.chapterCode, "章节编码");
        jdbc.update("""
                        INSERT INTO course_chapter(chapter_code, course_id, title, description, progress, sort_order, created_at, updated_at)
                        VALUES(?, ?, ?, ?, 0, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """,
                chapterCode,
                request.courseId,
                request.title,
                request.description,
                request.sortOrder == null ? 0 : request.sortOrder
        );
        return latest("course_chapter");
    }

    public Map<String, Object> updateChapter(Long id, ChapterRequest request) {
        String chapterCode = request.chapterCode == null
                ? currentString("course_chapter", id, "chapter_code")
                : requiredContentCode(request.chapterCode, "章节编码");
        jdbc.update("""
                        UPDATE course_chapter
                        SET chapter_code = ?,
                            course_id = COALESCE(?, course_id),
                            title = COALESCE(?, title),
                            description = COALESCE(?, description),
                            sort_order = COALESCE(?, sort_order),
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                chapterCode,
                request.courseId,
                request.title,
                request.description,
                request.sortOrder,
                id
        );
        return byId("course_chapter", id);
    }

    public List<Map<String, Object>> resources(String type, Long chapterId) {
        List<Map<String, Object>> rows;
        if (type != null && chapterId != null) {
            rows = jdbc.queryForList("SELECT * FROM learning_resource WHERE type = ? AND chapter_id = ? ORDER BY sort_order, id", type, chapterId);
            enrichQuestionRows(rows);
            return rows;
        }
        if (type != null) {
            rows = jdbc.queryForList("SELECT * FROM learning_resource WHERE type = ? ORDER BY chapter_id, sort_order, id", type);
            enrichQuestionRows(rows);
            return rows;
        }
        if (chapterId != null) {
            rows = jdbc.queryForList("SELECT * FROM learning_resource WHERE chapter_id = ? ORDER BY sort_order, id", chapterId);
            enrichQuestionRows(rows);
            return rows;
        }
        rows = jdbc.queryForList("SELECT * FROM learning_resource ORDER BY chapter_id, sort_order, id");
        enrichQuestionRows(rows);
        return rows;
    }

    public List<Map<String, Object>> levels() {
        return jdbc.queryForList("SELECT * FROM level_config ORDER BY sort_order, level");
    }

    public Map<String, Object> createLevel(LevelRequest request) {
        jdbc.update("""
                        INSERT INTO level_config(level, level_name, min_experience, badge_color, description, sort_order, created_at, updated_at)
                        VALUES(?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """,
                request.level,
                request.levelName,
                request.minExperience == null ? 0 : request.minExperience,
                request.badgeColor == null || request.badgeColor.isBlank() ? "blue" : request.badgeColor,
                request.description,
                request.sortOrder == null ? 0 : request.sortOrder
        );
        return latest("level_config");
    }

    public Map<String, Object> updateLevel(Long id, LevelRequest request) {
        jdbc.update("""
                        UPDATE level_config
                        SET level = COALESCE(?, level),
                            level_name = COALESCE(?, level_name),
                            min_experience = COALESCE(?, min_experience),
                            badge_color = COALESCE(?, badge_color),
                            description = COALESCE(?, description),
                            sort_order = COALESCE(?, sort_order),
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                request.level,
                request.levelName,
                request.minExperience,
                request.badgeColor,
                request.description,
                request.sortOrder,
                id
        );
        refreshAllUserLevels();
        return byId("level_config", id);
    }

    public List<Map<String, Object>> rewardRules() {
        return jdbc.queryForList("SELECT * FROM experience_reward_rule ORDER BY sort_order, id");
    }

    public List<Map<String, Object>> systemSettings() {
        return jdbc.queryForList("SELECT * FROM system_setting ORDER BY setting_group, sort_order, id");
    }

    @Transactional
    public Map<String, Object> updateSystemSettings(SystemSettingBatchRequest request) {
        if (request == null || request.settings == null || request.settings.isEmpty()) {
            return Map.of("updated", 0, "settings", systemSettings());
        }
        int updated = 0;
        for (SystemSettingUpdate item : request.settings) {
            if (item == null || item.settingKey == null || item.settingKey.isBlank()) {
                continue;
            }
            int count = jdbc.update("""
                            UPDATE system_setting
                            SET setting_value = ?,
                                updated_at = CURRENT_TIMESTAMP
                            WHERE setting_key = ? AND editable = TRUE
                            """,
                    item.settingValue,
                    item.settingKey
            );
            updated += count;
        }
        return Map.of("updated", updated, "settings", systemSettings());
    }

    public Map<String, Object> createRewardRule(RewardRuleRequest request) {
        String type = normalizeResourceType(request.resourceType);
        jdbc.update("""
                        INSERT INTO experience_reward_rule(resource_type, default_experience, reward_once, enabled, description, sort_order, created_at, updated_at)
                        VALUES(?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """,
                type,
                request.defaultExperience == null ? 0 : request.defaultExperience,
                request.rewardOnce == null || request.rewardOnce,
                request.enabled == null || request.enabled,
                request.description,
                request.sortOrder == null ? 0 : request.sortOrder
        );
        return latest("experience_reward_rule");
    }

    public Map<String, Object> updateRewardRule(Long id, RewardRuleRequest request) {
        jdbc.update("""
                        UPDATE experience_reward_rule
                        SET resource_type = COALESCE(?, resource_type),
                            default_experience = COALESCE(?, default_experience),
                            reward_once = COALESCE(?, reward_once),
                            enabled = COALESCE(?, enabled),
                            description = COALESCE(?, description),
                            sort_order = COALESCE(?, sort_order),
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                request.resourceType == null || request.resourceType.isBlank() ? null : normalizeResourceType(request.resourceType),
                request.defaultExperience,
                request.rewardOnce,
                request.enabled,
                request.description,
                request.sortOrder,
                id
        );
        return byId("experience_reward_rule", id);
    }

    public Map<String, Object> deleteRewardRule(Long id) {
        jdbc.update("DELETE FROM experience_reward_rule WHERE id = ?", id);
        return Map.of("deleted", true, "id", id);
    }

    public Map<String, Object> createResource(String forcedType, ResourceRequest request) {
        String type = forcedType == null ? request.type : forcedType;
        int experience = request.experience == null ? defaultExperienceFor(type) : request.experience;
        jdbc.update("""
                        INSERT INTO learning_resource(chapter_id, type, title, file_name, file_resource_id, difficulty, experience, completed, rewarded, sort_order, created_at, updated_at)
                        VALUES(?, ?, ?, ?, ?, ?, ?, FALSE, FALSE, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """,
                request.chapterId,
                type,
                request.title,
                request.fileName,
                request.fileResourceId,
                request.difficulty == null ? 1 : request.difficulty,
                experience,
                request.sortOrder == null ? 0 : request.sortOrder
        );
        Map<String, Object> created = latest("learning_resource");
        Long resourceId = longValue(created, "ID", "id");
        upsertQuestionDetail(resourceId, type, request);
        return byIdWithQuestion("learning_resource", resourceId);
    }

    public Map<String, Object> updateResource(Long id, String forcedType, ResourceRequest request) {
        String type = forcedType == null ? request.type : forcedType;
        jdbc.update("""
                        UPDATE learning_resource
                        SET chapter_id = COALESCE(?, chapter_id),
                            type = COALESCE(?, type),
                            title = COALESCE(?, title),
                            file_name = COALESCE(?, file_name),
                            file_resource_id = COALESCE(?, file_resource_id),
                            difficulty = COALESCE(?, difficulty),
                            experience = COALESCE(?, experience),
                            sort_order = COALESCE(?, sort_order),
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                request.chapterId,
                type,
                request.title,
                request.fileName,
                request.fileResourceId,
                request.difficulty,
                request.experience,
                request.sortOrder,
                id
        );
        upsertQuestionDetail(id, type, request);
        return byIdWithQuestion("learning_resource", id);
    }

    @Transactional
    public Map<String, Object> deleteCategory(Long id) {
        List<Long> courseIds = jdbc.queryForList("SELECT id FROM course WHERE category_id = ?", Long.class, id);
        for (Long courseId : courseIds) {
            deleteCourse(courseId);
        }
        jdbc.update("DELETE FROM tech_category WHERE id = ?", id);
        return Map.of("deleted", true, "id", id);
    }

    @Transactional
    public Map<String, Object> deleteCourse(Long id) {
        List<Long> resourceIds = jdbc.queryForList("""
                        SELECT r.id
                        FROM learning_resource r
                        JOIN course_chapter c ON c.id = r.chapter_id
                        WHERE c.course_id = ?
                        """,
                Long.class,
                id
        );
        deleteResourceRelatedData(resourceIds);
        jdbc.update("DELETE FROM learning_resource WHERE chapter_id IN (SELECT id FROM course_chapter WHERE course_id = ?)", id);
        jdbc.update("DELETE FROM course_chapter WHERE course_id = ?", id);
        jdbc.update("DELETE FROM course WHERE id = ?", id);
        return Map.of("deleted", true, "id", id);
    }

    @Transactional
    public Map<String, Object> deleteChapter(Long id) {
        List<Long> resourceIds = jdbc.queryForList("SELECT id FROM learning_resource WHERE chapter_id = ?", Long.class, id);
        deleteResourceRelatedData(resourceIds);
        jdbc.update("DELETE FROM learning_resource WHERE chapter_id = ?", id);
        jdbc.update("DELETE FROM course_chapter WHERE id = ?", id);
        return Map.of("deleted", true, "id", id);
    }

    @Transactional
    public Map<String, Object> deleteResource(Long id) {
        deleteResourceRelatedData(List.of(id));
        jdbc.update("DELETE FROM learning_resource WHERE id = ?", id);
        return Map.of("deleted", true, "id", id);
    }

    @Transactional
    public Map<String, Object> deleteLevel(Long id) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM level_config", Long.class);
        if (count != null && count <= 1) {
            throw new IllegalArgumentException("至少保留一个等级配置");
        }
        jdbc.update("DELETE FROM level_config WHERE id = ?", id);
        refreshAllUserLevels();
        return Map.of("deleted", true, "id", id);
    }

    private void deleteResourceRelatedData(List<Long> resourceIds) {
        for (Long resourceId : resourceIds) {
            jdbc.update("DELETE FROM user_resource_progress WHERE resource_id = ?", resourceId);
            jdbc.update("DELETE FROM question_detail WHERE resource_id = ?", resourceId);
            jdbc.update("DELETE FROM question_attempt WHERE resource_id = ?", resourceId);
            jdbc.update("DELETE FROM game_attempt WHERE resource_id = ?", resourceId);
            jdbc.update("DELETE FROM jupyter_lab_session WHERE resource_id = ?", resourceId);
            jdbc.update("DELETE FROM experience_log WHERE source_id = ? AND source_type IN ('VIDEO', 'QUESTION', 'LAB', 'GAME', 'CODE')", resourceId);
        }
    }

    private Map<String, Object> latest(String table) {
        return jdbc.queryForMap("SELECT * FROM " + table + " WHERE id = (SELECT MAX(id) FROM " + table + ")");
    }

    private Map<String, Object> byId(String table, Long id) {
        return jdbc.queryForMap("SELECT * FROM " + table + " WHERE id = ?", id);
    }

    private Map<String, Object> byIdWithQuestion(String table, Long id) {
        Map<String, Object> row = byId(table, id);
        enrichQuestionRows(List.of(row));
        return row;
    }

    private Long currentLong(String table, Long id, String column) {
        return jdbc.queryForObject("SELECT " + column + " FROM " + table + " WHERE id = ?", Long.class, id);
    }

    private String categoryName(Long categoryId) {
        return jdbc.queryForObject("SELECT name FROM tech_category WHERE id = ?", String.class, categoryId);
    }

    private void upsertQuestionDetail(Long resourceId, String type, ResourceRequest request) {
        String normalizedType = type == null ? currentString("learning_resource", resourceId, "type") : type;
        if (!"QUESTION".equalsIgnoreCase(normalizedType)) {
            jdbc.update("DELETE FROM question_detail WHERE resource_id = ?", resourceId);
            return;
        }
        String stem = blankToDefault(request.questionStem, request.title == null ? "未命名题目" : request.title);
        String optionA = blankToDefault(request.optionA, "选项 A");
        String optionB = blankToDefault(request.optionB, "选项 B");
        String optionC = blankToDefault(request.optionC, "选项 C");
        String optionD = blankToDefault(request.optionD, "选项 D");
        String correct = blankToDefault(request.correctAnswer, "B").toUpperCase();
        String explanation = blankToDefault(request.explanation, "请结合课程知识点复盘本题。");
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM question_detail WHERE resource_id = ?", Long.class, resourceId);
        if (count == null || count == 0) {
            jdbc.update("""
                            INSERT INTO question_detail(resource_id, question_stem, option_a, option_b, option_c, option_d, correct_answer, explanation, created_at, updated_at)
                            VALUES(?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                            """,
                    resourceId, stem, optionA, optionB, optionC, optionD, correct, explanation
            );
        } else {
            jdbc.update("""
                            UPDATE question_detail
                            SET question_stem = ?,
                                option_a = ?,
                                option_b = ?,
                                option_c = ?,
                                option_d = ?,
                                correct_answer = ?,
                                explanation = ?,
                                updated_at = CURRENT_TIMESTAMP
                            WHERE resource_id = ?
                            """,
                    stem, optionA, optionB, optionC, optionD, correct, explanation, resourceId
            );
        }
    }

    private void enrichQuestionRows(List<Map<String, Object>> rows) {
        for (Map<String, Object> row : rows) {
            Object type = row.get("TYPE") == null ? row.get("type") : row.get("TYPE");
            if (type == null || !"QUESTION".equalsIgnoreCase(String.valueOf(type))) {
                continue;
            }
            Long resourceId = longValue(row, "ID", "id");
            List<Map<String, Object>> details = jdbc.queryForList("SELECT * FROM question_detail WHERE resource_id = ?", resourceId);
            if (details.isEmpty()) {
                row.put("QUESTION_STEM", row.get("TITLE") == null ? row.get("title") : row.get("TITLE"));
                row.put("OPTION_A", "选项 A");
                row.put("OPTION_B", "选项 B");
                row.put("OPTION_C", "选项 C");
                row.put("OPTION_D", "选项 D");
                row.put("CORRECT_ANSWER", "B");
                row.put("EXPLANATION", "请在后台题库管理中维护题干、选项、正确答案和解析。");
                continue;
            }
            Map<String, Object> detail = details.get(0);
            row.put("QUESTION_STEM", value(detail, "QUESTION_STEM", "question_stem"));
            row.put("OPTION_A", value(detail, "OPTION_A", "option_a"));
            row.put("OPTION_B", value(detail, "OPTION_B", "option_b"));
            row.put("OPTION_C", value(detail, "OPTION_C", "option_c"));
            row.put("OPTION_D", value(detail, "OPTION_D", "option_d"));
            row.put("CORRECT_ANSWER", value(detail, "CORRECT_ANSWER", "correct_answer"));
            row.put("EXPLANATION", value(detail, "EXPLANATION", "explanation"));
        }
    }

    private long countUser(Long userId, String sql) {
        Long count = jdbc.queryForObject(sql, Long.class, userId);
        return count == null ? 0 : count;
    }

    private long countCompletedType(Long userId, String type) {
        Long count = jdbc.queryForObject("""
                        SELECT COUNT(*)
                        FROM user_resource_progress p
                        JOIN learning_resource r ON r.id = p.resource_id
                        WHERE p.user_id = ? AND r.type = ? AND p.completed = TRUE
                        """,
                Long.class,
                userId,
                type
        );
        return count == null ? 0 : count;
    }

    private List<Map<String, Object>> courseProgress(Long userId) {
        return jdbc.query("""
                        SELECT c.id, c.title, c.category_name,
                               COUNT(r.id) AS total_resources,
                               SUM(CASE WHEN COALESCE(p.completed, FALSE) = TRUE THEN 1 ELSE 0 END) AS completed_resources
                        FROM course c
                        JOIN course_chapter ch ON ch.course_id = c.id
                        JOIN learning_resource r ON r.chapter_id = ch.id
                        LEFT JOIN user_resource_progress p ON p.resource_id = r.id AND p.user_id = ?
                        GROUP BY c.id, c.title, c.category_name
                        ORDER BY c.sort_order, c.id
                        """,
                (rs, rowNum) -> {
                    long total = rs.getLong("total_resources");
                    long completed = rs.getLong("completed_resources");
                    return Map.of(
                            "id", rs.getLong("id"),
                            "title", rs.getString("title"),
                            "categoryName", rs.getString("category_name"),
                            "totalResources", total,
                            "completedResources", completed,
                            "progress", total == 0 ? 0 : (int) (completed * 100 / total)
                    );
                },
                userId
        );
    }

    private List<Map<String, Object>> recentCompleted(Long userId) {
        return jdbc.query("""
                        SELECT r.id, r.type, r.title, r.experience, c.title AS chapter_title, co.title AS course_title, p.last_score, p.completed_at
                        FROM user_resource_progress p
                        JOIN learning_resource r ON r.id = p.resource_id
                        JOIN course_chapter c ON c.id = r.chapter_id
                        JOIN course co ON co.id = c.course_id
                        WHERE p.user_id = ? AND p.completed = TRUE
                        ORDER BY p.completed_at DESC, p.updated_at DESC
                        LIMIT 10
                        """,
                (rs, rowNum) -> Map.ofEntries(
                        Map.entry("id", rs.getLong("id")),
                        Map.entry("type", rs.getString("type")),
                        Map.entry("title", rs.getString("title")),
                        Map.entry("experience", rs.getInt("experience")),
                        Map.entry("courseTitle", rs.getString("course_title")),
                        Map.entry("chapterTitle", rs.getString("chapter_title")),
                        Map.entry("lastScore", rs.getObject("last_score") == null ? "-" : rs.getInt("last_score")),
                        Map.entry("completedAt", safe(rs.getString("completed_at")))
                ),
                userId
        );
    }

    private List<Map<String, Object>> experienceLogs(Long userId) {
        return jdbc.query("""
                        SELECT source_type, source_id, amount, description, created_at
                        FROM experience_log
                        WHERE user_id = ?
                        ORDER BY created_at DESC, id DESC
                        LIMIT 10
                        """,
                (rs, rowNum) -> Map.ofEntries(
                        Map.entry("sourceType", rs.getString("source_type")),
                        Map.entry("sourceId", rs.getLong("source_id")),
                        Map.entry("amount", rs.getInt("amount")),
                        Map.entry("description", safe(rs.getString("description"))),
                        Map.entry("createdAt", safe(rs.getString("created_at")))
                ),
                userId
        );
    }

    private List<Map<String, Object>> questionAttempts(Long userId) {
        return jdbc.query("""
                        SELECT r.title, a.submitted_answer, a.correct_answer, a.correct, a.score, a.created_at
                        FROM question_attempt a
                        JOIN learning_resource r ON r.id = a.resource_id
                        WHERE a.user_id = ?
                        ORDER BY a.created_at DESC, a.id DESC
                        LIMIT 10
                        """,
                (rs, rowNum) -> Map.of(
                        "title", rs.getString("title"),
                        "submittedAnswer", rs.getString("submitted_answer"),
                        "correctAnswer", rs.getString("correct_answer"),
                        "correct", rs.getBoolean("correct"),
                        "score", rs.getInt("score"),
                        "createdAt", safe(rs.getString("created_at"))
                ),
                userId
        );
    }

    private List<Map<String, Object>> gameAttempts(Long userId) {
        return jdbc.query("""
                        SELECT r.title, g.score, g.duration_seconds, g.completed, g.created_at
                        FROM game_attempt g
                        JOIN learning_resource r ON r.id = g.resource_id
                        WHERE g.user_id = ?
                        ORDER BY g.created_at DESC, g.id DESC
                        LIMIT 10
                        """,
                (rs, rowNum) -> Map.of(
                        "title", rs.getString("title"),
                        "score", rs.getInt("score"),
                        "durationSeconds", rs.getInt("duration_seconds"),
                        "completed", rs.getBoolean("completed"),
                        "createdAt", safe(rs.getString("created_at"))
                ),
                userId
        );
    }

    private Object value(Map<String, Object> row, String upper, String lower) {
        return row.get(upper) == null ? row.get(lower) : row.get(upper);
    }

    private Long longValue(Map<String, Object> row, String upper, String lower) {
        Object value = value(row, upper, lower);
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.valueOf(String.valueOf(value));
    }

    private String currentString(String table, Long id, String column) {
        return jdbc.queryForObject("SELECT " + column + " FROM " + table + " WHERE id = ?", String.class, id);
    }

    private int defaultExperienceFor(String type) {
        String normalizedType = normalizeResourceType(type);
        List<Integer> rows = jdbc.queryForList("""
                        SELECT default_experience
                        FROM experience_reward_rule
                        WHERE resource_type = ?
                        LIMIT 1
                        """,
                Integer.class,
                normalizedType
        );
        return rows.isEmpty() ? 0 : rows.get(0);
    }

    private String normalizeResourceType(String type) {
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException("资源类型不能为空");
        }
        String normalized = type.trim().toUpperCase();
        return switch (normalized) {
            case "VIDEO", "QUESTION", "LAB", "GAME", "CODE" -> normalized;
            default -> throw new IllegalArgumentException("未知资源类型：" + type);
        };
    }

    private String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private void refreshAllUserLevels() {
        List<Map<String, Object>> users = jdbc.queryForList("SELECT id, experience FROM sys_user WHERE role = 'STUDENT'");
        for (Map<String, Object> user : users) {
            Number id = (Number) (user.get("ID") == null ? user.get("id") : user.get("ID"));
            Number experience = (Number) (user.get("EXPERIENCE") == null ? user.get("experience") : user.get("EXPERIENCE"));
            Map<String, Object> level = jdbc.queryForMap("""
                            SELECT level, level_name
                            FROM level_config
                            WHERE min_experience <= ?
                            ORDER BY min_experience DESC, level DESC
                            LIMIT 1
                            """,
                    experience.intValue()
            );
            Number nextLevel = (Number) (level.get("LEVEL") == null ? level.get("level") : level.get("LEVEL"));
            Object levelName = level.get("LEVEL_NAME") == null ? level.get("level_name") : level.get("LEVEL_NAME");
            jdbc.update("UPDATE sys_user SET level = ?, level_name = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                    nextLevel.intValue(),
                    String.valueOf(levelName),
                    id.longValue()
            );
        }
    }

    private String safe(String value) {
        return value == null ? "-" : value;
    }

    private String requiredContentCode(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        String code = value.trim();
        if (!code.matches("[A-Za-z0-9][A-Za-z0-9._-]{1,99}")) {
            throw new IllegalArgumentException(label + "只能包含字母、数字、点、下划线和短横线");
        }
        return code;
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return safe(phone);
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    public static class CategoryRequest {
        public String name;
        public Long parentId;
        public Integer levelRequired;
        public Integer sortOrder;
    }

    public static class CourseRequest {
        public String courseCode;
        public Long categoryId;
        public String title;
        public String description;
        public Integer difficulty;
        public Integer totalExperience;
        public Integer sortOrder;
    }

    public static class ChapterRequest {
        public String chapterCode;
        public Long courseId;
        public String title;
        public String description;
        public Integer sortOrder;
    }

    public static class ResourceRequest {
        public Long chapterId;
        public String type;
        public String title;
        public String fileName;
        public Long fileResourceId;
        public Integer difficulty;
        public Integer experience;
        public Integer sortOrder;
        public String questionStem;
        public String optionA;
        public String optionB;
        public String optionC;
        public String optionD;
        public String correctAnswer;
        public String explanation;
    }

    public static class LevelRequest {
        public Integer level;
        public String levelName;
        public Integer minExperience;
        public String badgeColor;
        public String description;
        public Integer sortOrder;
    }

    public static class RewardRuleRequest {
        public String resourceType;
        public Integer defaultExperience;
        public Boolean rewardOnce;
        public Boolean enabled;
        public String description;
        public Integer sortOrder;
    }

    public static class SystemSettingBatchRequest {
        public List<SystemSettingUpdate> settings;
    }

    public static class SystemSettingUpdate {
        public String settingKey;
        public String settingValue;
    }
}
