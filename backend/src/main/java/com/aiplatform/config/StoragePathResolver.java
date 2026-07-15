package com.aiplatform.config;

import java.nio.file.Files;
import java.nio.file.Path;

/** Resolves repository content directories for both IDE and module-based starts. */
public final class StoragePathResolver {
    private StoragePathResolver() {
    }

    public static Path resolveExistingDirectory(String configuredPath) {
        Path configured = Path.of(configuredPath);
        if (configured.isAbsolute()) {
            return configured.normalize();
        }

        Path direct = configured.toAbsolutePath().normalize();
        if (Files.isDirectory(direct)) {
            return direct;
        }

        Path leaf = configured.getFileName();
        if (leaf != null) {
            Path workingDirectory = Path.of("").toAbsolutePath().normalize();
            Path insideWorkingDirectory = workingDirectory.resolve(leaf).normalize();
            if (Files.isDirectory(insideWorkingDirectory)) {
                return insideWorkingDirectory;
            }
            Path parent = workingDirectory.getParent();
            if (parent != null) {
                Path besideWorkingDirectory = parent.resolve(leaf).normalize();
                if (Files.isDirectory(besideWorkingDirectory)) {
                    return besideWorkingDirectory;
                }
            }
        }
        return direct;
    }
}
