package com.aiplatform.service;

import com.aiplatform.config.StoragePathResolver;
import com.aiplatform.security.CurrentUser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
public class GamePackageService {
    private static final Set<String> BLOCKED_EXTENSIONS = Set.of(
            ".exe", ".dll", ".bat", ".cmd", ".ps1", ".msi", ".jar", ".war", ".php", ".py", ".sh"
    );
    private static final Set<String> RUNTIMES = Set.of("STATIC", "SERVICE");

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final PlatformService platformService;
    private final Path gameRoot;
    private final int maxArchiveEntries;
    private final long maxUncompressedBytes;

    public GamePackageService(
            JdbcTemplate jdbc,
            ObjectMapper objectMapper,
            PlatformService platformService,
            @Value("${app.storage.game-dir}") String gameDir,
            @Value("${app.content-import.max-archive-entries:2000}") int maxArchiveEntries,
            @Value("${app.content-import.max-uncompressed-bytes:1073741824}") long maxUncompressedBytes
    ) throws IOException {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.platformService = platformService;
        this.gameRoot = StoragePathResolver.resolveExistingDirectory(gameDir);
        this.maxArchiveEntries = maxArchiveEntries;
        this.maxUncompressedBytes = maxUncompressedBytes;
        Files.createDirectories(gameRoot);
    }

    public List<Map<String, Object>> definitions() {
        List<Map<String, Object>> rows = jdbc.query("""
                        SELECT d.*, r.chapter_id, r.title AS resource_title,
                               v.version AS active_version, v.runtime, v.entry_path,
                               v.service_url, v.pass_score, v.status AS version_status
                        FROM game_definition d
                        JOIN learning_resource r ON r.id = d.resource_id
                        LEFT JOIN game_version v ON v.id = d.active_version_id
                        ORDER BY r.chapter_id, r.sort_order, d.id
                        """,
                (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("resourceId", rs.getLong("resource_id"));
                    row.put("chapterId", rs.getLong("chapter_id"));
                    row.put("gameCode", rs.getString("game_code"));
                    row.put("name", rs.getString("name"));
                    row.put("status", rs.getString("status"));
                    row.put("activeVersionId", nullableLong(rs, "active_version_id"));
                    row.put("activeVersion", rs.getString("active_version"));
                    row.put("runtime", rs.getString("runtime"));
                    row.put("entryPath", rs.getString("entry_path"));
                    row.put("serviceUrl", rs.getString("service_url"));
                    row.put("passScore", rs.getObject("pass_score") == null ? null : rs.getInt("pass_score"));
                    return row;
                });
        for (Map<String, Object> row : rows) {
            row.put("versions", versions(((Number) row.get("id")).longValue()));
        }
        return rows;
    }

    public List<Map<String, Object>> versions(Long definitionId) {
        return jdbc.query("""
                        SELECT * FROM game_version
                        WHERE game_definition_id = ?
                        ORDER BY created_at DESC, id DESC
                        """,
                (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("version", rs.getString("version"));
                    row.put("runtime", rs.getString("runtime"));
                    row.put("packagePath", rs.getString("package_path"));
                    row.put("entryPath", rs.getString("entry_path"));
                    row.put("serviceUrl", rs.getString("service_url"));
                    row.put("completionMode", rs.getString("completion_mode"));
                    row.put("passScore", rs.getInt("pass_score"));
                    row.put("viewportWidth", rs.getInt("viewport_width"));
                    row.put("viewportHeight", rs.getInt("viewport_height"));
                    row.put("responsive", rs.getBoolean("responsive"));
                    row.put("permissions", parseJson(rs.getString("permissions_json")));
                    row.put("status", rs.getString("status"));
                    row.put("packageHash", rs.getString("package_hash"));
                    return row;
                }, definitionId);
    }

