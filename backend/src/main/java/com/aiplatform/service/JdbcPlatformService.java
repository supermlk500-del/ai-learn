package com.aiplatform.service;

import com.aiplatform.entity.TechCategoryEntity;
import com.aiplatform.mapper.TechCategoryMapper;
import com.aiplatform.model.CourseModels;
import com.aiplatform.model.UserProfile;
import com.aiplatform.security.CurrentUser;
import com.aiplatform.security.JwtTokenService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Primary
@Service
public class JdbcPlatformService implements PlatformService {
    private final JdbcTemplate jdbc;
    private final JwtTokenService jwtTokenService;
    private final PasswordEncoder passwordEncoder;
    private final AiChatService aiChatService;
    private final TechCategoryMapper techCategoryMapper;
    private final JupyterSsoTicketService jupyterSsoTicketService;

    @Value("${app.jupyterhub.base-url:http://localhost:8000/hub}")
    private String jupyterHubBaseUrl;

    public JdbcPlatformService(JdbcTemplate jdbc, JwtTokenService jwtTokenService, PasswordEncoder passwordEncoder, AiChatService aiChatService, TechCategoryMapper techCategoryMapper, JupyterSsoTicketService jupyterSsoTicketService) {
        this.jdbc = jdbc;
        this.jwtTokenService = jwtTokenService;
        this.passwordEncoder = passwordEncoder;
        this.aiChatService = aiChatService;
        this.techCategoryMapper = techCategoryMapper;
        this.jupyterSsoTicketService = jupyterSsoTicketService;
    }

    @Override
    public Map<String, Object> login(String account) {
        UserProfile user = userByAccount(account);
        Map<String, Object> result = new HashMap<>();
        result.put("accessToken", jwtTokenService.createAccessToken(user));
        result.put("refreshToken", jwtTokenService.createRefreshToken(user));
        result.put("tokenType", "Bearer");
        result.put("expiresIn", jwtTokenService.accessTokenSeconds());
        result.put("user", user);
        jdbc.update("UPDATE sys_user SET last_login_at = CURRENT_TIMESTAMP WHERE id = ?", user.id);
        return result;
    }

    @Override
    public UserProfile currentUser() {
        return CurrentUser.id()
                .map(this::userById)
                .orElseGet(() -> new UserProfile(0L, "游客", "", "", "", "GUEST", 1, 0, "游客"));
    }

    public UserProfile findUserById(Long id) {
        return userById(id);
    }

    public boolean passwordMatches(String account, String rawPassword) {
        List<String> hashes = jdbc.queryForList(
                "SELECT password_hash FROM sys_user WHERE phone = ? OR qq = ? ORDER BY id LIMIT 1",
                String.class,
                account,
                account
        );
        return !hashes.isEmpty() && passwordEncoder.matches(rawPassword, hashes.get(0));
    }

    @Override
    public List<CourseModels.Category> categories() {
        return techCategoryMapper.selectList(new QueryWrapper<TechCategoryEntity>().orderByAsc("sort_order").orderByAsc("id"))
                .stream()
                .map(category -> new CourseModels.Category(category.getId(), category.getName(), category.getLevelRequired()))
                .toList();
    }

    @Override
    public List<CourseModels.Course> courses() {
        UserProfile user = currentUser();
        List<CourseModels.Course> result = jdbc.query("SELECT * FROM course ORDER BY sort_order, id", (rs, rowNum) -> mapCourse(rs));
        for (CourseModels.Course course : result) {
            course.chapters = chapters(course.id, user.id, user.level);
            refreshCourseProgress(course);
        }
        return result;
    }

    @Override
    public CourseModels.Course course(Long id) {
        return courses().stream().filter(item -> Objects.equals(item.id, id)).findFirst().orElse(null);
    }

    @Override
    public CourseModels.Chapter chapter(Long id) {
        UserProfile user = currentUser();
        List<CourseModels.Chapter> rows = jdbc.query("SELECT * FROM course_chapter WHERE id = ?",
                (rs, rowNum) -> mapChapter(rs), id);
        if (rows.isEmpty()) {
            return null;
        }
        CourseModels.Chapter chapter = rows.get(0);
        chapter.resources = resources(chapter.id, user.id, user.level);
        refreshChapterProgress(chapter);
        return chapter;
    }

    @Override
    public CourseModels.Resource resource(Long id) {
        UserProfile user = currentUser();
        CourseModels.Resource resource = resourceById(id, user.id, user.level);
        hideQuestionSolution(resource);
        return resource;
    }

    @Override
    public List<CourseModels.Resource> resourcesByType(String type) {
        UserProfile user = currentUser();
        return jdbc.query("SELECT * FROM learning_resource WHERE type = ? ORDER BY sort_order, id",
                (rs, rowNum) -> {
                    CourseModels.Resource resource = mapResource(rs);
                    applyUserProgress(resource, user.id);
                    resource.locked = resource.difficulty > user.level;
                    hideQuestionSolution(resource);
                    return resource;
                }, type);
    }

