package com.aiplatform.service;

import com.aiplatform.model.UserProfile;
import com.aiplatform.security.CurrentUser;
import com.aiplatform.security.JwtTokenService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class AccountService {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final JavaMailSender mailSender;
    private final String mailFrom;
    private final boolean emailEnabled;
    private final boolean emailDebug;

    public AccountService(
            JdbcTemplate jdbc,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            JavaMailSender mailSender,
            @Value("${spring.mail.username:}") String mailFrom,
            @Value("${app.email.enabled:false}") boolean emailEnabled,
            @Value("${app.email.debug:true}") boolean emailDebug
    ) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.mailSender = mailSender;
        this.mailFrom = mailFrom;
        this.emailEnabled = emailEnabled;
        this.emailDebug = emailDebug;
    }

    public Map<String, Object> sendEmailCode(String qq, String purpose) {
        String normalizedQq = normalizeQq(qq);
        String target = normalizedQq + "@qq.com";
        String normalizedPurpose = normalizePurpose(purpose);
        Long recentCount = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM email_verification_code
                        WHERE qq = ? AND purpose = ? AND created_at >= ?
                        """, Long.class, normalizedQq, normalizedPurpose, LocalDateTime.now().minusMinutes(1));
        if (recentCount != null && recentCount > 0) {
            throw new IllegalStateException("验证码发送过于频繁，请 1 分钟后再试");
        }
        Long todayCount = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM email_verification_code
                        WHERE qq = ? AND created_at >= ?
                        """, Long.class, normalizedQq, LocalDateTime.now().toLocalDate().atStartOfDay());
        if (todayCount != null && todayCount >= 10) {
            throw new IllegalStateException("今日验证码发送次数已达上限");
        }
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        int expireMinutes = settingInt("email.code_expire_minutes", 10);
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(expireMinutes);

        jdbc.update("""
                        INSERT INTO email_verification_code(target_email, qq, code, purpose, used, expires_at)
                        VALUES(?, ?, ?, ?, FALSE, ?)
                        """,
                target,
                normalizedQq,
                code,
                normalizedPurpose,
                expiresAt
        );

        boolean smtpEnabled = settingBoolean("email.smtp_enabled", emailEnabled);
        boolean debugEnabled = settingBoolean("email.debug_code_enabled", emailDebug);
        if (smtpEnabled) {
            if (mailFrom == null || mailFrom.isBlank()) {
                throw new IllegalStateException("已启用 QQ 邮箱发送，但未配置 QQ_MAIL_USERNAME");
            }
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(mailFrom);
            message.setTo(target);
            message.setSubject("领域大模型验证码");
            message.setText("你的验证码是：" + code + "\n" + expireMinutes + " 分钟内有效，请勿转发给他人。");
            try {
                mailSender.send(message);
            } catch (MailException ex) {
                throw new IllegalStateException("QQ 邮箱验证码发送失败，请检查邮箱授权码和 SMTP 配置");
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("sent", true);
        result.put("target", target);
        result.put("expiresInMinutes", expireMinutes);
        result.put("deliveryMode", smtpEnabled ? "QQ_SMTP" : "LOCAL_DEBUG");
        if (debugEnabled) {
            result.put("debugCode", code);
        }
        return result;
    }

    private int settingInt(String key, int fallback) {
        try {
            List<String> values = jdbc.queryForList(
                    "SELECT setting_value FROM system_setting WHERE setting_key = ?",
                    String.class,
                    key
            );
            return values.isEmpty() ? fallback : Integer.parseInt(values.get(0));
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private boolean settingBoolean(String key, boolean fallback) {
        try {
            List<String> values = jdbc.queryForList(
                    "SELECT setting_value FROM system_setting WHERE setting_key = ?",
                    String.class,
                    key
            );
            return values.isEmpty() ? fallback : Boolean.parseBoolean(values.get(0));
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    @Transactional
    public Map<String, Object> register(RegisterRequest request) {
        validateRegisterRequest(request);
        String phone = normalizePhone(request.phone);
        String qq = normalizeQq(request.qq);
        validateCode(qq, request.emailCode, "REGISTER");
        ensureUnique(phone, qq);

        jdbc.update("""
                        INSERT INTO sys_user(nickname, phone, qq, school, college, password_hash, role, level, experience, level_name, created_at, updated_at)
                        VALUES(?, ?, ?, ?, ?, ?, 'STUDENT', 1, 0, '初学者', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """,
                request.nickname,
                phone,
                qq,
                request.school,
                request.college,
                passwordEncoder.encode(request.password)
        );
        markCodeUsed(qq, request.emailCode, "REGISTER");
        UserProfile user = userByAccount(phone);
        return tokenResponse(user);
    }

    private void validateRegisterRequest(RegisterRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("注册信息不能为空");
        }
        if (request.nickname == null || request.nickname.isBlank()) {
            throw new IllegalArgumentException("昵称不能为空");
        }
        if (request.phone == null || request.phone.isBlank()) {
            throw new IllegalArgumentException("手机号不能为空");
        }
        normalizePhone(request.phone);
        normalizeQq(request.qq);
        if (request.password == null || request.password.isBlank()) {
            throw new IllegalArgumentException("密码不能为空");
        }
        if (request.password.length() < 6) {
            throw new IllegalArgumentException("密码至少需要 6 位");
        }
    }

    @Transactional
    public Map<String, Object> resetPassword(ResetPasswordRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("重置密码信息不能为空");
        }
        String account = request.account == null || request.account.isBlank() ? request.qq : request.account.trim();
        if (account == null || account.isBlank()) {
            throw new IllegalArgumentException("登录账号不能为空");
        }
        if (request.password == null || request.password.isBlank()) {
            throw new IllegalArgumentException("新密码不能为空");
        }
        if (request.password.length() < 6) {
            throw new IllegalArgumentException("密码至少需要 6 位");
        }

        String requestedQq = normalizeQq(request.qq);
        String accountLookup = account.contains("@") ? normalizeQq(account) : account;
        List<ResetTarget> targets = jdbc.query(
                "SELECT id, qq FROM sys_user WHERE phone = ? OR qq = ? ORDER BY id",
                (rs, rowNum) -> new ResetTarget(rs.getLong("id"), rs.getString("qq")),
                account,
                accountLookup
        );
        if (targets.size() != 1) {
            throw new IllegalArgumentException("账号与 QQ 号不匹配");
        }
        ResetTarget target = targets.get(0);
        String ownerQq = normalizeQq(target.qq());
        if (!ownerQq.equals(requestedQq)) {
            throw new IllegalArgumentException("账号与 QQ 号不匹配");
        }

        validateCode(ownerQq, request.emailCode, "RESET_PASSWORD");
        jdbc.update(
                "UPDATE sys_user SET password_hash = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                passwordEncoder.encode(request.password),
                target.id()
        );
        markCodeUsed(ownerQq, request.emailCode, "RESET_PASSWORD");
        return Map.of("reset", true);
    }

    public UserProfile currentUser() {
        Long userId = CurrentUser.id().orElseThrow(() -> new IllegalStateException("请先登录"));
        return userById(userId);
    }

    public UserProfile updateProfile(UpdateProfileRequest request) {
        UserProfile user = currentUser();
        jdbc.update("""
                        UPDATE sys_user
                        SET nickname = ?, school = ?, college = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                valueOrDefault(request.nickname, user.nickname),
                valueOrDefault(request.school, user.school),
                valueOrDefault(request.college, user.college),
                user.id
        );
        return userById(user.id);
    }

    public Map<String, Object> progress() {
        UserProfile user = currentUser();
        Long completedResources = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user_resource_progress WHERE user_id = ? AND completed = TRUE",
                Long.class,
                user.id
        );
        Long rewardedResources = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user_resource_progress WHERE user_id = ? AND rewarded = TRUE",
                Long.class,
                user.id
        );
        Long experienceLogs = jdbc.queryForObject("SELECT COUNT(*) FROM experience_log WHERE user_id = ?", Long.class, user.id);
        Long questionAttempts = jdbc.queryForObject("SELECT COUNT(*) FROM question_attempt WHERE user_id = ?", Long.class, user.id);
        Long correctAnswers = jdbc.queryForObject("SELECT COUNT(*) FROM question_attempt WHERE user_id = ? AND correct = TRUE", Long.class, user.id);
        Long gameAttempts = jdbc.queryForObject("SELECT COUNT(*) FROM game_attempt WHERE user_id = ?", Long.class, user.id);
        Integer bestGameScore = jdbc.queryForObject("SELECT COALESCE(MAX(score), 0) FROM game_attempt WHERE user_id = ?", Integer.class, user.id);
        long attempts = questionAttempts == null ? 0 : questionAttempts;
        long correct = correctAnswers == null ? 0 : correctAnswers;
        Map<String, Object> result = new HashMap<>();
        result.put("user", user);
        result.put("completedResources", completedResources == null ? 0 : completedResources);
        result.put("rewardedResources", rewardedResources == null ? 0 : rewardedResources);
        result.put("experienceLogs", experienceLogs == null ? 0 : experienceLogs);
        result.put("questionAttempts", attempts);
        result.put("correctAnswers", correct);
        result.put("questionAccuracy", attempts == 0 ? 0 : (correct * 100 / attempts));
        result.put("gameAttempts", gameAttempts == null ? 0 : gameAttempts);
        result.put("bestGameScore", bestGameScore == null ? 0 : bestGameScore);
        result.put("completedVideos", countCompletedType(user.id, "VIDEO"));
        result.put("completedQuestions", countCompletedType(user.id, "QUESTION"));
        result.put("completedLabs", countCompletedType(user.id, "LAB"));
        result.put("completedGames", countCompletedType(user.id, "GAME"));
        result.put("completedCodes", countCompletedType(user.id, "CODE"));
        result.put("recentCompleted", recentCompleted(user.id));
        return result;
    }

    public List<Map<String, Object>> experienceLogs() {
        Long userId = CurrentUser.id().orElseThrow(() -> new IllegalStateException("请先登录"));
        return jdbc.query("""
                        SELECT id, source_type, source_id, amount, description, created_at
                        FROM experience_log
                        WHERE user_id = ?
                        ORDER BY created_at DESC, id DESC
                        LIMIT 100
                        """,
                (rs, rowNum) -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("sourceType", rs.getString("source_type"));
                    row.put("sourceId", rs.getLong("source_id"));
                    row.put("amount", rs.getInt("amount"));
                    row.put("description", rs.getString("description"));
                    row.put("createdAt", String.valueOf(rs.getTimestamp("created_at")));
                    return row;
                },
                userId
        );
    }

    public List<Map<String, Object>> questionAttempts(boolean wrongOnly) {
        Long userId = CurrentUser.id().orElseThrow(() -> new IllegalStateException("请先登录"));
        String sql = """
                        SELECT qa.id,
                               qa.resource_id,
                               qa.submitted_answer,
                               qa.correct_answer,
                               qa.correct,
                               qa.score,
                               qa.created_at,
                               r.title AS resource_title,
                               r.experience,
                               q.question_stem,
                               q.option_a,
                               q.option_b,
                               q.option_c,
                               q.option_d,
                               q.explanation,
                               c.title AS chapter_title,
                               co.id AS course_id,
                               co.title AS course_title
                        FROM question_attempt qa
                        JOIN learning_resource r ON r.id = qa.resource_id
                        JOIN question_detail q ON q.resource_id = r.id
                        JOIN course_chapter c ON c.id = r.chapter_id
                        JOIN course co ON co.id = c.course_id
                        WHERE qa.user_id = ?
                        """
                + (wrongOnly ? " AND qa.correct = FALSE\n" : "")
                + " ORDER BY qa.created_at DESC, qa.id DESC LIMIT 50";
        return jdbc.query(sql,
                (rs, rowNum) -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("resourceId", rs.getLong("resource_id"));
                    row.put("resourceTitle", rs.getString("resource_title"));
                    row.put("courseId", rs.getLong("course_id"));
                    row.put("courseTitle", rs.getString("course_title"));
                    row.put("chapterTitle", rs.getString("chapter_title"));
                    row.put("questionStem", rs.getString("question_stem"));
                    row.put("submittedAnswer", rs.getString("submitted_answer"));
                    row.put("correctAnswer", rs.getString("correct_answer"));
                    row.put("correct", rs.getBoolean("correct"));
                    row.put("score", rs.getInt("score"));
                    row.put("experience", rs.getInt("experience"));
                    row.put("explanation", rs.getString("explanation"));
                    row.put("options", Map.of(
                            "A", rs.getString("option_a"),
                            "B", rs.getString("option_b"),
                            "C", rs.getString("option_c"),
                            "D", rs.getString("option_d")
                    ));
                    row.put("createdAt", String.valueOf(rs.getTimestamp("created_at")));
                    return row;
                },
                userId
        );
    }

    private void ensureUnique(String phone, String qq) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE phone = ? OR qq = ?", Long.class, phone, qq);
        if (count != null && count > 0) {
            throw new IllegalArgumentException("手机号或 QQ 已注册");
        }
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

    private List<Map<String, Object>> recentCompleted(Long userId) {
        return jdbc.query("""
                        SELECT r.id, r.title, r.type, r.experience, c.title AS chapter_title, co.title AS course_title, p.completed_at
                        FROM user_resource_progress p
                        JOIN learning_resource r ON r.id = p.resource_id
                        JOIN course_chapter c ON c.id = r.chapter_id
                        JOIN course co ON co.id = c.course_id
                        WHERE p.user_id = ? AND p.completed = TRUE
                        ORDER BY p.completed_at DESC, p.updated_at DESC
                        LIMIT 8
                        """,
                (rs, rowNum) -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("title", rs.getString("title"));
                    row.put("type", rs.getString("type"));
                    row.put("experience", rs.getInt("experience"));
                    row.put("chapterTitle", rs.getString("chapter_title"));
                    row.put("courseTitle", rs.getString("course_title"));
                    row.put("completedAt", String.valueOf(rs.getTimestamp("completed_at")));
                    return row;
                },
                userId
        );
    }

    private void validateCode(String qq, String code, String purpose) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("验证码不能为空");
        }
        Long count = jdbc.queryForObject("""
                        SELECT COUNT(*)
                        FROM email_verification_code
                        WHERE qq = ? AND code = ? AND purpose = ? AND used = FALSE AND expires_at > CURRENT_TIMESTAMP
                        """,
                Long.class,
                qq,
                code,
                purpose
        );
        if (count == null || count == 0) {
            throw new IllegalArgumentException("验证码无效或已过期");
        }
    }

    private void markCodeUsed(String qq, String code, String purpose) {
        jdbc.update("UPDATE email_verification_code SET used = TRUE WHERE qq = ? AND code = ? AND purpose = ?", qq, code, purpose);
    }

    private Map<String, Object> tokenResponse(UserProfile user) {
        Map<String, Object> result = new HashMap<>();
        result.put("accessToken", jwtTokenService.createAccessToken(user));
        result.put("refreshToken", jwtTokenService.createRefreshToken(user));
        result.put("tokenType", "Bearer");
        result.put("expiresIn", jwtTokenService.accessTokenSeconds());
        result.put("user", user);
        return result;
    }

    private UserProfile userByAccount(String account) {
        return jdbc.queryForObject(
                "SELECT * FROM sys_user WHERE phone = ? OR qq = ? ORDER BY id LIMIT 1",
                (rs, rowNum) -> mapUser(rs),
                account,
                account
        );
    }

    private UserProfile userById(Long id) {
        return jdbc.queryForObject("SELECT * FROM sys_user WHERE id = ?", (rs, rowNum) -> mapUser(rs), id);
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

    private String normalizeQq(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("QQ 号不能为空");
        }
        String trimmed = value.trim();
        int atIndex = trimmed.indexOf('@');
        if (atIndex >= 0 && !trimmed.substring(atIndex).equalsIgnoreCase("@qq.com")) {
            throw new IllegalArgumentException("QQ 邮箱格式不正确");
        }
        String qq = atIndex > 0 ? trimmed.substring(0, atIndex) : trimmed;
        if (!qq.matches("[1-9]\\d{4,11}")) {
            throw new IllegalArgumentException("QQ 号格式不正确");
        }
        return qq;
    }

    private String normalizePhone(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("手机号不能为空");
        }
        String phone = value.trim();
        if (!phone.matches("1[3-9]\\d{9}")) {
            throw new IllegalArgumentException("手机号格式不正确");
        }
        return phone;
    }

    private String normalizePurpose(String purpose) {
        if ("RESET_PASSWORD".equalsIgnoreCase(purpose)) {
            return "RESET_PASSWORD";
        }
        return "REGISTER";
    }

    private String valueOrDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    public static class RegisterRequest {
        public String nickname;
        public String phone;
        public String qq;
        public String school;
        public String college;
        public String password;
        public String emailCode;
    }

    public static class ResetPasswordRequest {
        public String account;
        public String qq;
        public String password;
        public String emailCode;
    }

    public static class UpdateProfileRequest {
        public String nickname;
        public String school;
        public String college;
    }

    private record ResetTarget(long id, String qq) {
    }
}
