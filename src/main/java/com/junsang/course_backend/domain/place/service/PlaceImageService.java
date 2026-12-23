package com.junsang.course_backend.domain.place.service;

import com.junsang.course_backend.domain.place.entity.Place;
import com.junsang.course_backend.domain.place.entity.Area;
import com.junsang.course_backend.domain.place.entity.City;
import com.junsang.course_backend.domain.place.entity.PlaceImageCredit;
import com.junsang.course_backend.domain.place.repository.PlaceRepository;
import com.junsang.course_backend.global.exception.BusinessException;
import com.junsang.course_backend.global.exception.ErrorCode;
import com.junsang.course_backend.global.image.ImageStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.UUID;
import java.nio.file.Path;

@Slf4j
@Service
@RequiredArgsConstructor
public class PlaceImageService {
    private static final long MAX_IMAGE_SIZE = 5L * 1024 * 1024;
    private final PlaceRepository places;
    private final ImageStorage storage;

    @Transactional
    public ImageResponse add(Long placeId, MultipartFile file, PlaceImageCredit credit) throws IOException {
        if (file.isEmpty() || file.getSize() > MAX_IMAGE_SIZE) {
            throw new IllegalArgumentException("이미지는 5MB 이하여야 합니다.");
        }
        byte[] bytes = file.getBytes();
        String extension = imageExtension(bytes);
        Place place = findPlace(placeId);
        Area area = place.getArea();
        City city = area.getCity();
        String path = directoryName(city.getName(), city.getId()) + "/"
                + directoryName(area.getName(), area.getId()) + "/"
                + directoryName(place.getName(), placeId) + "/"
                + UUID.randomUUID() + "." + extension;
        storage.save(path, new ByteArrayInputStream(bytes));
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) deleteFile(path);
            }
        });
        List<String> images = new ArrayList<>(place.getImageUrls() == null ? List.of() : place.getImageUrls());
        images.add(path);
        place.updateImageUrls(images);
        if (credit != null) {
            Map<String, PlaceImageCredit> credits = new LinkedHashMap<>(place.getImageCredits());
            credits.put(path, credit);
            place.updateImageCredits(credits);
        }
        return new ImageResponse(placeId, path, storage.getUrl(path));
    }

    @Transactional
    public void delete(Long placeId, String path) {
        Place place = findPlace(placeId);
        List<String> images = new ArrayList<>(place.getImageUrls() == null ? List.of() : place.getImageUrls());
        if (!isOwnedPath(path, placeId) || !images.remove(path)) {
            throw new BusinessException(ErrorCode.PLACE_IMAGE_NOT_FOUND);
        }
        place.updateImageUrls(images);
        Map<String, PlaceImageCredit> credits = new LinkedHashMap<>(place.getImageCredits());
        credits.remove(path);
        place.updateImageCredits(credits);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() { deleteFile(path); }
        });
    }

    private String directoryName(String name, Long id) {
        String safeName = name.replaceAll("[^\\p{L}\\p{N}._ -]", "_").trim()
                .replaceAll("[. ]+$", "");
        safeName = safeName.codePoints().limit(60)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
        if (safeName.isBlank() || safeName.equals(".") || safeName.equals("..")) {
            safeName = "이름없음";
        }
        return safeName + "-" + id;
    }

    private boolean isOwnedPath(String path, Long placeId) {
        if (path == null || path.isBlank() || path.contains("\\")) return false;
        Path relative = Path.of(path);
        if (relative.isAbsolute() || !relative.normalize().equals(relative)) return false;
        if (relative.getNameCount() == 3) {
            return relative.getName(0).toString().equals("places")
                    && relative.getName(1).toString().equals(placeId.toString());
        }
        return relative.getNameCount() == 4
                && relative.getName(2).toString().endsWith("-" + placeId);
    }

    private Place findPlace(Long id) {
        return places.findByIdForImageUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.PLACE_IMAGE_PLACE_NOT_FOUND));
    }

    private String imageExtension(byte[] bytes) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException("지원하지 않는 이미지 형식입니다.");
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.equals("png") && !format.equals("jpeg")) {
                    throw new IllegalArgumentException("PNG 또는 JPEG 이미지만 등록할 수 있습니다.");
                }
                return format.equals("jpeg") ? "jpg" : "png";
            } finally {
                reader.dispose();
            }
        }
    }

    private void deleteFile(String path) {
        try { storage.delete(path); }
        catch (RuntimeException exception) { log.error("이미지 파일 삭제 실패: {}", path, exception); }
    }

    public record ImageResponse(Long placeId, String imagePath, String imageUrl) {}
}