    @Override
    public Map<String, Object> dashboard() {
        UserProfile user = currentUser();
        List<CourseModels.Course> allCourses = courses();
        Map<String, Object> result = new HashMap<>();
        result.put("user", user);
        result.put("nextLevelExperience", nextLevelExperience(user.experience));
        result.put("todayMinutes", todayLearningMinutes(user.id));
        result.put("completedCourses", allCourses.stream().filter(course -> course.progress == 100).count());
        result.put("videoCompleted", countCompleted(user.id, "VIDEO"));
        result.put("questionAccuracy", questionAccuracy(user.id));
        result.put("labCompleted", countCompleted(user.id, "LAB"));
        result.put("gameCompleted", countCompleted(user.id, "GAME"));
        result.put("continueCourse", allCourses.isEmpty() ? null : allCourses.get(0));
        result.put("recentLogs", jdbc.queryForList(
                "SELECT description FROM experience_log WHERE user_id = ? ORDER BY created_at DESC LIMIT 5",
                String.class,
                user.id
        ));
        return result;
    }

    @Override
    public Map<String, Object> videoProgress(Long resourceId) {
        UserProfile user = currentUser();
        CourseModels.Resource resource = resourceById(resourceId, user.id, user.level);
        if (resource == null || !"VIDEO".equals(resource.type)) {
            throw new IllegalArgumentException("视频资源不存在");
        }
        List<Map<String, Object>> rows = jdbc.queryForList("""
                        SELECT progress_percent, current_seconds, duration_seconds, completed, rewarded, completed_at, updated_at
                        FROM user_resource_progress
                        WHERE user_id = ? AND resource_id = ?
                        """, user.id, resourceId);
        if (rows.isEmpty()) {
            return Map.of("resourceId", resourceId, "progressPercent", 0, "completed", false, "rewarded", false);
        }
        Map<String, Object> row = rows.get(0);
        Map<String, Object> result = new HashMap<>();
        result.put("resourceId", resourceId);
        result.put("progressPercent", numberValue(row, "PROGRESS_PERCENT", "progress_percent"));
        result.put("currentSeconds", numberValue(row, "CURRENT_SECONDS", "current_seconds"));
        result.put("durationSeconds", numberValue(row, "DURATION_SECONDS", "duration_seconds"));
        result.put("completed", booleanValue(row, "COMPLETED", "completed"));
        result.put("rewarded", booleanValue(row, "REWARDED", "rewarded"));
        result.put("completedAt", stringValue(row, "COMPLETED_AT", "completed_at"));
        result.put("updatedAt", stringValue(row, "UPDATED_AT", "updated_at"));
        return result;
    }

    @Transactional
    @Override
    public Map<String, Object> updateVideoProgress(Long resourceId, int progressPercent, int currentSeconds, int durationSeconds) {
        int normalized = Math.max(0, Math.min(100, progressPercent));
        UserProfile user = currentUser();
        CourseModels.Resource resource = resourceById(resourceId, user.id, user.level);
        if (resource == null || !"VIDEO".equals(resource.type)) {
            throw new IllegalArgumentException("视频资源不存在");
        }
        ensureProgressRow(user.id, resourceId);
        int safeDuration = Math.max(0, Math.min(durationSeconds, 24 * 60 * 60));
        int safeCurrent = Math.max(0, safeDuration > 0 ? Math.min(currentSeconds, safeDuration) : currentSeconds);
        Integer previous = jdbc.queryForObject("""
                        SELECT current_seconds FROM user_resource_progress
                        WHERE user_id = ? AND resource_id = ?
                        """, Integer.class, user.id, resourceId);
        int delta = Math.max(0, safeCurrent - (previous == null ? 0 : previous));
        if (delta > 0) {
            addDailyStudySeconds(user.id, Math.min(delta, 120));
        }
        jdbc.update("""
                        UPDATE user_resource_progress
                        SET current_seconds = GREATEST(current_seconds, ?),
                            duration_seconds = GREATEST(duration_seconds, ?),
                            updated_at = CURRENT_TIMESTAMP
                        WHERE user_id = ? AND resource_id = ?
                        """, safeCurrent, safeDuration, user.id, resourceId);
        if (normalized < 100) {
            jdbc.update("""
                            UPDATE user_resource_progress
                            SET progress_percent = GREATEST(progress_percent, ?), updated_at = CURRENT_TIMESTAMP
                            WHERE user_id = ? AND resource_id = ?
                            """,
                    normalized,
                    user.id,
                    resourceId
            );
            return Map.of("completed", false, "progress", normalized, "message", "观看到 100% 后发放经验");
        }
        return completeResource(resourceId);
    }

