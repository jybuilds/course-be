package com.junsang.course_backend.global.image;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

@Component
public class LocalImageStorage implements ImageStorage{
    private final Path storageDirectory;
    private final String publicBaseUrl;

    public LocalImageStorage(
            @Value("${image.storage.local.directory}") String directory,
            @Value("${image.storage.local.public-base-url}") String publicBaseUrl
    ) {
        this.storageDirectory = Path.of(directory).toAbsolutePath().normalize();
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
    }

    @Override
    public String save(String path, InputStream inputStream) {
        Path target = resolvePath(path);
        try {
            Files.createDirectories(target.getParent());
            try (var output = Files.newOutputStream(target, java.nio.file.StandardOpenOption.CREATE_NEW)) {
                try {
                    inputStream.transferTo(output);
                } catch (IOException exception) {
                    try { Files.deleteIfExists(target); }
                    catch (IOException cleanupFailure) { exception.addSuppressed(cleanupFailure); }
                    throw exception;
                }
            }
            return path;
        } catch (IOException exception) {
            throw new UncheckedIOException("이미지 저장에 실패했습니다.", exception);
        }
    }

    @Override
    public String getUrl(String path) {
        resolvePath(path);
        return publicBaseUrl + "/" + UriUtils.encodePath(path, StandardCharsets.UTF_8);
    }

    @Override
    public void delete(String path) {
        try {
            Files.deleteIfExists(resolvePath(path));
        } catch (IOException exception) {
            throw new UncheckedIOException("이미지 삭제에 실패했습니다.", exception);
        }
    }

    private Path resolvePath(String path) {
        Path relativePath = Path.of(path).normalize();
        Path target = storageDirectory.resolve(relativePath).normalize();

        if (path.isBlank()
                || relativePath.isAbsolute()
                || !target.startsWith(storageDirectory)
                || target.equals(storageDirectory)) {
            throw new IllegalArgumentException("올바르지 않은 이미지 경로입니다.");
        }

        return target;
    }
}
