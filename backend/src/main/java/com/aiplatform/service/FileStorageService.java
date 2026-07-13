package com.aiplatform.service;

import com.aiplatform.security.CurrentUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import java.util.List;
import java.util.UUID;

@Service
public class FileStorageService {
    private final JdbcTemplate jdbc;
    private final Path uploadRoot;

    public FileStorageService(JdbcTemplate jdbc, @Value("${app.storage.upload-dir}") String uploadDir) {
        this.jdbc = jdbc;
        this.uploadRoot = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    public Map<String, Object> upload(MultipartFile file, String fileType, Long createdBy) throws IOException {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("文件不能为空");
        }
        int maxSizeMb = settingInt("upload.max_file_size_mb", 500);
        if (file.getSize() > maxSizeMb * 1024L * 1024L) {
            throw new IllegalArgumentException("文件不能超过 " + maxSizeMb + " MB");
        }
        String originalName = file.getOriginalFilename() == null ? "unknown" : file.getOriginalFilename();
        String extension = extension(originalName);
        String storedName = UUID.randomUUID() + (extension.isBlank() ? "" : "." + extension);
        Path dateDir = uploadRoot.resolve(LocalDate.now().toString());
        Files.createDirectories(dateDir);
        Path target = dateDir.resolve(storedName);
        file.transferTo(target);

        String relativePath = uploadRoot.relativize(target).toString().replace('\\', '/');
        jdbc.update("""
                INSERT INTO file_resource(original_name, stored_name, relative_path, file_type, extension, size_bytes, mime_type, created_by)
                VALUES(?, ?, ?, ?, ?, ?, ?, ?)
                """, originalName, storedName, relativePath, fileType, extension, file.getSize(), file.getContentType(), createdBy);
        Long id = jdbc.queryForObject("SELECT MAX(id) FROM file_resource", Long.class);
        return Map.of(
                "id", id,
                "originalName", originalName,
                "storedName", storedName,
                "relativePath", relativePath,
                "fileType", fileType,
                "sizeBytes", file.getSize()
        );
    }

    public Map<String, Object> info(Long id) {
        return jdbc.queryForObject(
                "SELECT * FROM file_resource WHERE id = ?",
                (rs, rowNum) -> Map.of(
                        "id", rs.getLong("id"),
                        "originalName", rs.getString("original_name"),
                        "storedName", rs.getString("stored_name"),
                        "relativePath", rs.getString("relative_path"),
                        "fileType", rs.getString("file_type"),
                        "extension", rs.getString("extension"),
                        "sizeBytes", rs.getLong("size_bytes"),
                        "mimeType", rs.getString("mime_type")
                ),
                id
        );
    }

    public StoredFile storedFile(Long id) throws IOException {
        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM file_resource WHERE id = ?", id);
        String relativePath = String.valueOf(row.get("RELATIVE_PATH") == null ? row.get("relative_path") : row.get("RELATIVE_PATH"));
        Path target = uploadRoot.resolve(relativePath).normalize();
        if (!target.startsWith(uploadRoot)) {
            throw new IllegalArgumentException("文件路径非法");
        }
        Resource resource = new UrlResource(target.toUri());
        if (!resource.exists() || !resource.isReadable()) {
            throw new IllegalArgumentException("文件不存在或不可读");
        }
        String mimeType = row.get("MIME_TYPE") == null ? String.valueOf(row.get("mime_type")) : String.valueOf(row.get("MIME_TYPE"));
        if (mimeType == null || mimeType.isBlank() || "null".equals(mimeType)) {
            try {
                mimeType = Files.probeContentType(target);
            } catch (IOException ignored) {
                mimeType = "application/octet-stream";
            }
        }
        return new StoredFile(
                resource,
                target,
                String.valueOf(row.get("ORIGINAL_NAME") == null ? row.get("original_name") : row.get("ORIGINAL_NAME")),
                mimeType == null || mimeType.isBlank() ? "application/octet-stream" : mimeType,
                Files.size(target)
        );
    }

    public StoredFile resourceFile(Long resourceId) throws IOException {
        Long userId = CurrentUser.id().orElseThrow(() -> new IllegalStateException("请先登录"));
        Map<String, Object> user = jdbc.queryForMap("SELECT role, level FROM sys_user WHERE id = ?", userId);
        Map<String, Object> resource = jdbc.queryForMap("SELECT title, difficulty, file_resource_id FROM learning_resource WHERE id = ?", resourceId);
        String role = stringValue(user, "ROLE", "role");
        int userLevel = intValue(user, "LEVEL", "level");
        int requiredLevel = intValue(resource, "DIFFICULTY", "difficulty");
        if (!"ADMIN".equals(role) && userLevel < requiredLevel) {
            throw new IllegalArgumentException("等级不足，Lv." + requiredLevel + " 解锁");
        }
        Object fileIdValue = value(resource, "FILE_RESOURCE_ID", "file_resource_id");
        if (fileIdValue == null) {
            throw new IllegalArgumentException("该资源尚未绑定上传文件");
        }
        Long fileId = fileIdValue instanceof Number number ? number.longValue() : Long.valueOf(String.valueOf(fileIdValue));
        return storedFile(fileId);
    }

    private String extension(String filename) {
        int index = filename.lastIndexOf('.');
        if (index < 0 || index == filename.length() - 1) {
            return "";
        }
        return filename.substring(index + 1).toLowerCase();
    }

    private Object value(Map<String, Object> row, String upper, String lower) {
        return row.get(upper) == null ? row.get(lower) : row.get(upper);
    }

    private String stringValue(Map<String, Object> row, String upper, String lower) {
        Object value = value(row, upper, lower);
        return value == null ? "" : String.valueOf(value);
    }

    private int intValue(Map<String, Object> row, String upper, String lower) {
        Object value = value(row, upper, lower);
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.parseInt(String.valueOf(value));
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

    public record StoredFile(Resource resource, Path path, String originalName, String mimeType, long size) {
    }
}