    @Transactional
    @Override
    public Map<String, Object> completeResource(Long resourceId) {
        UserProfile user = currentUser();
        CourseModels.Resource resource = resourceById(resourceId, user.id, user.level);
        if (resource == null) {
            return Map.of("completed", false, "message", "资源不存在");
        }
        if (resource.difficulty > user.level) {
            return Map.of("completed", false, "message", "等级不足，Lv." + resource.difficulty + " 解锁");
        }

        ensureProgressRow(user.id, resourceId);
        RewardRule rule = rewardRule(resource.type);
        int gained = 0;
        boolean shouldReward = rule.enabled && (!rule.rewardOnce || !resource.rewarded);
        if (shouldReward) {
            gained = resource.experience;
            jdbc.update("""
                            UPDATE user_resource_progress
                            SET progress_percent = 100, completed = TRUE, rewarded = TRUE, completed_at = CURRENT_TIMESTAMP, updated_at = CURRENT_TIMESTAMP
                            WHERE user_id = ? AND resource_id = ?
                            """,
                    user.id,
                    resourceId
            );
            jdbc.update("INSERT INTO experience_log(user_id, source_type, source_id, amount, description) VALUES(?, ?, ?, ?, ?)",
                    user.id, resource.type, resource.id, gained, "完成《" + resource.title + "》，+" + gained + " 经验");
            jdbc.update("UPDATE sys_user SET experience = experience + ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?", gained, user.id);
            refreshUserLevel(user.id);
        } else {
            jdbc.update("""
                            UPDATE user_resource_progress
                            SET progress_percent = 100,
                                completed = TRUE,
                                rewarded = CASE WHEN ? THEN rewarded ELSE FALSE END,
                                completed_at = COALESCE(completed_at, CURRENT_TIMESTAMP),
                                updated_at = CURRENT_TIMESTAMP
                            WHERE user_id = ? AND resource_id = ?
                            """,
                    rule.enabled,
                    user.id,
                    resourceId
            );
        }

        UserProfile refreshed = currentUser();
        return Map.of(
                "completed", true,
                "rewarded", gained > 0,
                "experienceGained", gained,
                "currentExperience", refreshed.experience,
                "currentLevel", refreshed.level,
                "levelName", refreshed.levelName
        );
    }

    @Override
    public Map<String, Object> submitQuestion(Long questionId, String answer) {
        UserProfile user = currentUser();
        CourseModels.Resource resource = resourceById(questionId, user.id, user.level);
        if (resource == null || !"QUESTION".equals(resource.type)) {
            return Map.of("correct", false, "message", "题目不存在");
        }
        if (resource.locked) {
            return Map.of("correct", false, "message", "等级不足，Lv." + resource.difficulty + " 解锁");
        }
        String correctAnswer = resource.correctAnswer == null || resource.correctAnswer.isBlank() ? "B" : resource.correctAnswer;
        boolean correct = correctAnswer.equalsIgnoreCase(answer);
        ensureProgressRow(user.id, questionId);
        jdbc.update("""
                        INSERT INTO question_attempt(user_id, resource_id, submitted_answer, correct_answer, correct, score, created_at)
                        VALUES(?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                        """,
                user.id,
                questionId,
                answer == null || answer.isBlank() ? "" : answer.toUpperCase(),
                correctAnswer,
                correct,
                correct ? 100 : 0
        );
        jdbc.update("""
                        UPDATE user_resource_progress
                        SET last_score = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE user_id = ? AND resource_id = ?
                        """,
                correct ? 100 : 0,
                user.id,
                questionId
        );
        Map<String, Object> reward = correct ? completeResource(questionId) : Map.of("experienceGained", 0);
        return Map.of(
                "correct", correct,
                "correctAnswer", correctAnswer,
                "experienceGained", reward.getOrDefault("experienceGained", 0),
                "explanation", resource.explanation == null || resource.explanation.isBlank()
                        ? "答题后请回到课程正文复盘关键概念。"
                        : resource.explanation
        );
    }

    @Override
    public Map<String, Object> questionExplanation(Long questionId) {
        UserProfile user = currentUser();
        CourseModels.Resource resource = resourceById(questionId, user.id, user.level);
        if (resource == null || !"QUESTION".equals(resource.type)) {
            throw new IllegalArgumentException("题目不存在");
        }
        List<Map<String, Object>> attempts = jdbc.queryForList("""
                        SELECT submitted_answer, correct_answer, correct
                        FROM question_attempt
                        WHERE user_id = ? AND resource_id = ?
                        ORDER BY id DESC
                        LIMIT 1
                        """, user.id, questionId);
        if (attempts.isEmpty()) {
            throw new IllegalStateException("请先提交答案，再获取 AI 解析");
        }
        Map<String, Object> attempt = attempts.get(0);
        return aiChatService.explainQuestion(
                user.id,
                questionId,
                resource.questionStem,
                stringValue(attempt, "SUBMITTED_ANSWER", "submitted_answer"),
                stringValue(attempt, "CORRECT_ANSWER", "correct_answer"),
                resource.explanation
        );
    }

