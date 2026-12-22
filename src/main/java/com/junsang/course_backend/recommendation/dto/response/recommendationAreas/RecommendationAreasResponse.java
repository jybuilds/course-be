package com.junsang.course_backend.recommendation.dto.response.recommendationAreas;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "추천 지역 목록")
public record RecommendationAreasResponse(
        @Schema(description = "추천 순서대로 정렬된 지역 목록") List<areaResponse> areas
) {
    @Schema(description = "추천 지역")
    public record areaResponse(
            @Schema(description = "지역 ID", example = "13") Long areaId,
            @Schema(description = "지역 이름", example = "성수") String areaName,
            @Schema(description = "추천에 사용된 지역 태그") List<AreaTagResponse> areaTags
    ) {}

    @Schema(description = "지역 태그와 특징")
    public record AreaTagResponse(
            @Schema(description = "앵커 조회에 사용할 태그 코드", example = "CAFE") String tagCode,
            @Schema(description = "태그 이름", example = "카페") String tagName,
            @Schema(description = "지역의 매력 요소") List<String> attractionFeatures,
            @Schema(description = "지역의 차별점") List<String> differentiators
    ) {}
}
