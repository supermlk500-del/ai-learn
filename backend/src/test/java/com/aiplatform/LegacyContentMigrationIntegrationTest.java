package com.aiplatform;

import com.aiplatform.service.LegacyContentMigrationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:legacy-migration-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=0",
        "spring.sql.init.data-locations=classpath:db/platform-seed-h2.sql",
        "app.storage.legacy-content-dir=../legacy-content",
        "app.storage.game-dir=../game-content",
        "app.storage.question-asset-dir=../question-assets",
        "app.storage.upload-dir=target/test-legacy-uploads",
        "app.email.enabled=false",
        "app.email.debug=true"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class LegacyContentMigrationIntegrationTest {
    private static final String VIDEO_HASH = "4a5bd3eb5a1efb995805f3c21600647375806a9fc0a17549e7812347a8194175";

    @Autowired
    private LegacyContentMigrationService migrationService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void seedTheExistingCourseThatMustBeAdopted() throws Exception {
        Long existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM course WHERE course_code IN ('01', 'ML-LR')", Long.class);
        if (existing != null && existing > 0) {
            return;
        }
        jdbc.update("""
                INSERT INTO tech_category(name, parent_id, level_required, sort_order, created_at, updated_at)
                VALUES('机器学习', NULL, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """);
        Long categoryId = jdbc.queryForObject("SELECT MAX(id) FROM tech_category", Long.class);
        jdbc.update("""
                INSERT INTO course(
                    course_code, category_id, category_name, title, description, difficulty,
                    progress, total_experience, sort_order, created_at, updated_at
                ) VALUES('01', ?, '机器学习', '回归预测', '管理员已经创建的课程', 1, 0, 0, 0,
                         CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, categoryId);
        Long courseId = jdbc.queryForObject("SELECT MAX(id) FROM course", Long.class);
        jdbc.update("""
                INSERT INTO course_chapter(
                    chapter_code, course_id, title, description, progress, sort_order, created_at, updated_at
                ) VALUES('01', ?, '视频学习', '基础视频学习', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, courseId);
        Long chapterId = jdbc.queryForObject("SELECT MAX(id) FROM course_chapter", Long.class);

        Path uploadRoot = Path.of("target/test-legacy-uploads").toAbsolutePath().normalize();
        Path source = Path.of("../legacy-content/files/videos/线性回归.mp4").toAbsolutePath().normalize();
        Path target = uploadRoot.resolve("existing/线性回归.mp4");
        Files.createDirectories(target.getParent());
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        jdbc.update("""
                INSERT INTO file_resource(
                    original_name, stored_name, relative_path, file_type, extension,
                    size_bytes, mime_type, created_by, created_at
                ) VALUES('线性回归.mp4', '线性回归.mp4', 'existing/线性回归.mp4', 'VIDEO', 'mp4',
                         ?, 'video/mp4', 99, CURRENT_TIMESTAMP)
                """, Files.size(target));
        Long fileId = jdbc.queryForObject("SELECT MAX(id) FROM file_resource", Long.class);
        jdbc.update("""
                INSERT INTO learning_resource(
                    chapter_id, type, title, file_name, file_resource_id, difficulty,
                    experience, completed, rewarded, sort_order, created_at, updated_at
                ) VALUES(?, 'VIDEO', '线性回归', '线性回归', ?, 1, 20,
                         FALSE, FALSE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, chapterId, fileId);
    }

    @Test
    void migrationAdoptsExistingCourseAndIsIdempotent() throws Exception {
        Long originalCourseId = jdbc.queryForObject("SELECT id FROM course WHERE course_code = '01'", Long.class);
        Long originalChapterId = jdbc.queryForObject("SELECT id FROM course_chapter WHERE chapter_code = '01'", Long.class);
        Long originalVideoId = jdbc.queryForObject("SELECT id FROM learning_resource WHERE title = '线性回归'", Long.class);
        Long originalFileId = jdbc.queryForObject("SELECT file_resource_id FROM learning_resource WHERE id = ?", Long.class, originalVideoId);

        Map<String, Object> preview = migrationService.preview();
        assertThat(preview.get("valid")).isEqualTo(true);

        Map<String, Object> first = migrationService.execute();
        assertThat(first.get("migrated")).isEqualTo(true);
        assertMigrationCounts();
        assertThat(jdbc.queryForObject("SELECT id FROM course WHERE course_code = 'ML-LR'", Long.class))
                .isEqualTo(originalCourseId);
        assertThat(jdbc.queryForObject("SELECT title FROM course WHERE id = ?", String.class, originalCourseId))
                .isEqualTo("回归预测");
        assertThat(jdbc.queryForObject("SELECT id FROM course_chapter WHERE chapter_code = 'ML-LR-01'", Long.class))
                .isEqualTo(originalChapterId);
        assertThat(jdbc.queryForObject("SELECT id FROM learning_resource WHERE title = '线性回归课程视频'", Long.class))
                .isEqualTo(originalVideoId);
        assertThat(jdbc.queryForObject("SELECT file_resource_id FROM learning_resource WHERE id = ?", Long.class, originalVideoId))
                .isEqualTo(originalFileId);
        assertThat(fileHash(originalFileId)).isEqualTo(VIDEO_HASH);
        assertRegisteredFilesMatchManifest();

        Map<String, List<Long>> idsBefore = snapshotIds();
        migrationService.execute();
        assertMigrationCounts();
        assertRegisteredFilesMatchManifest();
        assertThat(snapshotIds()).isEqualTo(idsBefore);
        assertThat(jdbc.queryForObject("SELECT title FROM course WHERE id = ?", String.class, originalCourseId))
                .isEqualTo("回归预测");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM content_migration_record", Long.class)).isEqualTo(123L);
    }

    @Test
    void migrationUpdatesManagedFileInPlaceAndRemovesManagedOrphans() throws Exception {
        migrationService.execute();
        Long cnnFileId = jdbc.queryForObject("""
                SELECT target_id FROM content_migration_record
                WHERE migration_key = 'asset.lab.cnn'
                """, Long.class);
        assertThat(cnnFileId).isNotNull();

        Path uploadRoot = Path.of("target/test-legacy-uploads").toAbsolutePath().normalize();
        Path staleFile = uploadRoot.resolve("legacy/stale/old-cnn.ipynb");
        Path orphanFile = uploadRoot.resolve("legacy/orphan/orphan.tmp");
        Files.createDirectories(staleFile.getParent());
        Files.createDirectories(orphanFile.getParent());
        Files.writeString(staleFile, "stale notebook");
        Files.writeString(orphanFile, "orphan file");
        jdbc.update("UPDATE file_resource SET relative_path = ?, size_bytes = ? WHERE id = ?",
                "legacy/stale/old-cnn.ipynb", Files.size(staleFile), cnnFileId);
        jdbc.update("""
                INSERT INTO file_resource(
                    original_name, stored_name, relative_path, file_type, extension,
                    size_bytes, mime_type, created_by, created_at
                ) VALUES('orphan.tmp', 'orphan.tmp', 'legacy/orphan/orphan.tmp', 'CODE', 'tmp',
                         ?, 'application/octet-stream', 99, CURRENT_TIMESTAMP)
                """, Files.size(orphanFile));
        Long orphanId = jdbc.queryForObject("SELECT MAX(id) FROM file_resource", Long.class);

        Map<String, Object> result = migrationService.execute();

        assertThat(jdbc.queryForObject("""
                SELECT target_id FROM content_migration_record
                WHERE migration_key = 'asset.lab.cnn'
                """, Long.class)).isEqualTo(cnnFileId);
        String restoredRelativePath = jdbc.queryForObject(
                "SELECT relative_path FROM file_resource WHERE id = ?", String.class, cnnFileId);
        Path restoredFile = uploadRoot.resolve(restoredRelativePath).normalize();
        Path expectedFile = Path.of("../legacy-content/files/labs/CNNImage.ipynb").toAbsolutePath().normalize();
        assertThat(Files.mismatch(expectedFile, restoredFile)).isEqualTo(-1L);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM file_resource WHERE id = ?", Long.class, orphanId)).isZero();
        assertThat(Files.exists(staleFile)).isFalse();
        assertThat(Files.exists(orphanFile)).isFalse();
        assertThat(count("SELECT COUNT(*) FROM file_resource")).isEqualTo(9L);
        assertThat(((Map<?, ?>) result.get("statistics")).get("file.removed")).isEqualTo(1);
        assertRegisteredFilesMatchManifest();
    }

    @Test
    void migratedContentWorksAcrossAdminGuestStudentAndAllGames() throws Exception {
        migrationService.execute();

        mockMvc.perform(get("/api/admin/migrations/legacy-content/preview"))
                .andExpect(status().isUnauthorized());
        String adminToken = accessToken("admin", "admin");
        mockMvc.perform(get("/api/admin/migrations/legacy-content/preview")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.summary.questionCount").value(50))
                .andExpect(jsonPath("$.data.summary.gameCount").value(8));
        mockMvc.perform(post("/api/admin/migrations/legacy-content")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.database.legacyCourses").value(4))
                .andExpect(jsonPath("$.data.database.legacyFiles").value(9))
                .andExpect(jsonPath("$.data.database.orphanManagedFiles").value(0))
                .andExpect(jsonPath("$.data.database.legacyGames").value(8));

        mockMvc.perform(get("/api/learning/courses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4));

        Long basicResourceId = jdbc.queryForObject(
                "SELECT resource_id FROM question_set WHERE set_code = 'ML-LR-BASIC'", Long.class);
        String sessionBody = mockMvc.perform(post("/api/learning/question-sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resourceId\":" + basicResourceId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCount").value(10))
                .andExpect(jsonPath("$.data.questions[0].correctAnswer").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        JsonNode firstQuestion = objectMapper.readTree(sessionBody).path("data").path("questions").get(0);
        assertThat(firstQuestion.path("stem").asText()).isNotBlank();

        String studentToken = accessToken("13800000000", "123456");
        Long videoId = jdbc.queryForObject(
                "SELECT id FROM learning_resource WHERE title = '线性回归课程视频'", Long.class);
        byte[] video = mockMvc.perform(get("/api/learning/resources/{id}/file", videoId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(video)))
                .isEqualTo(VIDEO_HASH);

        mockMvc.perform(post("/api/learning/videos/{id}/progress", videoId)
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"progressPercent\":100,\"currentSeconds\":60,\"durationSeconds\":60}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.experienceGained").value(20));
        mockMvc.perform(post("/api/learning/videos/{id}/progress", videoId)
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"progressPercent\":100,\"currentSeconds\":60,\"durationSeconds\":60}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.experienceGained").value(0));

        Long linearGameId = jdbc.queryForObject(
                "SELECT resource_id FROM game_definition WHERE game_code = 'linear-regression'", Long.class);
        String linearLaunchBody = mockMvc.perform(get("/api/learning/games/{id}/launch", linearGameId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.authenticated").value(true))
                .andReturn().getResponse().getContentAsString();
        JsonNode linearLaunch = objectMapper.readTree(linearLaunchBody).path("data");
        mockMvc.perform(post("/api/learning/game-sessions/{id}/complete", linearLaunch.path("sessionId").asText())
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nonce", linearLaunch.path("nonce").asText(),
                                "score", 100,
                                "durationSeconds", 30,
                                "evidence", Map.of("completion", "both-regression-objectives")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completed").value(true))
                .andExpect(jsonPath("$.data.experienceGained").value(25));

        String repeatLaunchBody = mockMvc.perform(get("/api/learning/games/{id}/launch", linearGameId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode repeatLaunch = objectMapper.readTree(repeatLaunchBody).path("data");
        mockMvc.perform(post("/api/learning/game-sessions/{id}/complete", repeatLaunch.path("sessionId").asText())
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nonce", repeatLaunch.path("nonce").asText(),
                                "score", 100,
                                "durationSeconds", 30,
                                "evidence", Map.of("completion", "both-regression-objectives")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.experienceGained").value(0));

        List<Map<String, Object>> games = jdbc.queryForList("""
                SELECT d.game_code, d.resource_id, v.entry_path
                FROM game_definition d
                JOIN game_version v ON v.id = d.active_version_id
                ORDER BY d.game_code
                """);
        assertThat(games).hasSize(8);
        for (Map<String, Object> game : games) {
            long resourceId = ((Number) value(game, "resource_id")).longValue();
            String launchBody = mockMvc.perform(get("/api/learning/games/{id}/launch", resourceId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.authenticated").value(false))
                    .andReturn().getResponse().getContentAsString();
            JsonNode launch = objectMapper.readTree(launchBody).path("data");
            String launchPath = launch.path("launchUrl").asText().split("\\?", 2)[0];
            mockMvc.perform(get(launchPath))
                    .andExpect(status().isOk());
            mockMvc.perform(post("/api/learning/game-sessions/{id}/complete", launch.path("sessionId").asText())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "nonce", launch.path("nonce").asText(),
                                    "score", 100,
                                    "durationSeconds", 30,
                                    "evidence", Map.of("integrationTest", true)
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.completed").value(true))
                    .andExpect(jsonPath("$.data.experienceGained").value(0));
        }
        mockMvc.perform(get("/games/platform-game-sdk.js")).andExpect(status().isOk());
        mockMvc.perform(get("/games/builtin-adapter.js")).andExpect(status().isOk());
    }

    private void assertMigrationCounts() {
        assertThat(count("SELECT COUNT(*) FROM course")).isEqualTo(4L);
        assertThat(count("SELECT COUNT(*) FROM course_chapter")).isEqualTo(13L);
        assertThat(count("SELECT COUNT(*) FROM learning_resource")).isEqualTo(22L);
        assertThat(count("SELECT COUNT(*) FROM question_bank")).isEqualTo(50L);
        assertThat(count("SELECT COUNT(*) FROM question_set")).isEqualTo(5L);
        assertThat(count("SELECT COUNT(*) FROM question_set_question")).isEqualTo(50L);
        assertThat(count("SELECT COUNT(*) FROM game_definition")).isEqualTo(8L);
        assertThat(count("SELECT COUNT(*) FROM game_version")).isEqualTo(8L);
        assertThat(count("SELECT COUNT(*) FROM file_resource")).isEqualTo(9L);
        assertThat(count("""
                SELECT COUNT(*) FROM file_resource f
                WHERE f.relative_path LIKE 'legacy/%'
                  AND NOT EXISTS (SELECT 1 FROM learning_resource r WHERE r.file_resource_id = f.id)
                  AND NOT EXISTS (
                      SELECT 1 FROM content_migration_record m
                      WHERE m.content_type = 'FILE' AND m.target_id = f.id
                  )
                """)).isZero();
        assertThat(count("SELECT COUNT(*) FROM learning_resource WHERE type = 'QUESTION' AND difficulty = 1"))
                .isEqualTo(5L);
        assertThat(count("SELECT COUNT(*) FROM learning_resource WHERE difficulty > 2")).isZero();
        assertThat(count("SELECT COUNT(*) FROM game_definition WHERE active_version_id IS NOT NULL AND status = 'PUBLISHED'"))
                .isEqualTo(8L);
    }

    private Map<String, List<Long>> snapshotIds() {
        return Map.of(
                "courses", jdbc.queryForList("SELECT id FROM course ORDER BY id", Long.class),
                "chapters", jdbc.queryForList("SELECT id FROM course_chapter ORDER BY id", Long.class),
                "resources", jdbc.queryForList("SELECT id FROM learning_resource ORDER BY id", Long.class),
                "questions", jdbc.queryForList("SELECT id FROM question_bank ORDER BY id", Long.class),
                "games", jdbc.queryForList("SELECT id FROM game_definition ORDER BY id", Long.class)
        );
    }

    private String accessToken(String account, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("account", account, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).path("data").path("accessToken").asText();
    }

    private String fileHash(Long fileId) throws Exception {
        String relativePath = jdbc.queryForObject(
                "SELECT relative_path FROM file_resource WHERE id = ?", String.class, fileId);
        Path path = Path.of("target/test-legacy-uploads").toAbsolutePath().normalize().resolve(relativePath);
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
    }

    private void assertRegisteredFilesMatchManifest() throws Exception {
        JsonNode assets = objectMapper.readTree(Path.of("../legacy-content/manifest.json").toFile()).path("assets");
        Map<String, JsonNode> expectedByKey = new HashMap<>();
        assets.forEach(asset -> expectedByKey.put(asset.path("key").asText(), asset));

        List<Map<String, Object>> registered = jdbc.queryForList("""
                SELECT m.migration_key, m.source_hash, f.relative_path, f.size_bytes
                FROM content_migration_record m
                JOIN file_resource f ON f.id = m.target_id
                WHERE m.content_type = 'FILE'
                ORDER BY m.migration_key
                """);
        assertThat(registered).hasSize(assets.size());

        Path uploadRoot = Path.of("target/test-legacy-uploads").toAbsolutePath().normalize();
        for (Map<String, Object> row : registered) {
            String key = String.valueOf(value(row, "migration_key"));
            JsonNode asset = expectedByKey.get(key);
            assertThat(asset).as("manifest asset %s", key).isNotNull();
            assertThat(String.valueOf(value(row, "source_hash")))
                    .isEqualToIgnoringCase(asset.path("sha256").asText());
            assertThat(((Number) value(row, "size_bytes")).longValue())
                    .isEqualTo(asset.path("sizeBytes").asLong());

            Path file = uploadRoot.resolve(String.valueOf(value(row, "relative_path"))).normalize();
            assertThat(file).startsWith(uploadRoot);
            assertThat(file).isRegularFile();
            assertThat(Files.size(file)).isEqualTo(asset.path("sizeBytes").asLong());
            assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))))
                    .isEqualToIgnoringCase(asset.path("sha256").asText());
        }
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0L : value;
    }

    private Object value(Map<String, Object> row, String key) {
        return row.entrySet().stream()
                .filter(entry -> entry.getKey().equalsIgnoreCase(key))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElseThrow();
    }
}
