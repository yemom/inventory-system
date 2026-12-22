package com.inventory.backend.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * Local filesystem adapter for {@link ObjectStorageService}.
 * Intended for local development and single-node deployments only.
 */
@Service
public class LocalObjectStorageService implements ObjectStorageService {

    private final Path rootDir;

    public LocalObjectStorageService(
            @Value("${app.storage.local.root:${user.home}/stockflow-uploads}") String root) {
        this.rootDir = Paths.get(root).toAbsolutePath().normalize();
    }

    @Override
    public String store(String namespace, String originalFilename, InputStream content) throws IOException {
        String safeNamespace = (namespace == null ? "general" : namespace)
                .replaceAll("[^a-zA-Z0-9/_-]", "_");
        Path targetDir = rootDir.resolve(safeNamespace).normalize();
        if (!targetDir.startsWith(rootDir)) {
            throw new IllegalArgumentException("Invalid storage namespace.");
        }
        Files.createDirectories(targetDir);

        String baseName = originalFilename == null ? "file" : originalFilename;
        String sanitized = baseName.replaceAll("[^a-zA-Z0-9._-]", "_");
        String safeFileName = System.currentTimeMillis() + "_" + sanitized;
        Path filePath = targetDir.resolve(safeFileName).normalize();
        if (!filePath.startsWith(targetDir)) {
            throw new IllegalArgumentException("Invalid file path.");
        }
        Files.copy(content, filePath, StandardCopyOption.REPLACE_EXISTING);
        return filePath.toString();
    }

    @Override
    public void deleteIfExists(String storageLocation) {
        if (storageLocation == null || storageLocation.isBlank()) {
            return;
        }
        try {
            Path path = Paths.get(storageLocation).toAbsolutePath().normalize();
            if (path.startsWith(rootDir)) {
                Files.deleteIfExists(path);
            }
        } catch (IOException ignored) {
            // Best-effort cleanup; metadata deletion proceeds.
        }
    }
}
