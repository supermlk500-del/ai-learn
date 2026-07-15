package com.aiplatform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlatformIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void publicCourseDoesNotRevealQuestionSolution() throws Exception {
        String body = mockMvc.perform(get("/api/learning/courses"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode root = objectMapper.readTree(body);
        List<JsonNode> questions = new ArrayList<>();
        root.path("data").forEach(course -> course.path("chapters").forEach(chapter ->
                chapter.path("resources").forEach(resource -> {
                    if ("QUESTION".equals(resource.path("type").asText())) {
                        questions.add(resource);
                    }
                })));

        assertThat(questions).isNotEmpty();
        assertThat(questions).allSatisfy(question -> {
            assertThat(question.path("correctAnswer").isNull()).isTrue();
            assertThat(question.path("explanation").isNull()).isTrue();
        });
    }

    @Test
    void answerSubmissionReturnsSolutionAndEnablesAiExplanation() throws Exception {
        String token = studentAccessToken();

        mockMvc.perform(post("/api/learning/questions/1002/ai-explanation")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/learning/questions/1002/submit")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"A\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.correct").value(false))
                .andExpect(jsonPath("$.data.correctAnswer").value("B"));

        mockMvc.perform(post("/api/learning/questions/1002/ai-explanation")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.correctAnswer").value("B"))
                .andExpect(jsonPath("$.data.explanation").isNotEmpty());
    }

    @Test
    void authorizationServerDiscoveryIsPublicAndAdminApiIsProtected() throws Exception {
        mockMvc.perform(get("/.well-known/openid-configuration"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorization_endpoint").value("http://localhost:8099/oauth2/authorize"))
                .andExpect(jsonPath("$.userinfo_endpoint").value("http://localhost:8099/userinfo"));

        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("登录状态无效，请重新登录"));

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + studentAccessToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("当前账号没有权限执行此操作"));
    }

    @Test
    @Transactional
    void passwordResetCodeMustBelongToTheRequestedAccount() throws Exception {
        long userId = 77_778L;
        String phone = "17777777778";
        String ownerQq = "97777778";
        String attackerQq = "98888888";
        jdbc.update("""
                INSERT INTO sys_user(id, nickname, phone, qq, password_hash, role, level, experience, level_name)
                VALUES(?, '密码归属测试用户', ?, ?, '{noop}Before123', 'STUDENT', 1, 0, '初学者')
                """, userId, phone, ownerQq);
        jdbc.update("""
                INSERT INTO email_verification_code(target_email, qq, code, purpose, used, expires_at)
                VALUES(?, ?, '654321', 'RESET_PASSWORD', FALSE, DATEADD('MINUTE', 10, CURRENT_TIMESTAMP))
                """, attackerQq + "@qq.com", attackerQq);

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"account":"17777777778","qq":"98888888","password":"Hacked123","emailCode":"654321"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("账号与 QQ 号不匹配"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"account":"17777777778","password":"Before123"}
                                """))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject(
                "SELECT used FROM email_verification_code WHERE qq = ? AND code = '654321'",
                Boolean.class,
                attackerQq
        )).isFalse();
    }

    @Test
    @Transactional
    void authWriteEndpointsRejectInvalidIdentityFormatsAndShortResetPassword() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"非法手机号","phone":"abc-123","qq":"97777779","password":"123456","emailCode":"000000"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("手机号格式不正确"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"非法QQ","phone":"17777777779","qq":"qq-invalid","password":"123456","emailCode":"000000"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("QQ 号格式不正确"));

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"account":"13800000000","qq":"123456","password":"1","emailCode":"000000"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("密码至少需要 6 位"));
    }

    @Test
    void unknownCourseReturnsNotFoundBusinessResponse() throws Exception {
        mockMvc.perform(get("/api/learning/courses/99999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.message").value("课程不存在"))
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    @Transactional
    void physicalUserDeletionRemovesSessionsAndVerificationCodes() throws Exception {
        long userId = 77_777L;
        String qq = "97777777";
        jdbc.update("""
                INSERT INTO sys_user(id, nickname, phone, qq, password_hash, role, level, experience, level_name)
                VALUES(?, '待删除测试用户', '17777777777', ?, '{noop}123456', 'STUDENT', 1, 0, '初学者')
                """, userId, qq);
        jdbc.update("""
                INSERT INTO email_verification_code(target_email, qq, code, purpose, used, expires_at)
                VALUES(?, ?, '123456', 'REGISTER', TRUE, DATEADD('MINUTE', 10, CURRENT_TIMESTAMP))
                """, qq + "@qq.com", qq);
        jdbc.update("""
                INSERT INTO question_session(
                    id, user_id, question_set_id, resource_id, source_type,
                    total_count, pass_score, expires_at
                ) VALUES('delete-user-question-session', ?, 1, 1002, 'SET', 1, 60,
                         DATEADD('MINUTE', 10, CURRENT_TIMESTAMP))
                """, userId);
        Long questionId = jdbc.queryForObject("SELECT MIN(id) FROM question_bank", Long.class);
        jdbc.update("""
                INSERT INTO question_session_item(session_id, question_id, sort_order)
                VALUES('delete-user-question-session', ?, 1)
                """, questionId);
        jdbc.update("""
                INSERT INTO game_session(
                    id, nonce, user_id, resource_id, game_version_id, status, expires_at
                ) VALUES('delete-user-game-session', 'delete-user-nonce', ?, 1004, 1, 'STARTED',
                         DATEADD('MINUTE', 10, CURRENT_TIMESTAMP))
                """, userId);

        mockMvc.perform(delete("/api/admin/users/{id}", userId)
                        .header("Authorization", "Bearer " + adminAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deleted").value(true));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE id = ?", Long.class, userId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM email_verification_code WHERE qq = ?", Long.class, qq)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM question_session WHERE user_id = ?", Long.class, userId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM question_session_item WHERE session_id = 'delete-user-question-session'", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM game_session WHERE user_id = ?", Long.class, userId)).isZero();
    }

    @Test
    void gameRequiresPassingScoreAndRewardsOnlyOnce() throws Exception {
        String token = studentAccessToken();

        mockMvc.perform(post("/api/learning/games/1004/complete")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":59,\"durationSeconds\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completed").value(false))
                .andExpect(jsonPath("$.data.experienceGained").value(0));

        mockMvc.perform(post("/api/learning/games/1004/complete")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":80,\"durationSeconds\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completed").value(true))
                .andExpect(jsonPath("$.data.experienceGained").value(25));

        mockMvc.perform(post("/api/learning/games/1004/complete")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":100,\"durationSeconds\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completed").value(true))
                .andExpect(jsonPath("$.data.experienceGained").value(0));
    }

    @Test
    void questionSetSessionSupportsGuestAndHidesSolutionsUntilSubmission() throws Exception {
        String body = mockMvc.perform(post("/api/learning/question-sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resourceId\":1002}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCount").value(org.hamcrest.Matchers.greaterThan(1)))
                .andExpect(jsonPath("$.data.questions[0].correctAnswer").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        JsonNode session = objectMapper.readTree(body).path("data");
        String sessionId = session.path("id").asText();
        long questionId = session.path("questions").get(0).path("id").asLong();

        mockMvc.perform(post("/api/learning/question-sessions/{sessionId}/questions/{questionId}/submit", sessionId, questionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"C\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.correct").value(true))
                .andExpect(jsonPath("$.data.correctAnswer").value("C"))
                .andExpect(jsonPath("$.data.experienceGained").value(0))
                .andExpect(jsonPath("$.data.authRequiredForReward").value(true));
    }

    @Test
    void questionItemRewardsOnlyOnceAcrossSessions() throws Exception {
        String token = studentAccessToken();
        int firstReward = submitFirstBasicQuestion(token);
        int secondReward = submitFirstBasicQuestion(token);

        assertThat(firstReward).isEqualTo(10);
        assertThat(secondReward).isZero();
    }

    @Test
    void packagedGameUsesServerSessionAndGuestGetsNoReward() throws Exception {
        String launchBody = mockMvc.perform(get("/api/learning/games/1004/launch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.launchUrl").value(org.hamcrest.Matchers.containsString("platformSession=")))
                .andReturn().getResponse().getContentAsString();
        JsonNode launch = objectMapper.readTree(launchBody).path("data");

        mockMvc.perform(post("/api/learning/game-sessions/{sessionId}/complete", launch.path("sessionId").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "nonce", launch.path("nonce").asText(),
                                "score", 85,
                                "durationSeconds", 30
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completed").value(true))
                .andExpect(jsonPath("$.data.experienceGained").value(0))
                .andExpect(jsonPath("$.data.authRequiredForReward").value(true));
    }

    @Test
    void adminCanDownloadAndPreviewQuestionWorkbook() throws Exception {
        String token = adminAccessToken();
        byte[] workbook = mockMvc.perform(get("/api/admin/question-bank/imports/template")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(workbook).isNotEmpty();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "questions.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                workbook
        );
        mockMvc.perform(multipart("/api/admin/question-bank/imports/preview")
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.questionCount").value(4))
                .andExpect(jsonPath("$.data.questionSetCount").value(1));
    }

    private int submitFirstBasicQuestion(String token) throws Exception {
        String body = mockMvc.perform(post("/api/learning/question-sessions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resourceId\":1002}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode session = objectMapper.readTree(body).path("data");
        long questionId = session.path("questions").get(0).path("id").asLong();
        String result = mockMvc.perform(post(
                        "/api/learning/question-sessions/{sessionId}/questions/{questionId}/submit",
                        session.path("id").asText(), questionId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"C\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.correct").value(true))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(result).path("data").path("experienceGained").asInt();
    }

    private String studentAccessToken() throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"13800000000\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).path("data").path("accessToken").asText();
    }

    private String adminAccessToken() throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"admin\",\"password\":\"admin\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).path("data").path("accessToken").asText();
    }
}