    @Override
    public Map<String, Object> launchLab(Long labId) {
        UserProfile user = currentUser();
        CourseModels.Resource resource = resourceById(labId, user.id, user.level);
        if (resource == null || !"LAB".equals(resource.type)) {
            return Map.of("launched", false, "message", "实验资源不存在");
        }
        if (resource.locked) {
            return Map.of("launched", false, "message", "等级不足，Lv." + resource.difficulty + " 解锁");
        }
        String file = resource == null || resource.fileName == null || resource.fileName.isBlank()
                ? "linear_regression_tutorial.ipynb"
                : resource.fileName;
        String workspace = settingValue("jupyter.workspace_template", "jupyterhub-user-{userId}")
                .replace("{userId}", String.valueOf(user.id));
        String workspacePath = "/home/jovyan/course/" + file;
        String hubBaseUrl = settingValue("jupyter.base_url", jupyterHubBaseUrl);
        String hubTargetUrl = hubBaseUrl + "/user-redirect/lab/tree/course/" + file;
        String launchUrl = jupyterSsoTicketService.createLaunchUrl(user.id, hubTargetUrl);
        upsertLabSession(user.id, labId, workspace, workspacePath, hubTargetUrl, "RUNNING");

        Map<String, Object> result = new HashMap<>();
        result.put("launched", true);
        result.put("launchUrl", launchUrl);
        result.put("oauth", "OIDC Authorization Code + one-time SSO ticket");
        result.put("workspace", workspace);
        result.put("workspacePath", workspacePath);
        result.put("sessionStatus", "RUNNING");
        result.put("persistence", "独立持久化工作目录");
        return result;
    }

    @Transactional
    @Override
    public Map<String, Object> completeLab(Long labId) {
        UserProfile user = currentUser();
        jdbc.update("""
                        UPDATE jupyter_lab_session
                        SET status = 'COMPLETED', completed_at = CURRENT_TIMESTAMP, updated_at = CURRENT_TIMESTAMP
                        WHERE user_id = ? AND resource_id = ?
                        """,
                user.id,
                labId
        );
        Map<String, Object> reward = completeResource(labId);
        Map<String, Object> result = new HashMap<>(reward);
        result.put("sessionStatus", "COMPLETED");
        return result;
    }

    @Transactional
    @Override
    public Map<String, Object> completeGame(Long gameId, int score, int durationSeconds) {
        return completeGame(gameId, score, durationSeconds, 60, null, null);
    }

    @Transactional
    @Override
    public Map<String, Object> completeGame(
            Long gameId,
            int score,
            int durationSeconds,
            int passScore,
            String gameSessionId,
            Long gameVersionId
    ) {
        UserProfile user = currentUser();
        CourseModels.Resource resource = resourceById(gameId, user.id, user.level);
        if (resource == null || !"GAME".equals(resource.type)) {
            return Map.of("completed", false, "message", "游戏资源不存在");
        }
        if (resource.locked) {
            return Map.of("completed", false, "message", "等级不足，Lv." + resource.difficulty + " 解锁");
        }
        int normalizedScore = Math.max(0, Math.min(100, score));
        int normalizedDuration = Math.max(0, durationSeconds);
        int normalizedPassScore = Math.max(0, Math.min(100, passScore));
        boolean passed = normalizedScore >= normalizedPassScore;
        if (normalizedDuration > 0) {
            addDailyStudySeconds(user.id, Math.min(normalizedDuration, 4 * 60 * 60));
        }
        jdbc.update("""
                        INSERT INTO game_attempt(
                            user_id, resource_id, game_session_id, game_version_id,
                            score, duration_seconds, completed, created_at
                        ) VALUES(?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                        """,
                user.id,
                gameId,
                gameSessionId,
                gameVersionId,
                normalizedScore,
                normalizedDuration,
                passed
        );
        ensureProgressRow(user.id, gameId);
        jdbc.update("""
                        UPDATE user_resource_progress
                        SET last_score = GREATEST(COALESCE(last_score, 0), ?), updated_at = CURRENT_TIMESTAMP
                        WHERE user_id = ? AND resource_id = ?
                        """,
                normalizedScore,
                user.id,
                gameId
        );
        if (!passed) {
            return Map.of(
                    "completed", false,
                    "message", "本轮得分未达到 " + normalizedPassScore + " 分，请完成目标后再试",
                    "gameScore", normalizedScore,
                    "durationSeconds", normalizedDuration,
                    "bestScore", bestGameScore(user.id, gameId),
                    "experienceGained", 0
            );
        }
        Map<String, Object> reward = completeResource(gameId);
        Map<String, Object> result = new HashMap<>(reward);
        result.put("gameScore", normalizedScore);
        result.put("durationSeconds", normalizedDuration);
        result.put("bestScore", bestGameScore(user.id, gameId));
        return result;
    }