    @Transactional
    public Map<String, Object> importPackage(MultipartFile file, Long chapterId) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择游戏 ZIP 包");
        }
        String filename = file.getOriginalFilename() == null ? "game.zip" : file.getOriginalFilename();
        if (!filename.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            throw new IllegalArgumentException("游戏包必须是 .zip 文件");
        }
        if (chapterId == null || !exists("course_chapter", "id", chapterId)) {
            throw new IllegalArgumentException("请选择有效的课程章节");
        }

        String importId = UUID.randomUUID().toString().replace("-", "");
        Path importRoot = gameRoot.resolve(".imports").resolve(importId).normalize();
        Path zipFile = importRoot.resolve("package.zip");
        Path extracted = importRoot.resolve("content");
        Files.createDirectories(extracted);
        try (InputStream input = file.getInputStream()) {
            Files.copy(input, zipFile, StandardCopyOption.REPLACE_EXISTING);
        }
        String packageHash = sha256(zipFile);
        extract(zipFile, extracted);
        Path manifestPath = extracted.resolve("game-manifest.json");
        if (!Files.isRegularFile(manifestPath)) {
            deleteTree(importRoot);
            throw new IllegalArgumentException("ZIP 根目录缺少 game-manifest.json");
        }

        JsonNode manifest = objectMapper.readTree(manifestPath.toFile());
        ManifestInfo info = validateManifest(manifest, extracted);
        Path destination = gameRoot.resolve(info.gameCode()).resolve(info.version()).normalize();
        if (!destination.startsWith(gameRoot)) {
            deleteTree(importRoot);
            throw new IllegalArgumentException("游戏编码或版本号生成了非法目录");
        }
        if (Files.exists(destination)) {
            deleteTree(importRoot);
            throw new IllegalStateException("该游戏版本目录已存在，版本不可覆盖：" + info.version());
        }

        List<Long> definitionIds = jdbc.queryForList(
                "SELECT id FROM game_definition WHERE game_code = ?", Long.class, info.gameCode());
        Long definitionId;
        Long resourceId;
        if (definitionIds.isEmpty()) {
            jdbc.update("""
                            INSERT INTO learning_resource(
                                chapter_id, type, title, file_name, difficulty, experience, completed,
                                rewarded, sort_order, created_at, updated_at
                            ) VALUES(?, 'GAME', ?, ?, 1, 0, FALSE, FALSE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                            """, chapterId, info.name(), "/games/" + info.gameCode() + "/" + info.version() + "/" + info.entry());
            resourceId = jdbc.queryForObject("SELECT MAX(id) FROM learning_resource", Long.class);
            jdbc.update("""
                            INSERT INTO game_definition(
                                resource_id, game_code, name, status, created_by, created_at, updated_at
                            ) VALUES(?, ?, ?, 'DRAFT', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                            """, resourceId, info.gameCode(), info.name(), CurrentUser.id().orElse(null));
            definitionId = jdbc.queryForObject("SELECT MAX(id) FROM game_definition", Long.class);
        } else {
            definitionId = definitionIds.get(0);
            resourceId = jdbc.queryForObject(
                    "SELECT resource_id FROM game_definition WHERE id = ?", Long.class, definitionId);
            jdbc.update("""
                            UPDATE learning_resource
                            SET chapter_id = ?, title = ?, updated_at = CURRENT_TIMESTAMP
                            WHERE id = ?
                            """, chapterId, info.name(), resourceId);
            jdbc.update("""
                            UPDATE game_definition
                            SET name = ?, updated_at = CURRENT_TIMESTAMP
                            WHERE id = ?
                            """, info.name(), definitionId);
        }
        Long duplicate = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM game_version
                        WHERE game_definition_id = ? AND version = ?
                        """, Long.class, definitionId, info.version());
        if (duplicate != null && duplicate > 0) {
            deleteTree(importRoot);
            throw new IllegalStateException("数据库中已存在相同游戏版本，禁止覆盖");
        }

        Files.createDirectories(destination.getParent());
        Files.move(extracted, destination, StandardCopyOption.ATOMIC_MOVE);
        deleteOnRollback(destination);
        String packagePath = info.gameCode() + "/" + info.version();
        jdbc.update("""
                        INSERT INTO game_version(
                            game_definition_id, version, runtime, package_path, entry_path, service_url,
                            completion_mode, pass_score, viewport_width, viewport_height, responsive,
                            permissions_json, manifest_json, package_hash, status, created_by, created_at
                        ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, CURRENT_TIMESTAMP)
                        """,
                definitionId, info.version(), info.runtime(), packagePath, info.entry(), info.serviceUrl(),
                info.completionMode(), info.passScore(), info.viewportWidth(), info.viewportHeight(),
                info.responsive(), info.permissionsJson(), objectMapper.writeValueAsString(manifest), packageHash,
                CurrentUser.id().orElse(null)
        );
        Long versionId = jdbc.queryForObject("SELECT MAX(id) FROM game_version", Long.class);
        deleteTree(importRoot);
        return Map.of(
                "definitionId", definitionId,
                "resourceId", resourceId,
                "versionId", versionId,
                "gameCode", info.gameCode(),
                "version", info.version(),
                "status", "DRAFT",
                "packageHash", packageHash,
                "message", "游戏包校验并解包成功，请预览后激活版本"
        );
    }

    @Transactional
    public Map<String, Object> activate(Long definitionId, Long versionId) {
        Long count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM game_version
                        WHERE id = ? AND game_definition_id = ?
                        """, Long.class, versionId, definitionId);
        if (count == null || count == 0) {
            throw new IllegalArgumentException("游戏版本不存在");
        }
        jdbc.update("UPDATE game_version SET status = 'PUBLISHED' WHERE id = ?", versionId);
        jdbc.update("""
                        UPDATE game_definition
                        SET active_version_id = ?, status = 'PUBLISHED', updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """, versionId, definitionId);
        Map<String, Object> version = version(versionId);
        Long resourceId = jdbc.queryForObject(
                "SELECT resource_id FROM game_definition WHERE id = ?", Long.class, definitionId);
        jdbc.update("""
                        UPDATE learning_resource
                        SET file_name = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                "/games/" + version.get("packagePath") + "/" + version.get("entryPath"), resourceId);
        return Map.of(
                "activated", true,
                "definitionId", definitionId,
                "versionId", versionId,
                "resourceId", resourceId
        );
    }

    @Transactional
    public Map<String, Object> deleteVersion(Long definitionId, Long versionId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                        SELECT v.package_path, d.active_version_id
                        FROM game_version v
                        JOIN game_definition d ON d.id = v.game_definition_id
                        WHERE v.id = ? AND v.game_definition_id = ?
                        """, versionId, definitionId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("游戏版本不存在");
        }
        Map<String, Object> row = rows.get(0);
        Long activeVersionId = longValue(row, "ACTIVE_VERSION_ID", "active_version_id");
        if (versionId.equals(activeVersionId)) {
            throw new IllegalStateException("当前启用版本不能单独删除；请先启用其他版本或删除整个游戏");
        }
        jdbc.update("DELETE FROM game_session WHERE game_version_id = ?", versionId);
        jdbc.update("UPDATE game_attempt SET game_version_id = NULL WHERE game_version_id = ?", versionId);
        jdbc.update("DELETE FROM game_version WHERE id = ?", versionId);
        deleteAfterCommit(gameRoot.resolve(stringValue(row, "PACKAGE_PATH", "package_path")).normalize());
        return Map.of("deleted", true, "versionId", versionId);
    }

    @Transactional
    public Map<String, Object> deleteDefinition(Long definitionId) {
        List<Map<String, Object>> definitions = jdbc.queryForList(
                "SELECT resource_id, game_code FROM game_definition WHERE id = ?", definitionId);
        if (definitions.isEmpty()) {
            throw new IllegalArgumentException("游戏不存在");
        }
        Map<String, Object> definition = definitions.get(0);
        Long resourceId = longValue(definition, "RESOURCE_ID", "resource_id");
        String gameCode = stringValue(definition, "GAME_CODE", "game_code");
        jdbc.update("DELETE FROM game_session WHERE resource_id = ?", resourceId);
        jdbc.update("DELETE FROM game_attempt WHERE resource_id = ?", resourceId);
        jdbc.update("DELETE FROM user_resource_progress WHERE resource_id = ?", resourceId);
        jdbc.update("DELETE FROM experience_log WHERE source_type = 'GAME' AND source_id = ?", resourceId);
        jdbc.update("DELETE FROM game_version WHERE game_definition_id = ?", definitionId);
        jdbc.update("DELETE FROM game_definition WHERE id = ?", definitionId);
        jdbc.update("DELETE FROM learning_resource WHERE id = ?", resourceId);
        deleteAfterCommit(gameRoot.resolve(gameCode).normalize());
        return Map.of("deleted", true, "definitionId", definitionId, "resourceId", resourceId);
    }

    @Transactional
    public Map<String, Object> launch(Long resourceId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                        SELECT d.id AS definition_id, d.game_code, d.name, r.difficulty,
                               v.id AS version_id, v.version, v.runtime, v.package_path, v.entry_path,
                               v.service_url, v.pass_score, v.viewport_width, v.viewport_height,
                               v.responsive, v.permissions_json
                        FROM game_definition d
                        JOIN learning_resource r ON r.id = d.resource_id
                        JOIN game_version v ON v.id = d.active_version_id
                        WHERE d.resource_id = ? AND d.status = 'PUBLISHED' AND v.status = 'PUBLISHED'
                        """, resourceId);
        if (rows.isEmpty()) {
            throw new IllegalStateException("游戏尚未发布可运行版本");
        }
        Map<String, Object> row = rows.get(0);
        Long userId = CurrentUser.id().orElse(null);
        if (userId != null) {
            Integer userLevel = jdbc.queryForObject(
                    "SELECT level FROM sys_user WHERE id = ?",
                    Integer.class,
                    userId
            );
            int requiredLevel = intValue(row, "DIFFICULTY", "difficulty", 1);
            if (userLevel == null || userLevel < requiredLevel) {
                throw new IllegalStateException("等级不足，Lv." + requiredLevel + " 解锁");
            }
        }
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        String nonce = UUID.randomUUID().toString().replace("-", "");
        Long versionId = longValue(row, "VERSION_ID", "version_id");
        jdbc.update("""
                        INSERT INTO game_session(
                            id, nonce, user_id, resource_id, game_version_id, status, started_at, expires_at
                        ) VALUES(?, ?, ?, ?, ?, 'STARTED', CURRENT_TIMESTAMP, ?)
                        """, sessionId, nonce, userId, resourceId, versionId, LocalDateTime.now().plusHours(4));
        String packagePath = stringValue(row, "PACKAGE_PATH", "package_path");
        String entryPath = stringValue(row, "ENTRY_PATH", "entry_path");
        String separator = entryPath.contains("?") ? "&" : "?";
        String launchUrl = "/games/" + packagePath + "/" + entryPath
                + separator + "platformSession=" + sessionId + "&platformNonce=" + nonce;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sessionId", sessionId);
        result.put("nonce", nonce);
        result.put("resourceId", resourceId);
        result.put("gameCode", stringValue(row, "GAME_CODE", "game_code"));
        result.put("name", stringValue(row, "NAME", "name"));
        result.put("version", stringValue(row, "VERSION", "version"));
        result.put("runtime", stringValue(row, "RUNTIME", "runtime"));
        result.put("launchUrl", launchUrl);
        result.put("serviceUrl", stringValue(row, "SERVICE_URL", "service_url"));
        result.put("passScore", intValue(row, "PASS_SCORE", "pass_score", 60));
        result.put("viewport", Map.of(
                "width", intValue(row, "VIEWPORT_WIDTH", "viewport_width", 1280),
                "height", intValue(row, "VIEWPORT_HEIGHT", "viewport_height", 720),
                "responsive", booleanValue(row, "RESPONSIVE", "responsive")
        ));
        result.put("permissions", parseJson(stringValue(row, "PERMISSIONS_JSON", "permissions_json")));
        result.put("authenticated", userId != null);
        return result;
    }

    @Transactional
    public Map<String, Object> complete(String sessionId, GameCompletionRequest request) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                        SELECT s.*, v.pass_score
                        FROM game_session s
                        JOIN game_version v ON v.id = s.game_version_id
                        WHERE s.id = ?
                        """, sessionId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("游戏会话不存在");
        }
        Map<String, Object> row = rows.get(0);
        if (!"STARTED".equals(stringValue(row, "STATUS", "status"))) {
            throw new IllegalStateException("游戏会话已经结束");
        }
        LocalDateTime expiresAt = dateTimeValue(row, "EXPIRES_AT", "expires_at");
        if (expiresAt != null && LocalDateTime.now().isAfter(expiresAt)) {
            jdbc.update("UPDATE game_session SET status = 'EXPIRED' WHERE id = ?", sessionId);
            throw new IllegalStateException("游戏会话已过期，请重新进入游戏");
        }
        if (request == null || request.nonce == null
                || !request.nonce.equals(stringValue(row, "NONCE", "nonce"))) {
            throw new IllegalArgumentException("游戏完成凭证无效");
        }
        Long owner = longValue(row, "USER_ID", "user_id");
        Long current = CurrentUser.id().orElse(null);
        if (owner != null && !owner.equals(current)) {
            throw new IllegalStateException("无权提交其他用户的游戏成绩");
        }
        int score = Math.max(0, Math.min(100, request.score == null ? 100 : request.score));
        int duration = Math.max(0, Math.min(4 * 60 * 60, request.durationSeconds == null ? 0 : request.durationSeconds));
        int passScore = intValue(row, "PASS_SCORE", "pass_score", 60);
        if (owner == null) {
            jdbc.update("""
                            UPDATE game_session SET status = 'COMPLETED', completed_at = CURRENT_TIMESTAMP WHERE id = ?
                            """, sessionId);
            return Map.of(
                    "completed", score >= passScore,
                    "gameScore", score,
                    "experienceGained", 0,
                    "authRequiredForReward", true,
                    "message", "游客可以完成游戏，登录后才记录进度和经验"
            );
        }
        Long resourceId = longValue(row, "RESOURCE_ID", "resource_id");
        Long versionId = longValue(row, "GAME_VERSION_ID", "game_version_id");
        Map<String, Object> result = platformService.completeGame(
                resourceId, score, duration, passScore, sessionId, versionId);
        jdbc.update("""
                        UPDATE game_session
                        SET status = ?, completed_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """, score >= passScore ? "COMPLETED" : "FAILED", sessionId);
        return result;
    }

    private ManifestInfo validateManifest(JsonNode manifest, Path root) throws IOException {
        String schemaVersion = required(manifest, "schemaVersion");
        if (!"1.0".equals(schemaVersion)) {
            throw new IllegalArgumentException("仅支持 game-manifest schemaVersion 1.0");
        }
        String gameCode = required(manifest, "gameCode");
        if (!gameCode.matches("[a-z0-9][a-z0-9-]{1,63}")) {
            throw new IllegalArgumentException("gameCode 只能使用小写字母、数字和短横线");
        }
        String version = required(manifest, "version");
        if (!version.matches("[0-9]+\\.[0-9]+\\.[0-9]+(?:-[A-Za-z0-9.-]+)?")) {
            throw new IllegalArgumentException("version 必须使用语义化版本，例如 1.0.0");
        }
        String runtime = manifest.path("runtime").asText("STATIC").toUpperCase(Locale.ROOT);
        if (!RUNTIMES.contains(runtime)) {
            throw new IllegalArgumentException("runtime 仅支持 STATIC 或 SERVICE");
        }
        String entry = required(manifest, "entry").replace('\\', '/');
        validateArchivePath(entry);
        if (!Files.isRegularFile(root.resolve(entry).normalize())) {
            throw new IllegalArgumentException("入口文件不存在：" + entry);
        }
        String serviceUrl = manifest.path("serviceUrl").asText("");
        if ("SERVICE".equals(runtime) && serviceUrl.isBlank()) {
            throw new IllegalArgumentException("SERVICE 游戏必须配置 serviceUrl，推荐使用同源相对路径");
        }
        if (serviceUrl.contains("localhost") || serviceUrl.contains("127.0.0.1") || serviceUrl.startsWith("file:")) {
            throw new IllegalArgumentException("serviceUrl 不能写死本机地址，请使用服务器同源相对路径");
        }
        scanForLocalOnlyReferences(root);

        JsonNode completion = manifest.path("completion");
        JsonNode viewport = manifest.path("viewport");
        JsonNode permissions = manifest.path("permissions");
        int passScore = Math.max(0, Math.min(100, completion.path("passScore").asInt(60)));
        int width = Math.max(320, Math.min(3840, viewport.path("width").asInt(1280)));
        int height = Math.max(240, Math.min(2160, viewport.path("height").asInt(720)));
        return new ManifestInfo(
                gameCode,
                required(manifest, "name"),
                version,
                runtime,
                entry,
                serviceUrl,
                completion.path("mode").asText("OBJECTIVE").toUpperCase(Locale.ROOT),
                passScore,
                width,
                height,
                viewport.path("responsive").asBoolean(true),
                permissions.isMissingNode() ? "{}" : objectMapper.writeValueAsString(permissions)
        );
    }

    private void extract(Path zipFile, Path targetRoot) throws IOException {
        int count = 0;
        long total = 0;
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                count++;
                if (count > maxArchiveEntries) {
                    throw new IllegalArgumentException("游戏包文件数量超过限制");
                }
                String name = entry.getName().replace('\\', '/');
                validateArchivePath(name);
                String lower = name.toLowerCase(Locale.ROOT);
                if (BLOCKED_EXTENSIONS.stream().anyMatch(lower::endsWith)) {
                    throw new IllegalArgumentException("游戏前端包包含禁止的可执行文件：" + name);
                }
                Path target = targetRoot.resolve(name).normalize();
                if (!target.startsWith(targetRoot)) {
                    throw new IllegalArgumentException("游戏包包含非法路径：" + name);
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                    continue;
                }
                Files.createDirectories(target.getParent());
                try (var output = Files.newOutputStream(target)) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = zip.read(buffer)) >= 0) {
                        total += read;
                        if (total > maxUncompressedBytes) {
                            throw new IllegalArgumentException("游戏包解压后大小超过限制");
                        }
                        output.write(buffer, 0, read);
                    }
                }
            }
        }
    }

    private void scanForLocalOnlyReferences(Path root) throws IOException {
        try (var paths = Files.walk(root)) {
            for (Path path : paths.filter(Files::isRegularFile).toList()) {
                String lower = path.getFileName().toString().toLowerCase(Locale.ROOT);
                if (!(lower.endsWith(".html") || lower.endsWith(".js") || lower.endsWith(".css") || lower.endsWith(".json"))) {
                    continue;
                }
                if (Files.size(path) > 5 * 1024 * 1024) {
                    continue;
                }
                String content = Files.readString(path, StandardCharsets.UTF_8);
                if (content.contains("localhost") || content.contains("127.0.0.1") || content.contains("file://")) {
                    throw new IllegalArgumentException("游戏包包含仅本机可用的地址：" + root.relativize(path));
                }
            }
        }
    }

    private Map<String, Object> version(Long versionId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM game_version WHERE id = ?", versionId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("游戏版本不存在");
        }
        Map<String, Object> source = rows.get(0);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", versionId);
        result.put("packagePath", stringValue(source, "PACKAGE_PATH", "package_path"));
        result.put("entryPath", stringValue(source, "ENTRY_PATH", "entry_path"));
        return result;
    }

    private String required(JsonNode node, String field) {
        String value = node.path(field).asText("").trim();
        if (value.isBlank()) {
            throw new IllegalArgumentException("game-manifest 缺少 " + field);
        }
        return value;
    }

    private void validateArchivePath(String name) {
        if (name.isBlank() || name.startsWith("/") || name.contains("../") || name.contains(":") || name.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("游戏包包含非法路径：" + name);
        }
    }

    private String sha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) >= 0) {
                    digest.update(buffer, 0, read);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (Exception ex) {
            throw new IOException("无法计算游戏包摘要", ex);
        }
    }

    private void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted((left, right) -> right.getNameCount() - left.getNameCount()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private void deleteAfterCommit(Path path) {
        if (!path.startsWith(gameRoot)) {
            throw new IllegalArgumentException("拒绝删除游戏目录之外的路径");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    deleteTree(path);
                } catch (IOException ignored) {
                    // 数据库删除已经提交，遗留目录由运维清理任务处理。
                }
            }
        });
    }

    private void deleteOnRollback(Path path) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    try {
                        deleteTree(path);
                    } catch (IOException ignored) {
                        // 后续导入会因版本目录存在而阻止覆盖，避免误用不完整文件。
                    }
                }
            }
        });
    }

    private boolean exists(String table, String column, Object id) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?", Long.class, id);
        return count != null && count > 0;
    }

    private Object parseJson(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private Long nullableLong(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private String stringValue(Map<String, Object> row, String upper, String lower) {
        Object value = row.get(upper) == null ? row.get(lower) : row.get(upper);
        return value == null ? "" : String.valueOf(value);
    }

    private Long longValue(Map<String, Object> row, String upper, String lower) {
        Object value = row.get(upper) == null ? row.get(lower) : row.get(upper);
        return value instanceof Number number ? number.longValue() : null;
    }

    private int intValue(Map<String, Object> row, String upper, String lower, int fallback) {
        Object value = row.get(upper) == null ? row.get(lower) : row.get(upper);
        return value instanceof Number number ? number.intValue() : fallback;
    }

    private boolean booleanValue(Map<String, Object> row, String upper, String lower) {
        Object value = row.get(upper) == null ? row.get(lower) : row.get(upper);
        return Boolean.TRUE.equals(value) || (value instanceof Number number && number.intValue() != 0);
    }

    private LocalDateTime dateTimeValue(Map<String, Object> row, String upper, String lower) {
        Object value = row.get(upper) == null ? row.get(lower) : row.get(upper);
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        return value instanceof LocalDateTime dateTime ? dateTime : null;
    }

    public static class GameCompletionRequest {
        public String nonce;
        public Integer score;
        public Integer durationSeconds;
        public Map<String, Object> evidence;
    }

    private record ManifestInfo(
            String gameCode,
            String name,
            String version,
            String runtime,
            String entry,
            String serviceUrl,
            String completionMode,
            int passScore,
            int viewportWidth,
            int viewportHeight,
            boolean responsive,
            String permissionsJson
    ) {}
}
