package com.aiplatform.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

@Configuration
public class ContentResourceConfig implements WebMvcConfigurer {
    private final Path gameRoot;
    private final Path questionAssetRoot;

    public ContentResourceConfig(
            @Value("${app.storage.game-dir}") String gameDir,
            @Value("${app.storage.question-asset-dir}") String questionAssetDir
    ) {
        this.gameRoot = StoragePathResolver.resolveExistingDirectory(gameDir);
        this.questionAssetRoot = StoragePathResolver.resolveExistingDirectory(questionAssetDir);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/games/**")
                .addResourceLocations(gameRoot.toUri().toString())
                .setCacheControl(CacheControl.noCache());
        registry.addResourceHandler("/question-assets/**")
                .addResourceLocations(questionAssetRoot.toUri().toString())
                .setCachePeriod(3600);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/games/**").allowedOrigins("*").allowedMethods("GET", "HEAD", "OPTIONS");
        registry.addMapping("/question-assets/**").allowedOrigins("*").allowedMethods("GET", "HEAD", "OPTIONS");
    }
}