    @Override
    public List<Map<String, Object>> ranking() {
        return jdbc.query("SELECT id, nickname, level, experience FROM sys_user WHERE role = 'STUDENT' ORDER BY experience DESC",
                (rs, rowNum) -> Map.of(
                        "rank", rowNum + 1,
                        "nickname", rs.getString("nickname"),
                        "level", "Lv." + rs.getInt("level"),
                        "experience", rs.getInt("experience"),
                        "completedCourses", completedCourseCount(rs.getLong("id"))
                ));
    }

    @Override
    public List<Map<String, Object>> chat(String content) {
        UserProfile user = currentUser();
        List<Map<String, Object>> conversations = aiChatService.conversations(user.id);
        Object id = conversations.get(0).get("id");
        Long conversationId = id instanceof Number number ? number.longValue() : Long.valueOf(String.valueOf(id));
        return aiChatService.chat(conversationId, user.id, content);
    }

    @Override
    public Map<String, Object> adminSummary() {
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        return Map.of(
                "userTotal", jdbc.queryForObject("SELECT COUNT(*) FROM sys_user", Long.class),
                "courseTotal", jdbc.queryForObject("SELECT COUNT(*) FROM course", Long.class),
                "videoTotal", countType("VIDEO"),
                "questionTotal", countType("QUESTION"),
                "gameTotal", countType("GAME"),
                "labTotal", countType("LAB"),
                "todayLogin", countSince("sys_user", "last_login_at", todayStart),
                "todayAnswers", countSince("question_attempt", "created_at", todayStart),
                "todayAiCalls", countSince("ai_call_log", "created_at", todayStart),
                "trends", completionTrends()
        );
    }

    @Override
    public List<Map<String, Object>> adminTrends() {
        List<Map<String, Object>> rows = new ArrayList<>();
        LocalDate firstDay = LocalDate.now().minusDays(6);
        for (int i = 0; i < 7; i++) {
            LocalDate day = firstDay.plusDays(i);
            Long completions = jdbc.queryForObject("""
                            SELECT COUNT(*) FROM experience_log
                            WHERE created_at >= ? AND created_at < ?
                            """, Long.class, day.atStartOfDay(), day.plusDays(1).atStartOfDay());
            Long answers = jdbc.queryForObject("""
                            SELECT COUNT(*) FROM question_attempt
                            WHERE created_at >= ? AND created_at < ?
                            """, Long.class, day.atStartOfDay(), day.plusDays(1).atStartOfDay());
            Long aiCalls = jdbc.queryForObject("""
                            SELECT COUNT(*) FROM ai_call_log
                            WHERE created_at >= ? AND created_at < ?
                            """, Long.class, day.atStartOfDay(), day.plusDays(1).atStartOfDay());
            rows.add(Map.of(
                    "date", day.toString(),
                    "completions", completions == null ? 0 : completions,
                    "answers", answers == null ? 0 : answers,
                    "aiCalls", aiCalls == null ? 0 : aiCalls
            ));
        }
        return rows;
    }

    @Override
    public List<Map<String, Object>> aiLogs() {
        return aiChatService.logs();
    }

    private List<CourseModels.Chapter> chapters(Long courseId, Long userId, int userLevel) {
        List<CourseModels.Chapter> result = jdbc.query("SELECT * FROM course_chapter WHERE course_id = ? ORDER BY sort_order, id",
                (rs, rowNum) -> mapChapter(rs), courseId);
        for (CourseModels.Chapter chapter : result) {
            chapter.resources = resources(chapter.id, userId, userLevel);
            refreshChapterProgress(chapter);
        }
        return result;
    }

    private List<CourseModels.Resource> resources(Long chapterId, Long userId, int userLevel) {
        return jdbc.query("SELECT * FROM learning_resource WHERE chapter_id = ? ORDER BY sort_order, id",
                (rs, rowNum) -> {
                    CourseModels.Resource resource = mapResource(rs);
                    applyUserProgress(resource, userId);
                    resource.locked = resource.difficulty > userLevel;
                    hideQuestionSolution(resource);
                    return resource;
                }, chapterId);
    }

    private void hideQuestionSolution(CourseModels.Resource resource) {
        if (resource != null && "QUESTION".equals(resource.type)) {
            resource.correctAnswer = null;
            resource.explanation = null;
        }
    }

