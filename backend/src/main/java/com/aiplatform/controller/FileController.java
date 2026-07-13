package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.security.CurrentUser;
import com.aiplatform.service.FileStorageService;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api/files")
public class FileController {
    private final FileStorageService fileStorageService;

    public FileController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    @PostMapping("/upload")
    public ApiResponse<Map<String, Object>> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "fileType", defaultValue = "GENERAL") String fileType
    ) throws IOException {
        return ApiResponse.ok(fileStorageService.upload(file, fileType, CurrentUser.id().orElse(99L)));
    }

    @GetMapping("/{id}/info")
    public ApiResponse<Map<String, Object>> info(@PathVariable Long id) {
        return ApiResponse.ok(fileStorageService.info(id));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable Long id) throws IOException {
        FileStorageService.StoredFile file = fileStorageService.storedFile(id);
        String filename = URLEncoder.encode(file.originalName(), StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mimeType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                .body(file.resource());
    }
}
