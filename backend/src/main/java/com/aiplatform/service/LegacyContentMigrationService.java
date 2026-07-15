package com.aiplatform.service;

import com.aiplatform.config.StoragePathResolver;
import com.aiplatform.security.CurrentUser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class LegacyContentMigrationService {
    private static final int EXPECTED_COURSES = 4;
    private static final int EXPECTED_CHAPTERS = 13;
    private static final int EXPECTED_QUESTIONS = 50;
    private static final int EXPECTED_QUESTION_SETS = 5;
    private static final int EXPECTED_GAMES = 8;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final Path legacyRoot;
    private final Path uploadRoot;
    private final Path gameRoot;

    public LegacyContentMigrationService(
            JdbcTemplate jdbc,
            ObjectMapper objectMapper,
            @Value("${app.storage.legacy-content-dir:../legacy-content}") String legacyContentDir,
            @Value("${app.storage.upload-dir}") String uploadDir,
            @Value("${app.storage.game-dir}") String gameDir
    ) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.legacyRoot = StoragePathResolver.resolveExistingDirectory(legacyContentDir);
        this.uploadRoot = Path.of(uploadDir).toAbsolutePath().normalize();
        this.gameRoot = StoragePathResolver.resolveExistingDirectory(gameDir);
    }

    public Map<String, Object> preview() {
        ensureRegistryTable();
        JsonNode manifest = loadManifest();
        Validation validation = validate(manifest);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("valid", validation.issues().isEmpty());
        result.put("bundleVersion", text(manifest, "bundleVersion"));
        result.put("summary", objectMapper.convertValue(manifest.path("summary"), Map.class));
        result.put("issues", validation.issues());
        result.put("legacyContentDirectory", legacyRoot.toString());
        result.put("gameDirectory", gameRoot.toString());
        result.put("registeredRecords", count("SELECT COUNT(*) FROM content_migration_record"));
        result.put("existingTarget", existingTargetSummary());
        result.put("excluded", objectMapper.convertValue(manifest.path("excluded"), List.class));
        return result;
    }

    @Transactional
    public Map<String, Object> execute() {
        ensureRegistryTable();
        JsonNode manifest = loadManifest();
        Validation validation = validate(manifest);
        if (!validation.issues().isEmpty()) {
            throw new IllegalStateException("旧版内容包校验失败：" + String.join("；", validation.issues()));
        }

        MigrationStats stats = new MigrationStats();
        Map<String, Long> assetIds = migrateAssets(manifest.path("assets"), stats);
        Map<String, Long> categoryIds = migrateCategories(manifest.path("categories"), stats);
        Map<String, GamePackage> gamePackages = loadGamePackages(manifest.path("games"));
        ContentTargets targets = migrateCourseTree(
                manifest.path("courses"), categoryIds, assetIds, gamePackages, stats);
        Map<String, Long> questionIds = migrateQuestions(
                manifest.path("questions"), targets.courseIds(), targets.chapterIds(), stats);
        migrateQuestionSets(
                manifest.path("questionSets"), targets, questionIds, stats);
        migrateGames(manifest.path("games"), targets.resourceIds(), gamePackages, stats);
        cleanupOrphanedManagedFiles(stats);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("migrated", true);
        result.put("bundleVersion", text(manifest, "bundleVersion"));
        result.put("statistics", stats.values());
        result.put("adoptedExisting", stats.adoptedKeys());
        result.put("database", databaseSummary());
        result.put("registeredRecords", count("SELECT COUNT(*) FROM content_migration_record"));
        result.put("message", "旧版课程内容迁移完成；再次执行会更新同一批业务数据，不会重复创建");
        return result;
    }

    private Map<String, Long> migrateAssets(JsonNode assets, MigrationStats stats) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (JsonNode asset : assets) {
            String key = text(asset, "key");
            Path source = safeResolve(legacyRoot, text(asset, "path"));
            String expectedHash = text(asset, "sha256").toLowerCase(Locale.ROOT);
            long expectedSize = asset.path("sizeBytes").asLong();

            Long id = recordedTarget(key, "file_resource");
            if (id != null && fileResourceMatches(id, expectedHash, expectedSize)) {
                result.put(key, id);
                stats.updated("file");
                continue;
            }

            if (id != null) {
                String previousPath = jdbc.queryForObject(
                        "SELECT relative_path FROM file_resource WHERE id = ?", String.class, id);
                StoredAsset stored = storeAsset(asset, source, expectedHash);
                jdbc.update("""
                        UPDATE file_resource
                        SET original_name = ?, stored_name = ?, relative_path = ?, file_type = ?,
                            extension = ?, size_bytes = ?, mime_type = ?
                        WHERE id = ?
                        """, stored.originalName(), stored.storedName(), stored.relativePath(),
                        text(asset, "fileType"), stored.extension(), expectedSize,
                        text(asset, "mimeType"), id);
                record(key, "FILE", id, text(asset, "sourcePath"), expectedHash, asset);
                result.put(key, id);
                stats.updated("file");
                if (!Objects.equals(previousPath, stored.relativePath())) {
                    deleteManagedFileAfterCommitIfUnreferenced(previousPath);
                }
                continue;
            }

            id = findExistingFile(expectedHash, expectedSize);
            if (id != null) {
                record(key, "FILE", id, text(asset, "sourcePath"), expectedHash, asset);
                result.put(key, id);
                stats.adopted("file", key);
                continue;
            }

            StoredAsset stored = storeAsset(asset, source, expectedHash);
            id = insertAndId("""
                    INSERT INTO file_resource(
                        original_name, stored_name, relative_path, file_type, extension,
                        size_bytes, mime_type, created_by, created_at
                    ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                    """, stored.originalName(), stored.storedName(), stored.relativePath(),
                    text(asset, "fileType"), stored.extension(),
                    expectedSize, text(asset, "mimeType"), CurrentUser.id().orElse(null));
            record(key, "FILE", id, text(asset, "sourcePath"), expectedHash, asset);
            result.put(key, id);
            stats.created("file");
            if (!fileResourceMatches(id, expectedHash, expectedSize)) {
                throw new IllegalStateException("迁移文件登记后校验失败：" + stored.originalName());
            }
        }
        return result;
    }

    private StoredAsset storeAsset(JsonNode asset, Path source, String expectedHash) {
        String originalName = text(asset, "originalName");
        String extension = extension(originalName);
        String storedName = expectedHash + (extension.isBlank() ? "" : "." + extension);
        Path target = uploadRoot.resolve("legacy").resolve(expectedHash.substring(0, 2)).resolve(storedName).normalize();
        if (!target.startsWith(uploadRoot.resolve("legacy").normalize())) {
            throw new IllegalStateException("迁移文件目标路径非法：" + originalName);
        }
        try {
            Files.createDirectories(target.getParent());
            if (Files.exists(target)) {
                if (!expectedHash.equals(sha256(target))) {
                    throw new IllegalStateException("迁移目标已有同名但内容不同的文件：" + target);
                }
            } else {
                Files.copy(source, target, StandardCopyOption.COPY_ATTRIBUTES);
                deleteOnRollback(target);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("复制迁移文件失败：" + originalName, ex);
        }
        String relativePath = uploadRoot.relativize(target).toString().replace('\\', '/');
        return new StoredAsset(originalName, storedName, relativePath, extension);
    }

    private void cleanupOrphanedManagedFiles(MigrationStats stats) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT f.id, f.relative_path
                FROM file_resource f
                WHERE f.relative_path LIKE 'legacy/%'
                  AND NOT EXISTS (
                      SELECT 1 FROM learning_resource r WHERE r.file_resource_id = f.id
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM content_migration_record m
                      WHERE m.content_type = 'FILE' AND m.target_id = f.id
                  )
                ORDER BY f.id
                """);
        for (Map<String, Object> row : rows) {
            Long id = number(row, "id");
            String relativePath = string(row, "relative_path");
            if (id == null) {
                continue;
            }
            jdbc.update("DELETE FROM file_resource WHERE id = ?", id);
            deleteManagedFileAfterCommitIfUnreferenced(relativePath);
            stats.removed("file");
        }
    }

    private void deleteManagedFileAfterCommitIfUnreferenced(String relativePath) {
        if (relativePath == null || relativePath.isBlank()
                || !relativePath.replace('\\', '/').startsWith("legacy/")) {
            return;
        }
        if (count("SELECT COUNT(*) FROM file_resource WHERE relative_path = ?", relativePath) > 0) {
            return;
        }
        Path managedRoot = uploadRoot.resolve("legacy").normalize();
        Path target = uploadRoot.resolve(relativePath).normalize();
        if (!target.startsWith(managedRoot)) {
            return;
        }
        Runnable delete = () -> {
            try {
                if (count("SELECT COUNT(*) FROM file_resource WHERE relative_path = ?", relativePath) > 0) {
                    return;
                }
            } catch (RuntimeException ignored) {
                // If the committed reference state cannot be verified, retaining the file is safer.
                return;
            }
            try {
                Files.deleteIfExists(target);
                Path parent = target.getParent();
                while (parent != null && parent.startsWith(managedRoot) && !parent.equals(managedRoot)) {
                    Files.deleteIfExists(parent);
                    parent = parent.getParent();
                }
            } catch (IOException ignored) {
                // A concurrent reference or non-empty directory is safer to leave than to delete aggressively.
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    delete.run();
                }
            });
        } else {
            delete.run();
        }
    }

    private Map<String, Long> migrateCategories(JsonNode categories, MigrationStats stats) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (JsonNode category : categories) {
            String key = text(category, "key");
            String name = text(category, "name");
            Long id = recordedTarget(key, "tech_category");
            if (id == null) {
                id = unique(ids("SELECT id FROM tech_category WHERE name = ? ORDER BY id", name), "技术分类 " + name);
            }
            if (id == null) {
                id = insertAndId("""
                        INSERT INTO tech_category(name, parent_id, level_required, sort_order, created_at, updated_at)
                        VALUES(?, NULL, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """, name, integer(category, "levelRequired", 1), integer(category, "sortOrder", 0));
                stats.created("category");
            } else {
                jdbc.update("""
                        UPDATE tech_category
                        SET level_required = ?, sort_order = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """, integer(category, "levelRequired", 1), integer(category, "sortOrder", 0), id);
                stats.updated("category");
            }
            record(key, "CATEGORY", id, null, null, category);
            result.put(key, id);
        }
        return result;
    }

    private ContentTargets migrateCourseTree(
            JsonNode courses,
            Map<String, Long> categoryIds,
            Map<String, Long> assetIds,
            Map<String, GamePackage> gamePackages,
            MigrationStats stats
    ) {
        Map<String, Long> courseIds = new LinkedHashMap<>();
        Map<String, Long> chapterIds = new LinkedHashMap<>();
        Map<String, Long> resourceIds = new LinkedHashMap<>();

        for (JsonNode course : courses) {
            String courseKey = text(course, "key");
            Long categoryId = required(categoryIds, text(course, "categoryKey"));
            String categoryName = jdbc.queryForObject(
                    "SELECT name FROM tech_category WHERE id = ?", String.class, categoryId);
            LookupResult courseLookup = findCourse(course, categoryId);
            Long courseId = courseLookup.id();
            if (courseId == null) {
                courseId = insertAndId("""
                        INSERT INTO course(
                            course_code, category_id, category_name, title, description, difficulty,
                            progress, total_experience, sort_order, created_at, updated_at
                        ) VALUES(?, ?, ?, ?, ?, ?, 0, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """, text(course, "courseCode"), categoryId, categoryName, text(course, "title"),
                        text(course, "description"), integer(course, "difficulty", 1),
                        integer(course, "totalExperience", 0), integer(course, "sortOrder", 0));
                stats.created("course");
            } else {
                String title = text(course, "title");
                if (course.path("preserveAdoptedTitle").asBoolean(false)) {
                    title = jdbc.queryForObject("SELECT title FROM course WHERE id = ?", String.class, courseId);
                }
                jdbc.update("""
                        UPDATE course
                        SET course_code = ?, category_id = ?, category_name = ?, title = ?, description = ?,
                            difficulty = ?, total_experience = ?, sort_order = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """, text(course, "courseCode"), categoryId, categoryName, title,
                        text(course, "description"), integer(course, "difficulty", 1),
                        integer(course, "totalExperience", 0), integer(course, "sortOrder", 0), courseId);
                if (courseLookup.adoptedAlias()) {
                    stats.adopted("course", courseKey);
                } else {
                    stats.updated("course");
                }
            }
            record(courseKey, "COURSE", courseId, null, null, course);
            courseIds.put(courseKey, courseId);

            for (JsonNode chapter : course.path("chapters")) {
                String chapterKey = text(chapter, "key");
                LookupResult chapterLookup = findChapter(chapter, courseId);
                Long chapterId = chapterLookup.id();
                if (chapterId == null) {
                    chapterId = insertAndId("""
                            INSERT INTO course_chapter(
                                chapter_code, course_id, title, description, progress, sort_order,
                                created_at, updated_at
                            ) VALUES(?, ?, ?, ?, 0, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                            """, text(chapter, "chapterCode"), courseId, text(chapter, "title"),
                            text(chapter, "description"), integer(chapter, "sortOrder", 0));
                    stats.created("chapter");
                } else {
                    jdbc.update("""
                            UPDATE course_chapter
                            SET chapter_code = ?, course_id = ?, title = ?, description = ?,
                                sort_order = ?, updated_at = CURRENT_TIMESTAMP
                            WHERE id = ?
                            """, text(chapter, "chapterCode"), courseId, text(chapter, "title"),
                            text(chapter, "description"), integer(chapter, "sortOrder", 0), chapterId);
                    if (chapterLookup.adoptedAlias()) {
                        stats.adopted("chapter", chapterKey);
                    } else {
                        stats.updated("chapter");
                    }
                }
                record(chapterKey, "CHAPTER", chapterId, null, null, chapter);
                chapterIds.put(chapterKey, chapterId);

                for (JsonNode resource : chapter.path("resources")) {
                    String resourceKey = text(resource, "key");
                    Long resourceId = findResource(resource, chapterId);
                    boolean adopted = resourceId != null && recordedTarget(resourceKey, "learning_resource") == null;
                    String type = text(resource, "type");
                    Long fileResourceId = resource.hasNonNull("assetKey")
                            ? required(assetIds, text(resource, "assetKey")) : null;
                    String fileName = resource.path("fileName").asText("");
                    if (resource.hasNonNull("gameCode")) {
                        GamePackage game = gamePackages.get(text(resource, "gameCode"));
                        if (game == null) {
                            throw new IllegalStateException("资源引用了不存在的游戏：" + text(resource, "gameCode"));
                        }
                        fileName = "/games/" + game.packagePath() + "/" + game.entryPath();
                    }

                    if (resourceId == null) {
                        resourceId = insertAndId("""
                                INSERT INTO learning_resource(
                                    chapter_id, type, title, file_name, file_resource_id, difficulty,
                                    experience, completed, rewarded, sort_order, created_at, updated_at
                                ) VALUES(?, ?, ?, ?, ?, ?, ?, FALSE, FALSE, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                                """, chapterId, type, text(resource, "title"), emptyToNull(fileName), fileResourceId,
                                integer(resource, "difficulty", 1), integer(resource, "experience", 0),
                                integer(resource, "sortOrder", 0));
                        stats.created("resource");
                    } else {
                        jdbc.update("""
                                UPDATE learning_resource
                                SET chapter_id = ?, type = ?, title = ?, file_name = ?, file_resource_id = ?,
                                    difficulty = ?, experience = ?, sort_order = ?, updated_at = CURRENT_TIMESTAMP
                                WHERE id = ?
                                """, chapterId, type, text(resource, "title"), emptyToNull(fileName), fileResourceId,
                                integer(resource, "difficulty", 1), integer(resource, "experience", 0),
                                integer(resource, "sortOrder", 0), resourceId);
                        if (adopted) {
                            stats.adopted("resource", resourceKey);
                        } else {
                            stats.updated("resource");
                        }
                    }
                    record(resourceKey, "RESOURCE", resourceId,
                            resource.path("assetKey").asText(null), null, resource);
                    resourceIds.put(resourceKey, resourceId);
                }
            }
        }
        return new ContentTargets(courseIds, chapterIds, resourceIds);
    }

    private Map<String, Long> migrateQuestions(
            JsonNode questions,
            Map<String, Long> courseIds,
            Map<String, Long> chapterIds,
            MigrationStats stats
    ) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (JsonNode question : questions) {
            String key = text(question, "key");
            String code = text(question, "questionCode");
            Long id = recordedTarget(key, "question_bank");
            if (id == null) {
                id = unique(ids("SELECT id FROM question_bank WHERE question_code = ?", code), "题目 " + code);
            }
            Long courseId = required(courseIds, text(question, "courseKey"));
            Long chapterId = required(chapterIds, text(question, "chapterKey"));
            String optionsJson = json(question.path("options"));
            Object[] values = {
                    code, courseId, chapterId, text(question, "questionType"), text(question, "stem"),
                    optionsJson, text(question, "correctAnswer"), text(question, "explanation"),
                    integer(question, "difficulty", 1), integer(question, "experience", 0),
                    text(question, "knowledgePoints"), text(question, "status")
            };
            if (id == null) {
                id = insertAndId("""
                        INSERT INTO question_bank(
                            question_code, course_id, chapter_id, question_type, stem, options_json,
                            correct_answer, explanation, difficulty, experience, knowledge_points,
                            status, created_by, created_at, updated_at
                        ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """, append(values, CurrentUser.id().orElse(null)));
                stats.created("question");
            } else {
                jdbc.update("""
                        UPDATE question_bank
                        SET question_code = ?, course_id = ?, chapter_id = ?, question_type = ?, stem = ?,
                            options_json = ?, correct_answer = ?, explanation = ?, difficulty = ?, experience = ?,
                            knowledge_points = ?, status = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """, append(values, id));
                stats.updated("question");
            }
            record(key, "QUESTION", id, "机器学习/答题/quiz_game_export.sql",
                    null, question);
            result.put(key, id);
        }
        return result;
    }

    private void migrateQuestionSets(
            JsonNode sets,
            ContentTargets targets,
            Map<String, Long> questionIds,
            MigrationStats stats
    ) {
        for (JsonNode set : sets) {
            String key = text(set, "key");
            String code = text(set, "setCode");
            Long id = recordedTarget(key, "question_set");
            if (id == null) {
                id = unique(ids("SELECT id FROM question_set WHERE set_code = ?", code), "题组 " + code);
            }
            Long resourceId = required(targets.resourceIds(), text(set, "resourceKey"));
            Long courseId = required(targets.courseIds(), text(set, "courseKey"));
            Long chapterId = required(targets.chapterIds(), text(set, "chapterKey"));
            Object[] values = {
                    code, resourceId, courseId, chapterId, text(set, "title"), text(set, "mode"),
                    integer(set, "drawCount", 0), integer(set, "passScore", 60), text(set, "status"),
                    integer(set, "sortOrder", 0)
            };
            if (id == null) {
                id = insertAndId("""
                        INSERT INTO question_set(
                            set_code, resource_id, course_id, chapter_id, title, mode, draw_count,
                            pass_score, status, sort_order, created_by, created_at, updated_at
                        ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """, append(values, CurrentUser.id().orElse(null)));
                stats.created("questionSet");
            } else {
                jdbc.update("""
                        UPDATE question_set
                        SET set_code = ?, resource_id = ?, course_id = ?, chapter_id = ?, title = ?, mode = ?,
                            draw_count = ?, pass_score = ?, status = ?, sort_order = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """, append(values, id));
                stats.updated("questionSet");
            }

            jdbc.update("DELETE FROM question_set_question WHERE question_set_id = ?", id);
            int sortOrder = 1;
            for (JsonNode questionKey : set.path("questionKeys")) {
                Long questionId = required(questionIds, questionKey.asText());
                jdbc.update("""
                        INSERT INTO question_set_question(question_set_id, question_id, sort_order, created_at)
                        VALUES(?, ?, ?, CURRENT_TIMESTAMP)
                        """, id, questionId, sortOrder++);
            }
            record(key, "QUESTION_SET", id, "机器学习/答题/quiz_game_export.sql", null, set);
        }
    }

    private void migrateGames(
            JsonNode games,
            Map<String, Long> resourceIds,
            Map<String, GamePackage> packages,
            MigrationStats stats
    ) {
        for (JsonNode game : games) {
            String key = text(game, "key");
            String code = text(game, "gameCode");
            Long resourceId = required(resourceIds, text(game, "resourceKey"));
            GamePackage packageInfo = Objects.requireNonNull(packages.get(code));
            Long definitionId = recordedTarget(key, "game_definition");
            if (definitionId == null) {
                definitionId = unique(ids("SELECT id FROM game_definition WHERE game_code = ?", code), "游戏 " + code);
            }
            if (definitionId == null) {
                definitionId = insertAndId("""
                        INSERT INTO game_definition(
                            resource_id, game_code, name, status, created_by, created_at, updated_at
                        ) VALUES(?, ?, ?, 'PUBLISHED', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """, resourceId, code, packageInfo.name(), CurrentUser.id().orElse(null));
                stats.created("gameDefinition");
            } else {
                jdbc.update("""
                        UPDATE game_definition
                        SET resource_id = ?, name = ?, status = 'PUBLISHED', updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """, resourceId, packageInfo.name(), definitionId);
                stats.updated("gameDefinition");
            }

            String versionKey = key + ".version." + packageInfo.version();
            Long versionId = recordedTarget(versionKey, "game_version");
            if (versionId == null) {
                versionId = unique(ids("""
                        SELECT id FROM game_version
                        WHERE game_definition_id = ? AND version = ?
                        """, definitionId, packageInfo.version()), "游戏版本 " + code + " " + packageInfo.version());
            }
            Object[] versionValues = {
                    definitionId, packageInfo.version(), packageInfo.runtime(), packageInfo.packagePath(),
                    packageInfo.entryPath(), emptyToNull(packageInfo.serviceUrl()), packageInfo.completionMode(),
                    packageInfo.passScore(), packageInfo.viewportWidth(), packageInfo.viewportHeight(),
                    packageInfo.responsive(), packageInfo.permissionsJson(), packageInfo.manifestJson(),
                    packageInfo.packageHash()
            };
            if (versionId == null) {
                versionId = insertAndId("""
                        INSERT INTO game_version(
                            game_definition_id, version, runtime, package_path, entry_path, service_url,
                            completion_mode, pass_score, viewport_width, viewport_height, responsive,
                            permissions_json, manifest_json, package_hash, status, created_by, created_at
                        ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PUBLISHED', ?, CURRENT_TIMESTAMP)
                        """, append(versionValues, CurrentUser.id().orElse(null)));
                stats.created("gameVersion");
            } else {
                jdbc.update("""
                        UPDATE game_version
                        SET game_definition_id = ?, version = ?, runtime = ?, package_path = ?, entry_path = ?,
                            service_url = ?, completion_mode = ?, pass_score = ?, viewport_width = ?,
                            viewport_height = ?, responsive = ?, permissions_json = ?, manifest_json = ?,
                            package_hash = ?, status = 'PUBLISHED'
                        WHERE id = ?
                        """, append(versionValues, versionId));
                stats.updated("gameVersion");
            }
            jdbc.update("""
                    UPDATE game_definition
                    SET active_version_id = ?, status = 'PUBLISHED', updated_at = CURRENT_TIMESTAMP
                    WHERE id = ?
                    """, versionId, definitionId);
            jdbc.update("""
                    UPDATE learning_resource
                    SET file_name = ?, updated_at = CURRENT_TIMESTAMP
                    WHERE id = ?
                    """, "/games/" + packageInfo.packagePath() + "/" + packageInfo.entryPath(), resourceId);
            record(key, "GAME", definitionId, packageInfo.packagePath(), packageInfo.packageHash(), game);
            record(versionKey, "GAME_VERSION", versionId, packageInfo.packagePath(), packageInfo.packageHash(), game);
        }
    }

    private LookupResult findCourse(JsonNode course, Long categoryId) {
        String key = text(course, "key");
        Long id = recordedTarget(key, "course");
        if (id != null) {
            return new LookupResult(id, false);
        }
        id = unique(ids("SELECT id FROM course WHERE course_code = ?", text(course, "courseCode")),
                "课程编码 " + text(course, "courseCode"));
        if (id != null) {
            return new LookupResult(id, false);
        }
        Set<Long> candidates = new LinkedHashSet<>();
        for (JsonNode alias : course.path("aliases").path("codes")) {
            candidates.addAll(ids("SELECT id FROM course WHERE course_code = ?", alias.asText()));
        }
        for (JsonNode alias : course.path("aliases").path("titles")) {
            candidates.addAll(ids("SELECT id FROM course WHERE category_id = ? AND title = ?", categoryId, alias.asText()));
        }
        return new LookupResult(unique(new ArrayList<>(candidates), "旧版课程别名 " + key), !candidates.isEmpty());
    }

    private LookupResult findChapter(JsonNode chapter, Long courseId) {
        String key = text(chapter, "key");
        Long id = recordedTarget(key, "course_chapter");
        if (id != null) {
            return new LookupResult(id, false);
        }
        id = unique(ids("SELECT id FROM course_chapter WHERE chapter_code = ?", text(chapter, "chapterCode")),
                "章节编码 " + text(chapter, "chapterCode"));
        if (id != null) {
            return new LookupResult(id, false);
        }
        Set<Long> candidates = new LinkedHashSet<>();
        for (JsonNode alias : chapter.path("aliases").path("codes")) {
            candidates.addAll(ids("SELECT id FROM course_chapter WHERE course_id = ? AND chapter_code = ?", courseId, alias.asText()));
        }
        for (JsonNode alias : chapter.path("aliases").path("titles")) {
            candidates.addAll(ids("SELECT id FROM course_chapter WHERE course_id = ? AND title = ?", courseId, alias.asText()));
        }
        return new LookupResult(unique(new ArrayList<>(candidates), "旧版章节别名 " + key), !candidates.isEmpty());
    }

    private Long findResource(JsonNode resource, Long chapterId) {
        String key = text(resource, "key");
        Long id = recordedTarget(key, "learning_resource");
        if (id != null) {
            return id;
        }
        if (resource.hasNonNull("gameCode")) {
            id = unique(ids("SELECT resource_id FROM game_definition WHERE game_code = ?",
                    text(resource, "gameCode")), "游戏资源 " + text(resource, "gameCode"));
            if (id != null) {
                return id;
            }
        }
        Set<Long> candidates = new LinkedHashSet<>(ids("""
                SELECT id FROM learning_resource
                WHERE chapter_id = ? AND type = ? AND title = ?
                """, chapterId, text(resource, "type"), text(resource, "title")));
        for (JsonNode alias : resource.path("aliases").path("titles")) {
            candidates.addAll(ids("""
                    SELECT id FROM learning_resource
                    WHERE chapter_id = ? AND type = ? AND title = ?
                    """, chapterId, text(resource, "type"), alias.asText()));
        }
        return unique(new ArrayList<>(candidates), "资源 " + key);
    }

    private Map<String, GamePackage> loadGamePackages(JsonNode games) {
        Map<String, GamePackage> result = new LinkedHashMap<>();
        for (JsonNode game : games) {
            String code = text(game, "gameCode");
            Path packageRoot = safeResolve(gameRoot, text(game, "packagePath"));
            JsonNode packageManifest;
            try {
                packageManifest = objectMapper.readTree(packageRoot.resolve("game-manifest.json").toFile());
            } catch (IOException ex) {
                throw new IllegalStateException("读取游戏清单失败：" + code, ex);
            }
            JsonNode viewport = packageManifest.path("viewport");
            JsonNode completion = packageManifest.path("completion");
            result.put(code, new GamePackage(
                    code,
                    text(packageManifest, "name"),
                    text(packageManifest, "version"),
                    text(packageManifest, "runtime"),
                    text(game, "packagePath"),
                    text(packageManifest, "entry"),
                    packageManifest.path("serviceUrl").asText(""),
                    text(completion, "mode"),
                    integer(completion, "passScore", 60),
                    integer(viewport, "width", 1280),
                    integer(viewport, "height", 720),
                    viewport.path("responsive").asBoolean(true),
                    json(packageManifest.path("permissions")),
                    json(packageManifest),
                    text(game, "packageHash")
            ));
        }
        return result;
    }

    private Validation validate(JsonNode manifest) {
        List<String> issues = new ArrayList<>();
        if (manifest.path("schemaVersion").asInt() != 1) {
            issues.add("不支持的内容包 schemaVersion");
        }
        checkCount(manifest.path("courses").size(), EXPECTED_COURSES, "课程", issues);
        int chapterCount = 0;
        for (JsonNode course : manifest.path("courses")) {
            chapterCount += course.path("chapters").size();
        }
        checkCount(chapterCount, EXPECTED_CHAPTERS, "章节", issues);
        checkCount(manifest.path("questions").size(), EXPECTED_QUESTIONS, "题目", issues);
        checkCount(manifest.path("questionSets").size(), EXPECTED_QUESTION_SETS, "题组", issues);
        checkCount(manifest.path("games").size(), EXPECTED_GAMES, "小游戏", issues);

        Set<String> keys = new LinkedHashSet<>();
        for (JsonNode asset : manifest.path("assets")) {
            checkUniqueKey(keys, asset, issues);
            Path path;
            try {
                path = safeResolve(legacyRoot, text(asset, "path"));
                if (!Files.isRegularFile(path)) {
                    issues.add("缺少迁移文件：" + text(asset, "path"));
                } else {
                    if (Files.size(path) != asset.path("sizeBytes").asLong()) {
                        issues.add("迁移文件大小不符：" + text(asset, "path"));
                    }
                    if (!text(asset, "sha256").equalsIgnoreCase(sha256(path))) {
                        issues.add("迁移文件哈希不符：" + text(asset, "path"));
                    }
                }
            } catch (RuntimeException | IOException ex) {
                issues.add("迁移文件校验失败：" + text(asset, "path") + "（" + ex.getMessage() + "）");
            }
        }
        for (JsonNode course : manifest.path("courses")) {
            checkUniqueKey(keys, course, issues);
            for (JsonNode chapter : course.path("chapters")) {
                checkUniqueKey(keys, chapter, issues);
                for (JsonNode resource : chapter.path("resources")) {
                    checkUniqueKey(keys, resource, issues);
                }
            }
        }
        for (JsonNode question : manifest.path("questions")) {
            checkUniqueKey(keys, question, issues);
        }
        for (JsonNode set : manifest.path("questionSets")) {
            checkUniqueKey(keys, set, issues);
            if (set.path("questionKeys").size() == 0) {
                issues.add("题组没有题目：" + text(set, "setCode"));
            }
        }
        for (JsonNode game : manifest.path("games")) {
            checkUniqueKey(keys, game, issues);
            String code = text(game, "gameCode");
            try {
                Path packageRoot = safeResolve(gameRoot, text(game, "packagePath"));
                Path gameManifestPath = packageRoot.resolve("game-manifest.json");
                if (!Files.isRegularFile(gameManifestPath)) {
                    issues.add("缺少游戏清单：" + code);
                    continue;
                }
                JsonNode gameManifest = objectMapper.readTree(gameManifestPath.toFile());
                Path entry = safeResolve(packageRoot, text(gameManifest, "entry"));
                if (!Files.isRegularFile(entry)) {
                    issues.add("缺少游戏入口：" + code + "/" + text(gameManifest, "entry"));
                }
                if (!code.equals(text(gameManifest, "gameCode"))) {
                    issues.add("游戏编码与清单不一致：" + code);
                }
                if (!text(game, "packageHash").equalsIgnoreCase(directoryHash(packageRoot))) {
                    issues.add("游戏包哈希不符：" + code);
                }
            } catch (RuntimeException | IOException ex) {
                issues.add("游戏包校验失败：" + code + "（" + ex.getMessage() + "）");
            }
        }
        if (!Files.isRegularFile(gameRoot.resolve("platform-game-sdk.js"))
                || !Files.isRegularFile(gameRoot.resolve("builtin-adapter.js"))) {
            issues.add("缺少小游戏平台 SDK 或内置适配器");
        }
        return new Validation(issues);
    }

    private JsonNode loadManifest() {
        Path manifestPath = legacyRoot.resolve("manifest.json").normalize();
        if (!manifestPath.startsWith(legacyRoot) || !Files.isRegularFile(manifestPath)) {
            throw new IllegalStateException("未找到旧版内容迁移清单：" + manifestPath);
        }
        try {
            return objectMapper.readTree(manifestPath.toFile());
        } catch (IOException ex) {
            throw new IllegalStateException("旧版内容迁移清单不是有效 JSON", ex);
        }
    }

    private void ensureRegistryTable() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS content_migration_record (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    migration_key VARCHAR(200) NOT NULL UNIQUE,
                    content_type VARCHAR(30) NOT NULL,
                    target_id BIGINT,
                    source_path VARCHAR(500),
                    source_hash VARCHAR(128),
                    details_json TEXT,
                    applied_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);
    }

    private Long findExistingFile(String expectedHash, long expectedSize) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT f.*,
                       (SELECT COUNT(*) FROM learning_resource r WHERE r.file_resource_id = f.id) AS reference_count
                FROM file_resource f
                WHERE f.size_bytes = ?
                ORDER BY reference_count DESC, f.id DESC
                """, expectedSize);
        for (Map<String, Object> row : rows) {
            Long id = number(row, "id");
            if (id != null && fileResourceMatches(id, expectedHash, expectedSize)) {
                return id;
            }
        }
        return null;
    }

    private boolean fileResourceMatches(Long id, String expectedHash, long expectedSize) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT relative_path, size_bytes FROM file_resource WHERE id = ?", id);
        if (rows.isEmpty() || number(rows.get(0), "size_bytes") == null
                || number(rows.get(0), "size_bytes") != expectedSize) {
            return false;
        }
        String relativePath = string(rows.get(0), "relative_path");
        Path target = uploadRoot.resolve(relativePath).normalize();
        if (!target.startsWith(uploadRoot) || !Files.isRegularFile(target)) {
            return false;
        }
        try {
            return expectedHash.equalsIgnoreCase(sha256(target));
        } catch (IOException ex) {
            return false;
        }
    }

    private Long recordedTarget(String key, String table) {
        List<Long> targets = jdbc.queryForList(
                "SELECT target_id FROM content_migration_record WHERE migration_key = ? AND target_id IS NOT NULL",
                Long.class,
                key
        );
        if (targets.isEmpty()) {
            return null;
        }
        Long id = targets.get(0);
        Long exists = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE id = ?", Long.class, id);
        return exists != null && exists > 0 ? id : null;
    }

    private void record(
            String key,
            String type,
            Long targetId,
            String sourcePath,
            String sourceHash,
            JsonNode details
    ) {
        String detailJson = details == null ? null : json(details);
        Long exists = count("SELECT COUNT(*) FROM content_migration_record WHERE migration_key = ?", key);
        if (exists == 0) {
            jdbc.update("""
                    INSERT INTO content_migration_record(
                        migration_key, content_type, target_id, source_path, source_hash,
                        details_json, applied_at, updated_at
                    ) VALUES(?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, key, type, targetId, sourcePath, sourceHash, detailJson);
        } else {
            jdbc.update("""
                    UPDATE content_migration_record
                    SET content_type = ?, target_id = ?, source_path = ?, source_hash = ?,
                        details_json = ?, updated_at = CURRENT_TIMESTAMP
                    WHERE migration_key = ?
                    """, type, targetId, sourcePath, sourceHash, detailJson, key);
        }
    }

    private Map<String, Object> existingTargetSummary() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("courses", count("SELECT COUNT(*) FROM course"));
        result.put("chapters", count("SELECT COUNT(*) FROM course_chapter"));
        result.put("resources", count("SELECT COUNT(*) FROM learning_resource"));
        result.put("questions", count("SELECT COUNT(*) FROM question_bank"));
        result.put("questionSets", count("SELECT COUNT(*) FROM question_set"));
        result.put("games", count("SELECT COUNT(*) FROM game_definition"));
        return result;
    }

    private Map<String, Object> databaseSummary() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("legacyCourses", count("""
                SELECT COUNT(*) FROM course
                WHERE course_code IN ('ML-LR', 'DL-CNN', 'NN-BASIC', 'NLP-RNN-EMBED')
                """));
        result.put("legacyChapters", count("""
                SELECT COUNT(*) FROM course_chapter ch
                JOIN course c ON c.id = ch.course_id
                WHERE c.course_code IN ('ML-LR', 'DL-CNN', 'NN-BASIC', 'NLP-RNN-EMBED')
                """));
        result.put("legacyResources", count("""
                SELECT COUNT(*) FROM learning_resource r
                JOIN course_chapter ch ON ch.id = r.chapter_id
                JOIN course c ON c.id = ch.course_id
                WHERE c.course_code IN ('ML-LR', 'DL-CNN', 'NN-BASIC', 'NLP-RNN-EMBED')
                """));
        result.put("legacyQuestions", count("SELECT COUNT(*) FROM question_bank WHERE question_code LIKE 'ML-LR-%'"));
        result.put("legacyQuestionSets", count("SELECT COUNT(*) FROM question_set WHERE set_code LIKE 'ML-LR-%'"));
        result.put("legacyFiles", count("""
                SELECT COUNT(DISTINCT f.id)
                FROM file_resource f
                JOIN content_migration_record m ON m.target_id = f.id AND m.content_type = 'FILE'
                """));
        result.put("orphanManagedFiles", count("""
                SELECT COUNT(*)
                FROM file_resource f
                WHERE f.relative_path LIKE 'legacy/%'
                  AND NOT EXISTS (
                      SELECT 1 FROM learning_resource r WHERE r.file_resource_id = f.id
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM content_migration_record m
                      WHERE m.content_type = 'FILE' AND m.target_id = f.id
                  )
                """));
        result.put("legacyGames", count("""
                SELECT COUNT(*) FROM game_definition
                WHERE game_code IN (
                    'linear-regression', 'neural-terms', 'network-builder', 'backpropagation',
                    'lenet', 'face-recognition', 'cnn-visualization', 'embedding-explorer'
                )
                """));
        return result;
    }

    private void checkUniqueKey(Set<String> keys, JsonNode node, List<String> issues) {
        String key = node.path("key").asText("");
        if (key.isBlank()) {
            issues.add("内容项缺少稳定 key");
        } else if (!keys.add(key)) {
            issues.add("内容项 key 重复：" + key);
        }
    }

    private void checkCount(int actual, int expected, String label, List<String> issues) {
        if (actual != expected) {
            issues.add(label + "数量应为 " + expected + "，实际为 " + actual);
        }
    }

    private Path safeResolve(Path root, String relativePath) {
        Path target = root.resolve(relativePath.replace('/', java.io.File.separatorChar)).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("内容路径越界：" + relativePath);
        }
        return target;
    }

    private String sha256(Path path) throws IOException {
        MessageDigest digest = sha256Digest();
        try (InputStream input = Files.newInputStream(path)) {
            byte[] buffer = new byte[1024 * 1024];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (read > 0) {
                    digest.update(buffer, 0, read);
                }
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private String directoryHash(Path root) throws IOException {
        MessageDigest digest = sha256Digest();
        try (var paths = Files.walk(root)) {
            List<Path> files = paths.filter(Files::isRegularFile)
                    .sorted((left, right) -> relativePosix(root, left)
                            .compareTo(relativePosix(root, right)))
                    .toList();
            for (Path path : files) {
                String relative = relativePosix(root, path);
                digest.update(relative.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update(HexFormat.of().parseHex(sha256(path)));
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private String relativePosix(Path root, Path path) {
        return root.relativize(path).toString().replace('\\', '/');
    }

    private MessageDigest sha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("当前 Java 环境不支持 SHA-256", ex);
        }
    }

    private void deleteOnRollback(Path path) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ignored) {
                        // The orphan is deterministic and will be reused or diagnosed on the next run.
                    }
                }
            }
        });
    }

    private long insertAndId(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int index = 0; index < args.length; index++) {
                statement.setObject(index + 1, args[index]);
            }
            return statement;
        }, keyHolder);
        Number key = null;
        if (!keyHolder.getKeyList().isEmpty()) {
            Map<String, Object> generated = keyHolder.getKeyList().get(0);
            for (Map.Entry<String, Object> entry : generated.entrySet()) {
                if (entry.getKey().equalsIgnoreCase("id") && entry.getValue() instanceof Number number) {
                    key = number;
                    break;
                }
            }
            if (key == null) {
                key = generated.values().stream()
                        .filter(Number.class::isInstance)
                        .map(Number.class::cast)
                        .findFirst()
                        .orElse(null);
            }
        }
        if (key == null) {
            throw new IllegalStateException("数据库未返回新增记录主键");
        }
        return key.longValue();
    }

    private List<Long> ids(String sql, Object... args) {
        return jdbc.queryForList(sql, Long.class, args);
    }

    private Long unique(List<Long> values, String description) {
        List<Long> distinct = values.stream().filter(Objects::nonNull).distinct().toList();
        if (distinct.size() > 1) {
            throw new IllegalStateException(description + " 匹配到多条数据，无法安全迁移：" + distinct);
        }
        return distinct.isEmpty() ? null : distinct.get(0);
    }

    private Long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }

    private String json(JsonNode node) {
        try {
            return objectMapper.writeValueAsString(node);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("内容清单 JSON 序列化失败", ex);
        }
    }

    private String text(JsonNode node, String field) {
        String value = node.path(field).asText("").trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("内容清单缺少字段：" + field);
        }
        return value;
    }

    private int integer(JsonNode node, String field, int fallback) {
        return node.has(field) ? node.path(field).asInt(fallback) : fallback;
    }

    private String extension(String filename) {
        int separator = filename.lastIndexOf('.');
        return separator < 0 || separator == filename.length() - 1
                ? "" : filename.substring(separator + 1).toLowerCase(Locale.ROOT);
    }

    private Object emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private Long number(Map<String, Object> row, String key) {
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) {
                Object value = entry.getValue();
                if (value instanceof Number number) {
                    return number.longValue();
                }
                return value == null ? null : Long.valueOf(String.valueOf(value));
            }
        }
        return null;
    }

    private String string(Map<String, Object> row, String key) {
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue() == null ? "" : String.valueOf(entry.getValue());
            }
        }
        return "";
    }

    private <T> T required(Map<String, T> values, String key) {
        T value = values.get(key);
        if (value == null) {
            throw new IllegalStateException("内容清单引用不存在：" + key);
        }
        return value;
    }

    private Object[] append(Object[] values, Object value) {
        Object[] result = java.util.Arrays.copyOf(values, values.length + 1);
        result[values.length] = value;
        return result;
    }

    private record Validation(List<String> issues) {
    }

    private record LookupResult(Long id, boolean adoptedAlias) {
    }

    private record ContentTargets(
            Map<String, Long> courseIds,
            Map<String, Long> chapterIds,
            Map<String, Long> resourceIds
    ) {
    }

    private record StoredAsset(
            String originalName,
            String storedName,
            String relativePath,
            String extension
    ) {
    }

    private record GamePackage(
            String code,
            String name,
            String version,
            String runtime,
            String packagePath,
            String entryPath,
            String serviceUrl,
            String completionMode,
            int passScore,
            int viewportWidth,
            int viewportHeight,
            boolean responsive,
            String permissionsJson,
            String manifestJson,
            String packageHash
    ) {
    }

    private static final class MigrationStats {
        private final Map<String, Integer> values = new LinkedHashMap<>();
        private final List<String> adoptedKeys = new ArrayList<>();

        void created(String type) {
            increment(type + ".created");
        }

        void updated(String type) {
            increment(type + ".updated");
        }

        void adopted(String type, String key) {
            increment(type + ".adopted");
            adoptedKeys.add(key);
        }

        void removed(String type) {
            increment(type + ".removed");
        }

        Map<String, Integer> values() {
            return values;
        }

        List<String> adoptedKeys() {
            return adoptedKeys;
        }

        private void increment(String key) {
            values.merge(key, 1, Integer::sum);
        }
    }
}