    private CourseModels.Resource resourceById(Long id, Long userId, int userLevel) {
        List<CourseModels.Resource> resources = jdbc.query("SELECT * FROM learning_resource WHERE id = ?",
                (rs, rowNum) -> {
                    CourseModels.Resource resource = mapResource(rs);
                    applyUserProgress(resource, userId);
                    resource.locked = resource.difficulty > userLevel;
                    return resource;
                }, id);
        return resources.isEmpty() ? null : resources.get(0);
    }

    private void ensureProgressRow(Long userId, Long resourceId) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user_resource_progress WHERE user_id = ? AND resource_id = ?",
                Long.class,
                userId,
                resourceId
        );
        if (count == null || count == 0) {
            jdbc.update("""
                            INSERT INTO user_resource_progress(user_id, resource_id, progress_percent, completed, rewarded)
                            VALUES(?, ?, 0, FALSE, FALSE)
                            """,
                    userId,
                    resourceId
            );
        }
    }

    private RewardRule rewardRule(String type) {
        List<RewardRule> rows = jdbc.query("""
                        SELECT reward_once, enabled
                        FROM experience_reward_rule
                        WHERE resource_type = ?
                        LIMIT 1
                        """,
                (rs, rowNum) -> new RewardRule(rs.getBoolean("reward_once"), rs.getBoolean("enabled")),
                type
        );
        return rows.isEmpty() ? new RewardRule(true, true) : rows.get(0);
    }

    private void applyUserProgress(CourseModels.Resource resource, Long userId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT completed, rewarded, last_score, completed_at, updated_at FROM user_resource_progress WHERE user_id = ? AND resource_id = ?",
                userId,
                resource.id
        );
        if (rows.isEmpty()) {
            resource.completed = false;
            resource.rewarded = false;
            resource.lastScore = null;
            resource.completedAt = "";
            resource.lastLearnedAt = "";
            return;
        }
        Map<String, Object> row = rows.get(0);
        resource.completed = Boolean.TRUE.equals(row.get("COMPLETED")) || Boolean.TRUE.equals(row.get("completed"));
        resource.rewarded = Boolean.TRUE.equals(row.get("REWARDED")) || Boolean.TRUE.equals(row.get("rewarded"));
        Object score = row.get("LAST_SCORE") == null ? row.get("last_score") : row.get("LAST_SCORE");
        resource.lastScore = score instanceof Number number ? number.intValue() : null;
        Object completedAt = row.get("COMPLETED_AT") == null ? row.get("completed_at") : row.get("COMPLETED_AT");
        Object updatedAt = row.get("UPDATED_AT") == null ? row.get("updated_at") : row.get("UPDATED_AT");
        resource.completedAt = completedAt == null ? "" : String.valueOf(completedAt);
        resource.lastLearnedAt = updatedAt == null ? "" : String.valueOf(updatedAt);
    }

    private UserProfile userById(Long id) {
        return jdbc.queryForObject("SELECT * FROM sys_user WHERE id = ?", (rs, rowNum) -> mapUser(rs), id);
    }

    private UserProfile userByAccount(String account) {
        List<UserProfile> users = jdbc.query(
                "SELECT * FROM sys_user WHERE phone = ? OR qq = ? ORDER BY id LIMIT 1",
                (rs, rowNum) -> mapUser(rs),
                account,
                account
        );
        if (users.isEmpty()) {
            throw new IllegalArgumentException("账号不存在");
        }
        return users.get(0);
    }

    private UserProfile mapUser(ResultSet rs) throws SQLException {
        return new UserProfile(
                rs.getLong("id"),
                rs.getString("nickname"),
                rs.getString("phone"),
                rs.getString("school"),
                rs.getString("college"),
                rs.getString("role"),
                rs.getInt("level"),
                rs.getInt("experience"),
                rs.getString("level_name")
        );
    }

    private CourseModels.Course mapCourse(ResultSet rs) throws SQLException {
        CourseModels.Course course = new CourseModels.Course();
        course.id = rs.getLong("id");
        course.courseCode = rs.getString("course_code");
        course.categoryId = rs.getLong("category_id");
        course.categoryName = rs.getString("category_name");
        course.title = rs.getString("title");
        course.description = rs.getString("description");
        course.difficulty = rs.getInt("difficulty");
        course.progress = 0;
        course.totalExperience = rs.getInt("total_experience");
        return course;
    }

    private CourseModels.Chapter mapChapter(ResultSet rs) throws SQLException {
        CourseModels.Chapter chapter = new CourseModels.Chapter();
        chapter.id = rs.getLong("id");
        chapter.chapterCode = rs.getString("chapter_code");
        chapter.title = rs.getString("title");
        chapter.description = rs.getString("description");
        chapter.progress = 0;
        return chapter;
    }

    private CourseModels.Resource mapResource(ResultSet rs) throws SQLException {
        CourseModels.Resource resource = new CourseModels.Resource(
                rs.getLong("id"),
                rs.getString("type"),
                rs.getString("title"),
                rs.getString("file_name"),
                rs.getInt("difficulty"),
                rs.getInt("experience")
        );
        resource.chapterId = rs.getLong("chapter_id");
        long fileResourceId = rs.getLong("file_resource_id");
        resource.fileResourceId = rs.wasNull() ? null : fileResourceId;
        resource.sortOrder = rs.getInt("sort_order");
        applyQuestionDetail(resource);
        resource.completed = false;
        resource.rewarded = false;
        return resource;
    }

    private void applyQuestionDetail(CourseModels.Resource resource) {
        if (!"QUESTION".equals(resource.type)) {
            return;
        }
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM question_detail WHERE resource_id = ?", resource.id);
        if (rows.isEmpty()) {
            resource.questionStem = resource.title;
            resource.optionA = "选项 A";
            resource.optionB = "选项 B";
            resource.optionC = "选项 C";
            resource.optionD = "选项 D";
            resource.correctAnswer = "B";
            resource.explanation = "请在后台题库管理中维护题干、选项、正确答案和解析。";
            return;
        }
        Map<String, Object> row = rows.get(0);
        resource.questionStem = stringValue(row, "QUESTION_STEM", "question_stem");
        resource.optionA = stringValue(row, "OPTION_A", "option_a");
        resource.optionB = stringValue(row, "OPTION_B", "option_b");
        resource.optionC = stringValue(row, "OPTION_C", "option_c");
        resource.optionD = stringValue(row, "OPTION_D", "option_d");
        resource.correctAnswer = stringValue(row, "CORRECT_ANSWER", "correct_answer");
        resource.explanation = stringValue(row, "EXPLANATION", "explanation");
    }

    private String stringValue(Map<String, Object> row, String upper, String lower) {
        Object value = row.get(upper) == null ? row.get(lower) : row.get(upper);
        return value == null ? "" : String.valueOf(value);
    }

    private int numberValue(Map<String, Object> row, String upper, String lower) {
        Object value = row.get(upper) == null ? row.get(lower) : row.get(upper);
        return value instanceof Number number ? number.intValue() : 0;
    }

    private boolean booleanValue(Map<String, Object> row, String upper, String lower) {
        Object value = row.get(upper) == null ? row.get(lower) : row.get(upper);
        return Boolean.TRUE.equals(value) || "true".equalsIgnoreCase(String.valueOf(value));
    }

    private String settingValue(String key, String fallback) {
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

    private void refreshChapterProgress(CourseModels.Chapter chapter) {
        int total = chapter.resources.size();
        long done = chapter.resources.stream().filter(resource -> resource.completed).count();
        chapter.progress = total == 0 ? 0 : (int) (done * 100 / total);
    }

    private void refreshCourseProgress(CourseModels.Course course) {
        int total = 0;
        int done = 0;
        for (CourseModels.Chapter chapter : course.chapters) {
            total += chapter.resources.size();
            done += (int) chapter.resources.stream().filter(resource -> resource.completed).count();
        }
        course.progress = total == 0 ? 0 : done * 100 / total;
    }

    private void refreshUserLevel(Long userId) {
        UserProfile user = userById(userId);
        Map<String, Object> config = jdbc.queryForMap("""
                        SELECT level, level_name
                        FROM level_config
                        WHERE min_experience <= ?
                        ORDER BY min_experience DESC, level DESC
                        LIMIT 1
                        """,
                user.experience
        );
        Number levelValue = (Number) (config.get("LEVEL") == null ? config.get("level") : config.get("LEVEL"));
        Object nameValue = config.get("LEVEL_NAME") == null ? config.get("level_name") : config.get("LEVEL_NAME");
        int level = levelValue.intValue();
        String levelName = String.valueOf(nameValue);
        jdbc.update("UPDATE sys_user SET level = ?, level_name = ? WHERE id = ?", level, levelName, userId);
    }

    private int nextLevelExperience(int currentExperience) {
        List<Integer> rows = jdbc.queryForList("""
                        SELECT min_experience
                        FROM level_config
                        WHERE min_experience > ?
                        ORDER BY min_experience
                        LIMIT 1
                        """,
                Integer.class,
                currentExperience
        );
        if (rows.isEmpty()) {
            return Math.max(currentExperience, 1500);
        }
        return rows.get(0);
    }

    private long countType(String type) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM learning_resource WHERE type = ?", Long.class, type);
        return count == null ? 0 : count;
    }

    private long countCompleted(Long userId, String type) {
        Long count = jdbc.queryForObject("""
                        SELECT COUNT(*)
                        FROM learning_resource r
                        JOIN user_resource_progress p ON p.resource_id = r.id
                        WHERE p.user_id = ? AND r.type = ? AND p.completed = TRUE
                        """,
                Long.class,
                userId,
                type
        );
        return count == null ? 0 : count;
    }

    private int questionAccuracy(Long userId) {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM question_attempt WHERE user_id = ?", Long.class, userId);
        if (total == null || total == 0) {
            return 0;
        }
        Long correct = jdbc.queryForObject("SELECT COUNT(*) FROM question_attempt WHERE user_id = ? AND correct = TRUE", Long.class, userId);
        return (int) (((correct == null ? 0 : correct) * 100) / total);
    }

    private int todayLearningMinutes(Long userId) {
        List<Integer> rows = jdbc.queryForList("""
                        SELECT study_seconds
                        FROM user_daily_learning
                        WHERE user_id = ? AND learning_date = CURRENT_DATE
                        """, Integer.class, userId);
        return rows.isEmpty() ? 0 : (int) Math.ceil(rows.get(0) / 60.0);
    }

    private void addDailyStudySeconds(Long userId, int seconds) {
        if (seconds <= 0) {
            return;
        }
        int updated = jdbc.update("""
                        UPDATE user_daily_learning
                        SET study_seconds = study_seconds + ?, updated_at = CURRENT_TIMESTAMP
                        WHERE user_id = ? AND learning_date = CURRENT_DATE
                        """, seconds, userId);
        if (updated == 0) {
            jdbc.update("""
                            INSERT INTO user_daily_learning(user_id, learning_date, study_seconds, created_at, updated_at)
                            VALUES(?, CURRENT_DATE, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                            """, userId, seconds);
        }
    }

    private long countSince(String table, String column, LocalDateTime start) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + column + " >= ?", Long.class, start);
        return count == null ? 0 : count;
    }

    private List<Long> completionTrends() {
        List<Long> trends = new ArrayList<>();
        LocalDate firstDay = LocalDate.now().minusDays(6);
        for (int i = 0; i < 7; i++) {
            LocalDate day = firstDay.plusDays(i);
            Long count = jdbc.queryForObject("""
                            SELECT COUNT(*)
                            FROM experience_log
                            WHERE created_at >= ? AND created_at < ?
                            """,
                    Long.class,
                    day.atStartOfDay(),
                    day.plusDays(1).atStartOfDay()
            );
            trends.add(count == null ? 0 : count);
        }
        return trends;
    }

    private long completedCourseCount(Long userId) {
        Long count = jdbc.queryForObject("""
                        SELECT COUNT(*)
                        FROM course c
                        WHERE EXISTS (
                            SELECT 1 FROM course_chapter ch WHERE ch.course_id = c.id
                        )
                        AND NOT EXISTS (
                            SELECT 1
                            FROM course_chapter ch
                            JOIN learning_resource r ON r.chapter_id = ch.id
                            LEFT JOIN user_resource_progress p ON p.resource_id = r.id AND p.user_id = ?
                            WHERE ch.course_id = c.id AND COALESCE(p.completed, FALSE) = FALSE
                        )
                        """,
                Long.class,
                userId
        );
        return count == null ? 0 : count;
    }

    private int bestGameScore(Long userId, Long gameId) {
        Integer score = jdbc.queryForObject(
                "SELECT COALESCE(MAX(score), 0) FROM game_attempt WHERE user_id = ? AND resource_id = ?",
                Integer.class,
                userId,
                gameId
        );
        return score == null ? 0 : score;
    }

    private void upsertLabSession(Long userId, Long resourceId, String workspace, String workspacePath, String launchUrl, String status) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM jupyter_lab_session WHERE user_id = ? AND resource_id = ?",
                Long.class,
                userId,
                resourceId
        );
        if (count == null || count == 0) {
            jdbc.update("""
                            INSERT INTO jupyter_lab_session(user_id, resource_id, workspace, workspace_path, launch_url, status, launched_at, updated_at)
                            VALUES(?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                            """,
                    userId,
                    resourceId,
                    workspace,
                    workspacePath,
                    launchUrl,
                    status
            );
        } else {
            jdbc.update("""
                            UPDATE jupyter_lab_session
                            SET workspace = ?,
                                workspace_path = ?,
                                launch_url = ?,
                                status = ?,
                                completed_at = NULL,
                                launched_at = CURRENT_TIMESTAMP,
                                updated_at = CURRENT_TIMESTAMP
                            WHERE user_id = ? AND resource_id = ?
                            """,
                    workspace,
                    workspacePath,
                    launchUrl,
                    status,
                    userId,
                    resourceId
            );
        }
    }

    private record RewardRule(boolean rewardOnce, boolean enabled) {
    }
}
