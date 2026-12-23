package com.junsang.course_backend.domain.place.controller;

import com.junsang.course_backend.domain.place.service.PlaceImageService;
import com.junsang.course_backend.domain.place.entity.PlaceImageCredit;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;

@RestController
@RequestMapping("/api/v1/places/{placeId}/images")
@RequiredArgsConstructor
@Tag(name = "장소 이미지 관리")
public class PlaceImageController {
    private final PlaceImageService images;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "장소 이미지 등록", description = "PNG 또는 JPEG 이미지 한 장을 등록합니다. 최대 5MB입니다.")
    public PlaceImageService.ImageResponse add(@PathVariable Long placeId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String attribution,
            @RequestParam(required = false) String license,
            @RequestParam(required = false) String sourceUrl,
            @RequestParam(defaultValue = "false") boolean allowCrop) throws IOException {
        PlaceImageCredit credit = attribution == null && license == null && sourceUrl == null
                ? null : new PlaceImageCredit(attribution, license, sourceUrl, allowCrop);
        return images.add(placeId, file, credit);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "장소 이미지 삭제", description = "등록 응답의 imagePath로 장소에 등록된 이미지를 삭제합니다.")
    public void delete(@PathVariable Long placeId,
            @Parameter(description = "등록 응답의 imagePath") @RequestParam String imagePath) {
        images.delete(placeId, imagePath);
    }
}
