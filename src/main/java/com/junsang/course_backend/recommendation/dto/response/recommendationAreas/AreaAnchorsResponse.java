package com.junsang.course_backend.recommendation.dto.response.recommendationAreas;

import io.swagger.v3.oas.annotations.media.Schema;
import com.junsang.course_backend.domain.place.entity.PlaceImageCredit;
import java.util.List;

@Schema(description = "선택한 지역의 앵커 목록")
public record AreaAnchorsResponse(
        @Schema(description = "지역 ID", example = "13") Long areaId,
        @Schema(description = "지역 이름", example = "성수") String areaName,
        @Schema(description = "중복 장소를 합친 앵커 목록") List<Anchor> anchors
) {
    @Schema(description = "앵커 장소")
    public record Anchor(
            @Schema(description = "장소 ID", example = "44446") Long placeId,
            @Schema(description = "장소 이름", example = "어니언 성수") String name,
            @Schema(description = "조회에 포함된 연결 태그") List<AnchorTag> tags,
            @Schema(description = "첫 번째 이미지 URL. 이미지가 없으면 null", nullable = true, example = "https://example.com/place.jpg") String imageUrl,
            @Schema(description = "장소 설명. 현재 null로 반환", nullable = true) String description,
            @Schema(description = "대표 이미지 출처 및 라이선스. 정보가 없으면 null", nullable = true) PlaceImageCredit imageCredit
    ) {}

    @Schema(description = "앵커에 연결된 태그")
    public record AnchorTag(
            @Schema(description = "태그 코드", example = "CAFE") String code,
            @Schema(description = "태그 이름", example = "카페") String name
    ) {}
}
