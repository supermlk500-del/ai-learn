package com.aiplatform.controller;

import com.aiplatform.common.ApiResponse;
import com.aiplatform.model.CourseModels;
import com.aiplatform.service.PlatformService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.List;

@RestController
@RequestMapping("/api/jupyter")
public class JupyterController {
    private final PlatformService service;

    public JupyterController(PlatformService service) {
        this.service = service;
    }

    @GetMapping("/labs")
    public ApiResponse<List<CourseModels.Resource>> labs() {
        return ApiResponse.ok(service.resourcesByType("LAB"));
    }

    @GetMapping("/labs/{id}")
    public ApiResponse<CourseModels.Resource> lab(@PathVariable Long id) {
        CourseModels.Resource resource = service.resource(id);
        if (resource == null || !"LAB".equals(resource.type)) {
            throw new IllegalArgumentException("实验资源不存在");
        }
        return ApiResponse.ok(resource);
    }

    @PostMapping("/labs/{id}/launch")
    public ApiResponse<Map<String, Object>> launch(@PathVariable Long id) {
        return ApiResponse.ok(service.launchLab(id));
    }

    @PostMapping("/labs/{id}/complete")
    public ApiResponse<Map<String, Object>> complete(@PathVariable Long id) {
        return ApiResponse.ok(service.completeLab(id));
    }
}
