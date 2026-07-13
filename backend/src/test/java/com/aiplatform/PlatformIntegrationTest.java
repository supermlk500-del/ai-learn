package com.aiplatform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
